package com.stocklock.reservation.service;

import com.stocklock.auth.entity.User;
import com.stocklock.auth.repository.UserRepository;
import com.stocklock.common.config.AfterCommit;
import com.stocklock.common.exception.DuplicateIdempotencyKeyException;
import com.stocklock.common.exception.InsufficientStockException;
import com.stocklock.common.exception.InvalidStateTransitionException;
import com.stocklock.common.exception.ResourceNotFoundException;
import com.stocklock.common.exception.UnauthorizedAccessException;
import com.stocklock.inventory.entity.Inventory;
import com.stocklock.inventory.repository.InventoryRepository;
import com.stocklock.product.entity.Product;
import com.stocklock.product.repository.ProductRepository;
import com.stocklock.reservation.dto.CreateReservationRequest;
import com.stocklock.reservation.dto.ReservationDto;
import com.stocklock.reservation.entity.Reservation;
import com.stocklock.reservation.entity.ReservationStatus;
import com.stocklock.reservation.repository.ReservationRepository;
import com.stocklock.inventory.service.InventoryCacheService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class ReservationService {

    private final ReservationRepository reservationRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final InventoryCacheService inventoryCacheService;
    private final AfterCommit afterCommit;
    private final Clock clock;
    private final Duration holdDuration;
    private final int expirationBatchSize;

    public ReservationService(ReservationRepository reservationRepository,
                               UserRepository userRepository,
                               ProductRepository productRepository,
                               InventoryRepository inventoryRepository,
                               InventoryCacheService inventoryCacheService,
                               AfterCommit afterCommit,
                               Clock clock,
                               @Value("${stocklock.reservation.hold-duration-minutes}") long holdDurationMinutes,
                               @Value("${stocklock.reservation.expiration-batch-size}") int expirationBatchSize) {
        this.reservationRepository = reservationRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.inventoryCacheService = inventoryCacheService;
        this.afterCommit = afterCommit;
        this.clock = clock;
        this.holdDuration = Duration.ofMinutes(holdDurationMinutes);
        this.expirationBatchSize = expirationBatchSize;
    }

    @Transactional
    public ReservationDto create(Long userId, CreateReservationRequest request, String idempotencyKey) {
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

        var existing = reservationRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
        if (existing.isPresent()) {
            Reservation reservation = existing.get();
            if (!reservation.getProduct().getId().equals(request.productId())
                    || reservation.getQuantity() != request.quantity()) {
                throw new DuplicateIdempotencyKeyException(
                        "Idempotency key was already used for a different reservation");
            }
            return toDto(reservation);
        }

        Product product = productRepository.findByIdAndActiveTrue(request.productId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Active product not found: " + request.productId()));
        Inventory inventory = inventoryRepository.findByProductIdForUpdate(product.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Inventory not found for product: " + product.getId()));
        if (request.quantity() > inventory.getAvailableQuantity()) {
            throw new InsufficientStockException("Insufficient stock for product: " + product.getId());
        }

        inventory.reserve(request.quantity());
        Reservation reservation = new Reservation();
        reservation.setId(UUID.randomUUID());
        reservation.setUser(user);
        reservation.setProduct(product);
        reservation.setQuantity(request.quantity());
        reservation.setStatus(ReservationStatus.PENDING);
        reservation.setIdempotencyKey(idempotencyKey);
        reservation.setExpiresAt(clock.instant().plus(holdDuration));
        reservation = reservationRepository.save(reservation);
        evictInventoryAfterCommit(product.getId());
        return toDto(reservation);
    }

    @Transactional(readOnly = true)
    public Page<ReservationDto> listForUser(Long userId, Pageable pageable) {
        return reservationRepository.findByUserId(userId, pageable).map(this::toDto);
    }

    @Transactional(readOnly = true)
    public ReservationDto getForUser(Long userId, UUID reservationId) {
        return reservationRepository.findByIdAndUserId(reservationId, userId)
                .map(this::toDto)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found: " + reservationId));
    }

    @Transactional
    public ReservationDto confirm(Long userId, UUID reservationId) {
        Reservation reservation = lockOwnedReservation(userId, reservationId);
        requirePending(reservation);
        Inventory inventory = lockInventory(reservation);

        if (!reservation.getExpiresAt().isAfter(clock.instant())) {
            inventory.releaseReservation(reservation.getQuantity());
            reservation.setStatus(ReservationStatus.EXPIRED);
        } else {
            inventory.confirmReservation(reservation.getQuantity());
            reservation.setStatus(ReservationStatus.CONFIRMED);
        }
        evictInventoryAfterCommit(reservation.getProduct().getId());
        return toDto(reservation);
    }

    @Transactional
    public ReservationDto cancel(Long userId, UUID reservationId) {
        Reservation reservation = lockOwnedReservation(userId, reservationId);
        requirePending(reservation);
        Inventory inventory = lockInventory(reservation);
        inventory.releaseReservation(reservation.getQuantity());
        reservation.setStatus(ReservationStatus.CANCELLED);
        evictInventoryAfterCommit(reservation.getProduct().getId());
        return toDto(reservation);
    }

    @Transactional
    public int expireExpiredReservations() {
        var expired = reservationRepository.lockExpiredPending(clock.instant(), expirationBatchSize);
        for (Reservation reservation : expired) {
            Inventory inventory = lockInventory(reservation);
            inventory.releaseReservation(reservation.getQuantity());
            reservation.setStatus(ReservationStatus.EXPIRED);
            evictInventoryAfterCommit(reservation.getProduct().getId());
        }
        return expired.size();
    }

    private Reservation lockOwnedReservation(Long userId, UUID reservationId) {
        Reservation reservation = reservationRepository.findByIdForUpdate(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found: " + reservationId));
        if (!reservation.getUser().getId().equals(userId)) {
            throw new UnauthorizedAccessException("Reservation does not belong to the current user");
        }
        return reservation;
    }

    private Inventory lockInventory(Reservation reservation) {
        return inventoryRepository.findByProductIdForUpdate(reservation.getProduct().getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Inventory not found for product: " + reservation.getProduct().getId()));
    }

    private void evictInventoryAfterCommit(Long productId) {
        afterCommit.run(() -> inventoryCacheService.evictInventory(productId));
    }

    private static void requirePending(Reservation reservation) {
        if (reservation.getStatus() != ReservationStatus.PENDING) {
            throw new InvalidStateTransitionException(
                    "Cannot change reservation in " + reservation.getStatus() + " state");
        }
    }

    private ReservationDto toDto(Reservation reservation) {
        Product product = reservation.getProduct();
        return new ReservationDto(reservation.getId(), product.getId(), product.getSku(), product.getName(),
                reservation.getQuantity(), reservation.getStatus(), reservation.getExpiresAt(),
                reservation.getCreatedAt(), reservation.getUpdatedAt());
    }
}
