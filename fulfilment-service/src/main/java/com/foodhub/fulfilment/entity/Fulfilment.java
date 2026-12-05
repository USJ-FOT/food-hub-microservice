package com.foodhub.fulfilment.entity;

import com.foodhub.fulfilment.enums.FulfilmentStatus;
import com.foodhub.fulfilment.enums.FulfilmentType;
import jakarta.persistence.*;
import org.hibernate.annotations.Check;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * One fulfilment record per order. Only the orderId is stored as a reference
 * to order-service; this service never reads another service's database.
 */
@Entity
@Table(
        name = "fulfilments",
        uniqueConstraints = @UniqueConstraint(name = "uk_fulfilments_order_id", columnNames = "order_id"),
        indexes = {
                @Index(name = "idx_fulfilments_status", columnList = "status"),
                @Index(name = "idx_fulfilments_type", columnList = "type"),
                @Index(name = "idx_fulfilments_assigned_staff", columnList = "assigned_staff_id")
        }
)
// Database-level guard in addition to service validation: a delivery always has an address
@Check(name = "ck_fulfilments_delivery_address",
        constraints = "type <> 'DELIVERY' OR delivery_address IS NOT NULL")
public class Fulfilment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20, updatable = false)
    private FulfilmentType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private FulfilmentStatus status;

    @Column(name = "delivery_address", length = 255)
    private String deliveryAddress;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_staff_id")
    private DeliveryStaff assignedStaff;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /** Optimistic lock: concurrent status updates cannot silently overwrite each other. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public Fulfilment() {
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public void setOrderId(UUID orderId) {
        this.orderId = orderId;
    }

    public FulfilmentType getType() {
        return type;
    }

    public void setType(FulfilmentType type) {
        this.type = type;
    }

    public FulfilmentStatus getStatus() {
        return status;
    }

    public void setStatus(FulfilmentStatus status) {
        this.status = status;
    }

    public String getDeliveryAddress() {
        return deliveryAddress;
    }

    public void setDeliveryAddress(String deliveryAddress) {
        this.deliveryAddress = deliveryAddress;
    }

    public DeliveryStaff getAssignedStaff() {
        return assignedStaff;
    }

    public void setAssignedStaff(DeliveryStaff assignedStaff) {
        this.assignedStaff = assignedStaff;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }
}
