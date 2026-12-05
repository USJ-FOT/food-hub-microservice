package com.foodhub.menu.mapper;

import com.foodhub.menu.dto.CategoryRequest;
import com.foodhub.menu.dto.CategoryResponse;
import com.foodhub.menu.entity.Category;
import org.springframework.stereotype.Component;

@Component
public class CategoryMapper {

    public Category toEntity(CategoryRequest request) {
        if (request == null) {
            return null;
        }
        Category category = new Category();
        category.setName(request.getName() != null ? request.getName().trim() : null);
        category.setDescription(request.getDescription() != null ? request.getDescription().trim() : null);
        return category;
    }

    public CategoryResponse toResponse(Category entity) {
        if (entity == null) {
            return null;
        }
        return new CategoryResponse(
                entity.getId(),
                entity.getName(),
                entity.getDescription(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    public void updateEntityFromRequest(Category entity, CategoryRequest request) {
        if (entity == null || request == null) {
            return;
        }
        entity.setName(request.getName() != null ? request.getName().trim() : entity.getName());
        entity.setDescription(request.getDescription() != null ? request.getDescription().trim() : entity.getDescription());
    }
}
