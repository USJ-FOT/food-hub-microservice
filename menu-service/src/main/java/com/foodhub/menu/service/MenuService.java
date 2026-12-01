package com.foodhub.menu.service;

import com.foodhub.menu.dto.AvailabilityRequest;
import com.foodhub.menu.dto.MenuItemRequest;
import com.foodhub.menu.dto.MenuItemResponse;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface MenuService {

    MenuItemResponse createMenuItem(MenuItemRequest request);

    List<MenuItemResponse> getAllMenuItems();

    MenuItemResponse getMenuItemById(UUID id);

    MenuItemResponse updateMenuItem(UUID id, MenuItemRequest request);

    void deleteMenuItem(UUID id);

    MenuItemResponse updateAvailability(UUID id, AvailabilityRequest request);

    List<MenuItemResponse> getMenuItemsByCategory(UUID categoryId);

    List<MenuItemResponse> searchMenuItemsByName(String name);

    List<MenuItemResponse> getAvailableMenuItems();

    List<MenuItemResponse> getUnavailableMenuItems();

    List<MenuItemResponse> filterMenuItemsByPrice(BigDecimal minPrice, BigDecimal maxPrice);
}
