package com.foodhub.menu.controller;

import com.foodhub.menu.dto.CategoryRequest;
import com.foodhub.menu.dto.CategoryResponse;
import com.foodhub.menu.exception.DuplicateResourceException;
import com.foodhub.menu.exception.ResourceConflictException;
import com.foodhub.menu.exception.ResourceNotFoundException;
import com.foodhub.menu.service.CategoryService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CategoryController.class)
class CategoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CategoryService categoryService;

    private final UUID sampleId = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Test
    @DisplayName("POST /api/categories - Success returns 201")
    void testCreateCategory_Success() throws Exception {
        CategoryRequest request = new CategoryRequest("Beverages", "Refreshing cold and hot drinks");
        CategoryResponse response = new CategoryResponse(sampleId, "Beverages", "Refreshing cold and hot drinks",
                LocalDateTime.now(), LocalDateTime.now());

        when(categoryService.createCategory(any(CategoryRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(sampleId.toString()))
                .andExpect(jsonPath("$.name").value("Beverages"));
    }

    @Test
    @DisplayName("POST /api/categories - Validation failure on empty name returns 400")
    void testCreateCategory_InvalidInput_Returns400() throws Exception {
        CategoryRequest request = new CategoryRequest("", "Empty name");

        mockMvc.perform(post("/api/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.validationErrors.name").exists());
    }

    @Test
    @DisplayName("POST /api/categories - Duplicate category returns 409")
    void testCreateCategory_Duplicate_Returns409() throws Exception {
        CategoryRequest request = new CategoryRequest("Burgers", "Desc");
        when(categoryService.createCategory(any(CategoryRequest.class)))
                .thenThrow(new DuplicateResourceException("Category already exists with name: Burgers"));

        mockMvc.perform(post("/api/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Category already exists with name: Burgers"));
    }

    @Test
    @DisplayName("GET /api/categories - Returns list of categories with 200 OK")
    void testGetAllCategories() throws Exception {
        CategoryResponse response = new CategoryResponse(sampleId, "Burgers", "Desc", LocalDateTime.now(), LocalDateTime.now());
        when(categoryService.getAllCategories()).thenReturn(List.of(response));

        mockMvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Burgers"));
    }

    @Test
    @DisplayName("GET /api/categories/{id} - Found returns 200")
    void testGetCategoryById_Found() throws Exception {
        CategoryResponse response = new CategoryResponse(sampleId, "Burgers", "Desc", LocalDateTime.now(), LocalDateTime.now());
        when(categoryService.getCategoryById(sampleId)).thenReturn(response);

        mockMvc.perform(get("/api/categories/" + sampleId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(sampleId.toString()))
                .andExpect(jsonPath("$.name").value("Burgers"));
    }

    @Test
    @DisplayName("GET /api/categories/{id} - Not found returns 404")
    void testGetCategoryById_NotFound() throws Exception {
        when(categoryService.getCategoryById(sampleId))
                .thenThrow(new ResourceNotFoundException("Category not found with ID: " + sampleId));

        mockMvc.perform(get("/api/categories/" + sampleId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("DELETE /api/categories/{id} - Success returns 204")
    void testDeleteCategory_Success() throws Exception {
        doNothing().when(categoryService).deleteCategory(sampleId);

        mockMvc.perform(delete("/api/categories/" + sampleId))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("DELETE /api/categories/{id} - Conflict with assigned items returns 409")
    void testDeleteCategory_Conflict() throws Exception {
        doThrow(new ResourceConflictException("Cannot delete category because menu items are currently assigned to it."))
                .when(categoryService).deleteCategory(sampleId);

        mockMvc.perform(delete("/api/categories/" + sampleId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }
}
