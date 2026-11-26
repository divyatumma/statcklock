package com.stocklock.product.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record UpdateProductRequest(
    @Size(max = 255, message = "Name must be at most 255 characters")
    String name,
    String description,
    @DecimalMin(value = "0.00", message = "Price must be non-negative")
    BigDecimal price,
    @Size(max = 512, message = "Image URL must be at most 512 characters")
    String imageUrl,
    Boolean active
) {}
