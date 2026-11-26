package com.stocklock.reservation.dto;

import com.stocklock.reservation.entity.ReservationStatus;

import java.time.Instant;
import java.util.UUID;

public record ReservationDto(
        UUID id,
        Long productId,
        String productSku,
        String productName,
        int quantity,
        ReservationStatus status,
        Instant expiresAt,
        Instant createdAt,
        Instant updatedAt
) {}
