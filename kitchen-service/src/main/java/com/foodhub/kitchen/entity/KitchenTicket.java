package com.foodhub.kitchen.entity;

import com.foodhub.kitchen.enums.TicketStatus;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(
        name = "kitchen_tickets",
        uniqueConstraints = @UniqueConstraint(name = "uk_kitchen_tickets_order_id", columnNames = "order_id"),
        indexes = {
                @Index(name = "idx_kitchen_tickets_status", columnList = "status"),
                @Index(name = "idx_kitchen_tickets_scheduled_time", columnList = "scheduled_time")
        }
)
public class KitchenTicket {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TicketStatus status = TicketStatus.RECEIVED;

    @Column(name = "scheduled_time")
    private LocalDateTime scheduledTime;

    @Column(name = "special_instructions", length = 500)
    private String specialInstructions;

    @OneToMany(mappedBy = "ticket", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("itemName ASC")
    private List<KitchenTicketItem> items = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /**
     * Optimistic lock: two staff members updating the same ticket at once cannot
     * both succeed (prevents lost updates / double READY notifications).
     */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public KitchenTicket() {
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.status == null) {
            this.status = TicketStatus.RECEIVED;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public void addItem(KitchenTicketItem item) {
        items.add(item);
        item.setTicket(this);
    }

    public void removeItem(KitchenTicketItem item) {
        items.remove(item);
        item.setTicket(null);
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

    public TicketStatus getStatus() {
        return status;
    }

    public void setStatus(TicketStatus status) {
        this.status = status;
    }

    public LocalDateTime getScheduledTime() {
        return scheduledTime;
    }

    public void setScheduledTime(LocalDateTime scheduledTime) {
        this.scheduledTime = scheduledTime;
    }

    public String getSpecialInstructions() {
        return specialInstructions;
    }

    public void setSpecialInstructions(String specialInstructions) {
        this.specialInstructions = specialInstructions;
    }

    public List<KitchenTicketItem> getItems() {
        return items;
    }

    public void setItems(List<KitchenTicketItem> items) {
        this.items = items;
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
