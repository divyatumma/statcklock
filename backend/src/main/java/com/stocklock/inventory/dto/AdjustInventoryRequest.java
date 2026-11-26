package com.stocklock.inventory.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AdjustInventoryRequest(
    @NotNull(message = "Total quantity is required")
    @Min(value = 0, message = "Total quantity must be non-negative")
    Integer totalQuantity
) {}
