package com.foodhub.kitchen.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.Check;

import java.util.UUID;

@Entity
@Table(
        name = "kitchen_ticket_items",
        indexes = @Index(name = "idx_kitchen_ticket_items_ticket_id", columnList = "ticket_id")
)
@Check(name = "ck_kitchen_ticket_items_quantity", constraints = "quantity > 0")
public class KitchenTicketItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private KitchenTicket ticket;

    @Column(name = "item_name", nullable = false, length = 150)
    private String itemName;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "customization", length = 255)
    private String customization;

    public KitchenTicketItem() {
    }

    public KitchenTicketItem(String itemName, Integer quantity, String customization) {
        this.itemName = itemName;
        this.quantity = quantity;
        this.customization = customization;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public KitchenTicket getTicket() {
        return ticket;
    }

    public void setTicket(KitchenTicket ticket) {
        this.ticket = ticket;
    }

    public String getItemName() {
        return itemName;
    }

    public void setItemName(String itemName) {
        this.itemName = itemName;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public String getCustomization() {
        return customization;
    }

    public void setCustomization(String customization) {
        this.customization = customization;
    }
}
