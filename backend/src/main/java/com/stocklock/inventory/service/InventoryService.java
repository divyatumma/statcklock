package com.stocklock.inventory.service;

import com.stocklock.common.exception.ResourceNotFoundException;
import com.stocklock.common.config.AfterCommit;
import com.stocklock.inventory.dto.AdjustInventoryRequest;
import com.stocklock.inventory.dto.InventoryDto;
import com.stocklock.inventory.entity.Inventory;
import com.stocklock.inventory.repository.InventoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {

    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);
    
    private final InventoryRepository inventoryRepository;
    private final InventoryCacheService cacheService;
    private final AfterCommit afterCommit;

    public InventoryService(InventoryRepository inventoryRepository, InventoryCacheService cacheService,
                            AfterCommit afterCommit) {
        this.inventoryRepository = inventoryRepository;
        this.cacheService = cacheService;
        this.afterCommit = afterCommit;
    }

    @Transactional(readOnly = true)
    public InventoryDto getInventory(Long productId) {
        InventoryDto cached = cacheService.getCachedInventory(productId);
        if (cached != null) return cached;
        
        Inventory inv = inventoryRepository.findByProductId(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory not found for product: " + productId));
        InventoryDto dto = toDto(inv);
        cacheService.cacheInventory(dto);
        return dto;
    }

    /**
     * Admin-only stock adjustment. Sets the total quantity and recalculates available.
     * Uses pessimistic locking to prevent races with concurrent reservations.
     */
    @Transactional
    public InventoryDto adjustInventory(Long productId, AdjustInventoryRequest request) {
        Inventory inv = inventoryRepository.findByProductIdForUpdate(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory not found for product: " + productId));

        int newTotal = request.totalQuantity();
        int currentCommitted = inv.getReservedQuantity() + inv.getSoldQuantity();
        
        if (newTotal < currentCommitted) {
            throw new IllegalArgumentException(
                "Cannot set total to " + newTotal + ": " + currentCommitted + " units are already reserved or sold");
        }

        inv.setTotalQuantity(newTotal);
        inv.setAvailableQuantity(newTotal - currentCommitted);
        inventoryRepository.save(inv);

        afterCommit.run(() -> cacheService.evictInventory(productId));
        log.info("Adjusted inventory for product {}: total={}, available={}", 
            productId, inv.getTotalQuantity(), inv.getAvailableQuantity());
        return toDto(inv);
    }

    /** Internal test utility; do not reset inventory while reservations are open. */
    @Transactional
    InventoryDto resetInventory(Long productId, int totalQuantity) {
        if (totalQuantity < 0) {
            throw new IllegalArgumentException("Total quantity cannot be negative");
        }

        Inventory inv = inventoryRepository.findByProductIdForUpdate(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory not found for product: " + productId));

        if (inv.getReservedQuantity() > 0) {
            throw new IllegalStateException("Cannot reset inventory while units are reserved");
        }
        
        inv.setTotalQuantity(totalQuantity);
        inv.setAvailableQuantity(totalQuantity);
        inv.setReservedQuantity(0);
        inv.setSoldQuantity(0);
        inventoryRepository.save(inv);
        
        afterCommit.run(() -> cacheService.evictInventory(productId));
        log.info("Reset inventory for product {}: total={}", productId, totalQuantity);
        return toDto(inv);
    }

    public InventoryDto toDto(Inventory inv) {
        return new InventoryDto(
            inv.getId(), inv.getProduct().getId(), inv.getProduct().getName(),
            inv.getProduct().getSku(), inv.getTotalQuantity(), inv.getAvailableQuantity(),
            inv.getReservedQuantity(), inv.getSoldQuantity(), inv.getUpdatedAt()
        );
    }
}
