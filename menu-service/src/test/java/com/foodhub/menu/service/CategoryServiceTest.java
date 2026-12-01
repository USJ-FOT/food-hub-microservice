package com.foodhub.menu.service;

import com.foodhub.menu.dto.CategoryRequest;
import com.foodhub.menu.dto.CategoryResponse;
import com.foodhub.menu.entity.Category;
import com.foodhub.menu.exception.DuplicateResourceException;
import com.foodhub.menu.exception.ResourceConflictException;
import com.foodhub.menu.exception.ResourceNotFoundException;
import com.foodhub.menu.mapper.CategoryMapper;
import com.foodhub.menu.repository.CategoryRepository;
import com.foodhub.menu.repository.MenuRepository;
import com.foodhub.menu.service.impl.CategoryServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private MenuRepository menuRepository;

    @Mock
    private CategoryMapper categoryMapper;

    @InjectMocks
    private CategoryServiceImpl categoryService;

    private final UUID sampleId = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private final UUID notFoundId = UUID.fromString("99999999-9999-9999-9999-999999999999");

    private Category category;
    private CategoryRequest categoryRequest;
    private CategoryResponse categoryResponse;

    @BeforeEach
    void setUp() {
        category = new Category(sampleId, "Burgers", "Juicy burgers");
        category.setCreatedAt(LocalDateTime.now());
        category.setUpdatedAt(LocalDateTime.now());

        categoryRequest = new CategoryRequest("Burgers", "Juicy burgers");
        categoryResponse = new CategoryResponse(sampleId, "Burgers", "Juicy burgers", category.getCreatedAt(), category.getUpdatedAt());
    }

    @Test
    @DisplayName("Create category successfully")
    void testCreateCategory_Success() {
        when(categoryRepository.existsByNameIgnoreCase("Burgers")).thenReturn(false);
        when(categoryMapper.toEntity(categoryRequest)).thenReturn(category);
        when(categoryRepository.save(category)).thenReturn(category);
        when(categoryMapper.toResponse(category)).thenReturn(categoryResponse);

        CategoryResponse result = categoryService.createCategory(categoryRequest);

        assertNotNull(result);
        assertEquals("Burgers", result.getName());
        verify(categoryRepository, times(1)).save(category);
    }

    @Test
    @DisplayName("Create duplicate category throws DuplicateResourceException")
    void testCreateCategory_DuplicateName_ThrowsException() {
        when(categoryRepository.existsByNameIgnoreCase("Burgers")).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> categoryService.createCategory(categoryRequest));
        verify(categoryRepository, never()).save(any());
    }

    @Test
    @DisplayName("Get all categories returns list")
    void testGetAllCategories_Success() {
        when(categoryRepository.findAll()).thenReturn(List.of(category));
        when(categoryMapper.toResponse(category)).thenReturn(categoryResponse);

        List<CategoryResponse> result = categoryService.getAllCategories();

        assertEquals(1, result.size());
        assertEquals("Burgers", result.get(0).getName());
    }

    @Test
    @DisplayName("Get category by ID when found")
    void testGetCategoryById_Found() {
        when(categoryRepository.findById(sampleId)).thenReturn(Optional.of(category));
        when(categoryMapper.toResponse(category)).thenReturn(categoryResponse);

        CategoryResponse result = categoryService.getCategoryById(sampleId);

        assertNotNull(result);
        assertEquals(sampleId, result.getId());
    }

    @Test
    @DisplayName("Get category by ID when not found throws ResourceNotFoundException")
    void testGetCategoryById_NotFound_ThrowsException() {
        when(categoryRepository.findById(notFoundId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> categoryService.getCategoryById(notFoundId));
    }

    @Test
    @DisplayName("Update category successfully")
    void testUpdateCategory_Success() {
        CategoryRequest updateRequest = new CategoryRequest("Gourmet Burgers", "Updated description");
        when(categoryRepository.findById(sampleId)).thenReturn(Optional.of(category));
        when(categoryRepository.existsByNameIgnoreCaseAndIdNot("Gourmet Burgers", sampleId)).thenReturn(false);
        when(categoryRepository.save(category)).thenReturn(category);
        when(categoryMapper.toResponse(category)).thenReturn(categoryResponse);

        CategoryResponse result = categoryService.updateCategory(sampleId, updateRequest);

        assertNotNull(result);
        verify(categoryMapper, times(1)).updateEntityFromRequest(category, updateRequest);
        verify(categoryRepository, times(1)).save(category);
    }

    @Test
    @DisplayName("Update category with duplicate name throws DuplicateResourceException")
    void testUpdateCategory_DuplicateName_ThrowsException() {
        CategoryRequest updateRequest = new CategoryRequest("Pizzas", "Duplicate name");
        when(categoryRepository.findById(sampleId)).thenReturn(Optional.of(category));
        when(categoryRepository.existsByNameIgnoreCaseAndIdNot("Pizzas", sampleId)).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> categoryService.updateCategory(sampleId, updateRequest));
        verify(categoryRepository, never()).save(any());
    }

    @Test
    @DisplayName("Delete category successfully when no menu items assigned")
    void testDeleteCategory_Success() {
        when(categoryRepository.existsById(sampleId)).thenReturn(true);
        when(menuRepository.existsByCategoryId(sampleId)).thenReturn(false);

        categoryService.deleteCategory(sampleId);

        verify(categoryRepository, times(1)).deleteById(sampleId);
    }

    @Test
    @DisplayName("Delete category fails when menu items are assigned")
    void testDeleteCategory_WithAssignedMenuItems_ThrowsException() {
        when(categoryRepository.existsById(sampleId)).thenReturn(true);
        when(menuRepository.existsByCategoryId(sampleId)).thenReturn(true);

        assertThrows(ResourceConflictException.class, () -> categoryService.deleteCategory(sampleId));
        verify(categoryRepository, never()).deleteById(any(UUID.class));
    }

    @Test
    @DisplayName("Delete category fails when category does not exist")
    void testDeleteCategory_NotFound_ThrowsException() {
        when(categoryRepository.existsById(notFoundId)).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> categoryService.deleteCategory(notFoundId));
        verify(categoryRepository, never()).deleteById(any(UUID.class));
    }
}
