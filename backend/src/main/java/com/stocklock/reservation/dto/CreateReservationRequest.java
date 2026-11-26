package com.stocklock.reservation.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateReservationRequest(
        @NotNull Long productId,
        @NotNull @Positive Integer quantity
) {}
