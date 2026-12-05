package com.foodhub.menu.controller;

import com.foodhub.menu.dto.AvailabilityRequest;
import com.foodhub.menu.dto.MenuItemRequest;
import com.foodhub.menu.dto.MenuItemResponse;
import com.foodhub.menu.service.MenuService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping({"/api/menu", "/api/menu-items"})
public class MenuController {

    private final MenuService menuService;

    public MenuController(MenuService menuService) {
        this.menuService = menuService;
    }

    @PostMapping
    public ResponseEntity<MenuItemResponse> createMenuItem(@Valid @RequestBody MenuItemRequest request) {
        MenuItemResponse createdMenuItem = menuService.createMenuItem(request);
        return new ResponseEntity<>(createdMenuItem, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<MenuItemResponse>> getAllMenuItems() {
        List<MenuItemResponse> menuItems = menuService.getAllMenuItems();
        return ResponseEntity.ok(menuItems);
    }

    @GetMapping("/{id}")
    public ResponseEntity<MenuItemResponse> getMenuItemById(@PathVariable UUID id) {
        MenuItemResponse menuItem = menuService.getMenuItemById(id);
        return ResponseEntity.ok(menuItem);
    }

    @PutMapping("/{id}")
    public ResponseEntity<MenuItemResponse> updateMenuItem(@PathVariable UUID id,
                                                           @Valid @RequestBody MenuItemRequest request) {
        MenuItemResponse updatedMenuItem = menuService.updateMenuItem(id, request);
        return ResponseEntity.ok(updatedMenuItem);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteMenuItem(@PathVariable UUID id) {
        menuService.deleteMenuItem(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/availability")
    public ResponseEntity<MenuItemResponse> updateAvailability(@PathVariable UUID id,
                                                               @Valid @RequestBody AvailabilityRequest request) {
        MenuItemResponse updatedMenuItem = menuService.updateAvailability(id, request);
        return ResponseEntity.ok(updatedMenuItem);
    }

    @GetMapping("/category/{categoryId}")
    public ResponseEntity<List<MenuItemResponse>> getMenuItemsByCategory(@PathVariable UUID categoryId) {
        List<MenuItemResponse> menuItems = menuService.getMenuItemsByCategory(categoryId);
        return ResponseEntity.ok(menuItems);
    }

    @GetMapping("/search")
    public ResponseEntity<List<MenuItemResponse>> searchMenuItemsByName(@RequestParam(required = false) String name) {
        List<MenuItemResponse> menuItems = menuService.searchMenuItemsByName(name);
        return ResponseEntity.ok(menuItems);
    }

    @GetMapping("/available")
    public ResponseEntity<List<MenuItemResponse>> getAvailableMenuItems() {
        List<MenuItemResponse> menuItems = menuService.getAvailableMenuItems();
        return ResponseEntity.ok(menuItems);
    }

    @GetMapping("/unavailable")
    public ResponseEntity<List<MenuItemResponse>> getUnavailableMenuItems() {
        List<MenuItemResponse> menuItems = menuService.getUnavailableMenuItems();
        return ResponseEntity.ok(menuItems);
    }

    @GetMapping("/filter")
    public ResponseEntity<List<MenuItemResponse>> filterMenuItemsByPrice(
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice) {
        List<MenuItemResponse> menuItems = menuService.filterMenuItemsByPrice(minPrice, maxPrice);
        return ResponseEntity.ok(menuItems);
    }
}
