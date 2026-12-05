package com.foodhub.userservice.entity;

import java.util.Locale;

public enum RoleName {
    CUSTOMER("Standard customer who browses menu, places orders, and tracks deliveries"),
    KITCHEN_STAFF("Kitchen personnel who manage and prepare confirmed kitchen tickets"),
    DELIVERY_STAFF("Courier personnel who deliver assigned orders and update delivery status"),
    RESTAURANT_MANAGER("Restaurant manager who manages menu items, orders, and staff assignments"),
    ADMIN("Platform administrator with full access to users, roles, and system operations");

    private final String description;

    RoleName(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    public static RoleName fromString(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Role name must not be blank");
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (normalized.startsWith("ROLE_")) {
            normalized = normalized.substring(5);
        }
        try {
            return RoleName.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unsupported role: " + value);
        }
    }
}
