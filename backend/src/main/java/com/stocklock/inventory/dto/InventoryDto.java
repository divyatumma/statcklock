package com.stocklock.inventory.dto;

import java.time.Instant;

public record InventoryDto(
    Long id,
    Long productId,
    String productName,
    String productSku,
    int totalQuantity,
    int availableQuantity,
    int reservedQuantity,
    int soldQuantity,
    Instant updatedAt
) {}
