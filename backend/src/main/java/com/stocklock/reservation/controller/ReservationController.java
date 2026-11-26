package com.stocklock.reservation.controller;

import com.stocklock.auth.security.AuthenticatedUser;
import com.stocklock.common.dto.ApiResponse;
import com.stocklock.common.dto.PagedResponse;
import com.stocklock.reservation.dto.CreateReservationRequest;
import com.stocklock.reservation.dto.ReservationDto;
import com.stocklock.reservation.service.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@Validated
@RequestMapping("/api/v1/reservations")
@Tag(name = "Reservations", description = "Inventory reservation lifecycle")
public class ReservationController {

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping
    @Operation(summary = "Reserve product stock")
    public ResponseEntity<ApiResponse<ReservationDto>> create(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 255) String idempotencyKey,
            @Valid @RequestBody CreateReservationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Reservation created",
                        reservationService.create(user.id(), request, idempotencyKey)));
    }

    @GetMapping
    @Operation(summary = "List the current user's reservations")
    public ResponseEntity<ApiResponse<PagedResponse<ReservationDto>>> list(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Page must be non-negative and size must be between 1 and 100");
        }
        var reservations = reservationService.listForUser(user.id(),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return ResponseEntity.ok(ApiResponse.success(PagedResponse.from(reservations)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a reservation owned by the current user")
    public ResponseEntity<ApiResponse<ReservationDto>> get(
            @AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(reservationService.getForUser(user.id(), id)));
    }

    @PostMapping("/{id}/confirm")
    @Operation(summary = "Confirm a pending reservation")
    public ResponseEntity<ApiResponse<ReservationDto>> confirm(
            @AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Reservation processed",
                reservationService.confirm(user.id(), id)));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel a pending reservation")
    public ResponseEntity<ApiResponse<ReservationDto>> cancel(
            @AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Reservation cancelled",
                reservationService.cancel(user.id(), id)));
    }
}
