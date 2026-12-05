package com.foodhub.menu.mapper;

import com.foodhub.menu.dto.MenuItemRequest;
import com.foodhub.menu.dto.MenuItemResponse;
import com.foodhub.menu.entity.Category;
import com.foodhub.menu.entity.MenuItem;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class MenuMapper {

    public MenuItem toEntity(MenuItemRequest request, Category category) {
        if (request == null) {
            return null;
        }
        MenuItem menuItem = new MenuItem();
        menuItem.setName(request.getName() != null ? request.getName().trim() : null);
        menuItem.setDescription(request.getDescription() != null ? request.getDescription().trim() : null);
        menuItem.setPrice(request.getPrice());
        menuItem.setImageUrl(request.getImageUrl() != null ? request.getImageUrl().trim() : null);
        menuItem.setAvailable(true);
        menuItem.setCategory(category);
        return menuItem;
    }

    public MenuItemResponse toResponse(MenuItem entity) {
        if (entity == null) {
            return null;
        }
        UUID categoryId = entity.getCategory() != null ? entity.getCategory().getId() : null;
        String categoryName = entity.getCategory() != null ? entity.getCategory().getName() : null;

        return new MenuItemResponse(
                entity.getId(),
                entity.getName(),
                entity.getDescription(),
                entity.getPrice(),
                entity.getImageUrl(),
                entity.getAvailable(),
                categoryId,
                categoryName,
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    public void updateEntityFromRequest(MenuItem entity, MenuItemRequest request, Category category) {
        if (entity == null || request == null) {
            return;
        }
        entity.setName(request.getName() != null ? request.getName().trim() : entity.getName());
        entity.setDescription(request.getDescription() != null ? request.getDescription().trim() : entity.getDescription());
        entity.setPrice(request.getPrice() != null ? request.getPrice() : entity.getPrice());
        entity.setImageUrl(request.getImageUrl() != null ? request.getImageUrl().trim() : entity.getImageUrl());
        if (category != null) {
            entity.setCategory(category);
        }
    }
}
