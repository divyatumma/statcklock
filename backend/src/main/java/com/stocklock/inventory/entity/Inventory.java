package com.stocklock.inventory.entity;

import com.stocklock.product.entity.Product;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "inventory")
public class Inventory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false, unique = true)
    private Product product;

    @Column(name = "total_quantity", nullable = false)
    private int totalQuantity;

    @Column(name = "available_quantity", nullable = false)
    private int availableQuantity;

    @Column(name = "reserved_quantity", nullable = false)
    private int reservedQuantity;

    @Column(name = "sold_quantity", nullable = false)
    private int soldQuantity;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    // Business methods with clear invariant documentation
    
    /**
     * Reserve units: decrease available, increase reserved.
     * Caller MUST hold a pessimistic lock on this row.
     */
    public void reserve(int quantity) {
        if (quantity <= 0) throw new IllegalArgumentException("Quantity must be positive");
        if (quantity > availableQuantity) throw new IllegalStateException("Insufficient stock");
        this.availableQuantity -= quantity;
        this.reservedQuantity += quantity;
    }

    /**
     * Confirm reserved units: decrease reserved, increase sold.
     * Caller MUST hold a pessimistic lock on this row.
     */
    public void confirmReservation(int quantity) {
        if (quantity <= 0) throw new IllegalArgumentException("Quantity must be positive");
        if (quantity > reservedQuantity) throw new IllegalStateException("Cannot confirm more than reserved");
        this.reservedQuantity -= quantity;
        this.soldQuantity += quantity;
    }

    /**
     * Release reserved units back to available.
     * Used for cancellation and expiration.
     * Caller MUST hold a pessimistic lock on this row.
     */
    public void releaseReservation(int quantity) {
        if (quantity <= 0) throw new IllegalArgumentException("Quantity must be positive");
        if (quantity > reservedQuantity) throw new IllegalStateException("Cannot release more than reserved");
        this.reservedQuantity -= quantity;
        this.availableQuantity += quantity;
    }

    // Getters and setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Product getProduct() { return product; }
    public void setProduct(Product product) { this.product = product; }
    public int getTotalQuantity() { return totalQuantity; }
    public void setTotalQuantity(int totalQuantity) { this.totalQuantity = totalQuantity; }
    public int getAvailableQuantity() { return availableQuantity; }
    public void setAvailableQuantity(int availableQuantity) { this.availableQuantity = availableQuantity; }
    public int getReservedQuantity() { return reservedQuantity; }
    public void setReservedQuantity(int reservedQuantity) { this.reservedQuantity = reservedQuantity; }
    public int getSoldQuantity() { return soldQuantity; }
    public void setSoldQuantity(int soldQuantity) { this.soldQuantity = soldQuantity; }
    public long getVersion() { return version; }
    public Instant getUpdatedAt() { return updatedAt; }
}
