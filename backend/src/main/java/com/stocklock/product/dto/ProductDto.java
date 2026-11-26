package com.stocklock.product.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record ProductDto(
    Long id,
    String sku,
    String name,
    String description,
    BigDecimal price,
    String imageUrl,
    boolean active,
    Instant createdAt,
    Instant updatedAt
) {}
