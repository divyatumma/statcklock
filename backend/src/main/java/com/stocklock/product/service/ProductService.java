package com.stocklock.product.service;

import com.stocklock.common.exception.ResourceNotFoundException;
import com.stocklock.common.config.AfterCommit;
import com.stocklock.product.dto.*;
import com.stocklock.product.entity.Product;
import com.stocklock.product.repository.ProductRepository;
import com.stocklock.inventory.entity.Inventory;
import com.stocklock.inventory.repository.InventoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final ProductCacheService cacheService;
    private final AfterCommit afterCommit;

    public ProductService(ProductRepository productRepository,
                          InventoryRepository inventoryRepository,
                          ProductCacheService cacheService,
                          AfterCommit afterCommit) {
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.cacheService = cacheService;
        this.afterCommit = afterCommit;
    }

    @Transactional(readOnly = true)
    public Page<ProductDto> listActiveProducts(Pageable pageable) {
        return productRepository.findByActiveTrue(pageable).map(this::toDto);
    }

    @Transactional(readOnly = true)
    public ProductDto getProduct(Long id) {
        // Try cache first
        ProductDto cached = cacheService.getCachedProduct(id);
        if (cached != null) {
            return cached;
        }
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
        ProductDto dto = toDto(product);
        cacheService.cacheProduct(dto);
        return dto;
    }

    @Transactional
    public ProductDto createProduct(CreateProductRequest request) {
        Product product = new Product();
        product.setSku(request.sku());
        product.setName(request.name());
        product.setDescription(request.description());
        product.setPrice(request.price());
        product.setImageUrl(request.imageUrl());
        product.setActive(request.active() != null ? request.active() : true);
        product = productRepository.save(product);

        // Create inventory record with zero stock
        Inventory inventory = new Inventory();
        inventory.setProduct(product);
        inventory.setTotalQuantity(0);
        inventory.setAvailableQuantity(0);
        inventory.setReservedQuantity(0);
        inventory.setSoldQuantity(0);
        inventoryRepository.save(inventory);

        log.info("Created product: sku={}, name={}", product.getSku(), product.getName());
        return toDto(product);
    }

    @Transactional
    public ProductDto updateProduct(Long id, UpdateProductRequest request) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));

        if (request.name() != null) product.setName(request.name());
        if (request.description() != null) product.setDescription(request.description());
        if (request.price() != null) product.setPrice(request.price());
        if (request.imageUrl() != null) product.setImageUrl(request.imageUrl());
        if (request.active() != null) product.setActive(request.active());

        product = productRepository.save(product);
        afterCommit.run(() -> cacheService.evictProduct(id));
        log.info("Updated product: id={}", id);
        return toDto(product);
    }

    private ProductDto toDto(Product p) {
        return new ProductDto(p.getId(), p.getSku(), p.getName(), p.getDescription(),
                p.getPrice(), p.getImageUrl(), p.isActive(), p.getCreatedAt(), p.getUpdatedAt());
    }
}
