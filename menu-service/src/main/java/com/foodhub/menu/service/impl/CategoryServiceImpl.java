package com.foodhub.menu.service.impl;

import com.foodhub.menu.dto.CategoryRequest;
import com.foodhub.menu.dto.CategoryResponse;
import com.foodhub.menu.entity.Category;
import com.foodhub.menu.exception.DuplicateResourceException;
import com.foodhub.menu.exception.ResourceConflictException;
import com.foodhub.menu.exception.ResourceNotFoundException;
import com.foodhub.menu.mapper.CategoryMapper;
import com.foodhub.menu.repository.CategoryRepository;
import com.foodhub.menu.repository.MenuRepository;
import com.foodhub.menu.service.CategoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class CategoryServiceImpl implements CategoryService {

    private final CategoryRepository categoryRepository;
    private final MenuRepository menuRepository;
    private final CategoryMapper categoryMapper;

    public CategoryServiceImpl(CategoryRepository categoryRepository,
                               MenuRepository menuRepository,
                               CategoryMapper categoryMapper) {
        this.categoryRepository = categoryRepository;
        this.menuRepository = menuRepository;
        this.categoryMapper = categoryMapper;
    }

    @Override
    @Transactional
    public CategoryResponse createCategory(CategoryRequest request) {
        String trimmedName = request.getName().trim();
        if (categoryRepository.existsByNameIgnoreCase(trimmedName)) {
            throw new DuplicateResourceException("Category already exists with name: " + trimmedName);
        }

        Category category = categoryMapper.toEntity(request);
        Category savedCategory = categoryRepository.save(category);
        return categoryMapper.toResponse(savedCategory);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CategoryResponse> getAllCategories() {
        return categoryRepository.findAll().stream()
                .map(categoryMapper::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public CategoryResponse getCategoryById(UUID id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with ID: " + id));
        return categoryMapper.toResponse(category);
    }

    @Override
    @Transactional
    public CategoryResponse updateCategory(UUID id, CategoryRequest request) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with ID: " + id));

        String trimmedName = request.getName().trim();
        if (categoryRepository.existsByNameIgnoreCaseAndIdNot(trimmedName, id)) {
            throw new DuplicateResourceException("Category name already in use by another category: " + trimmedName);
        }

        categoryMapper.updateEntityFromRequest(category, request);
        Category updatedCategory = categoryRepository.save(category);
        return categoryMapper.toResponse(updatedCategory);
    }

    @Override
    @Transactional
    public void deleteCategory(UUID id) {
        if (!categoryRepository.existsById(id)) {
            throw new ResourceNotFoundException("Category not found with ID: " + id);
        }

        if (menuRepository.existsByCategoryId(id)) {
            throw new ResourceConflictException("Cannot delete category with ID: " + id + " because menu items are currently assigned to it.");
        }

        categoryRepository.deleteById(id);
    }
}
