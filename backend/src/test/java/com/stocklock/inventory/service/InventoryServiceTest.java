package com.stocklock.inventory.service;

import com.stocklock.common.config.AfterCommit;
import com.stocklock.inventory.entity.Inventory;
import com.stocklock.inventory.repository.InventoryRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class InventoryServiceTest {

    private final InventoryRepository inventoryRepository = mock(InventoryRepository.class);
    private final InventoryCacheService cacheService = mock(InventoryCacheService.class);
    private final AfterCommit afterCommit = mock(AfterCommit.class);
    private final InventoryService inventoryService =
            new InventoryService(inventoryRepository, cacheService, afterCommit);

    @Test
    void resetInventoryRejectsNegativeQuantity() {
        assertThrows(IllegalArgumentException.class, () -> inventoryService.resetInventory(1L, -1));

        verifyNoInteractions(inventoryRepository, afterCommit);
    }

    @Test
    void resetInventoryRejectsOpenReservationsWithoutChangingInventory() {
        Inventory inventory = new Inventory();
        inventory.setTotalQuantity(10);
        inventory.setAvailableQuantity(7);
        inventory.setReservedQuantity(3);
        when(inventoryRepository.findByProductIdForUpdate(1L)).thenReturn(Optional.of(inventory));

        assertThrows(IllegalStateException.class, () -> inventoryService.resetInventory(1L, 20));

        assertEquals(10, inventory.getTotalQuantity());
        assertEquals(7, inventory.getAvailableQuantity());
        assertEquals(3, inventory.getReservedQuantity());
        verify(inventoryRepository, never()).save(any(Inventory.class));
        verifyNoInteractions(afterCommit);
    }
}
