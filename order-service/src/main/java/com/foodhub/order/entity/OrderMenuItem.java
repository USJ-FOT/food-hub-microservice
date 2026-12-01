package com.foodhub.order.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(
    name = "order_menu_items",
    indexes = {
        @Index(name = "idx_order_menu_items_available", columnList = "available"),
        @Index(name = "idx_order_menu_items_category", columnList = "category")
    }
)
public class OrderMenuItem {

    @Id
    private UUID id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(length = 100)
    private String category;

    @Column(name = "image_url")
    private String imageUrl;

    @Column(nullable = false)
    private Boolean available = true;

    @Column(name = "event_version", nullable = false)
    private Long eventVersion = 0L;

    @Column(name = "last_event_id", length = 64)
    private String lastEventId;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public OrderMenuItem() {
    }

    public OrderMenuItem(UUID id, String name, String description, BigDecimal price,
                         String category, String imageUrl, Boolean available,
                         Long eventVersion, String lastEventId, LocalDateTime updatedAt) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.price = price;
        this.category = category;
        this.imageUrl = imageUrl;
        this.available = available != null ? available : true;
        this.eventVersion = eventVersion != null ? eventVersion : 0L;
        this.lastEventId = lastEventId;
        this.updatedAt = updatedAt != null ? updatedAt : LocalDateTime.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public Boolean getAvailable() {
        return available;
    }

    public void setAvailable(Boolean available) {
        this.available = available;
    }

    public Long getEventVersion() {
        return eventVersion;
    }

    public void setEventVersion(Long eventVersion) {
        this.eventVersion = eventVersion;
    }

    public String getLastEventId() {
        return lastEventId;
    }

    public void setLastEventId(String lastEventId) {
        this.lastEventId = lastEventId;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
