package com.foodhub.menu.controller;

import com.foodhub.menu.dto.AvailabilityRequest;
import com.foodhub.menu.dto.MenuItemRequest;
import com.foodhub.menu.dto.MenuItemResponse;
import com.foodhub.menu.exception.InvalidRequestException;
import com.foodhub.menu.exception.ResourceNotFoundException;
import com.foodhub.menu.service.MenuService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MenuController.class)
class MenuControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private MenuService menuService;

    private final UUID sampleItemId = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private final UUID sampleCategoryId = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Test
    @DisplayName("POST /api/menu - Success returns 201")
    void testCreateMenuItem_Success() throws Exception {
        MenuItemRequest request = new MenuItemRequest("Chicken Burger", "Tasty burger",
                new BigDecimal("1250.00"), "http://image.url", sampleCategoryId);
        MenuItemResponse response = new MenuItemResponse(sampleItemId, "Chicken Burger", "Tasty burger",
                new BigDecimal("1250.00"), "http://image.url", true, sampleCategoryId, "Burgers",
                LocalDateTime.now(), LocalDateTime.now());

        when(menuService.createMenuItem(any(MenuItemRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/menu")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(sampleItemId.toString()))
                .andExpect(jsonPath("$.name").value("Chicken Burger"))
                .andExpect(jsonPath("$.price").value(1250.00));
    }

    @Test
    @DisplayName("POST /api/menu - Invalid price returns 400")
    void testCreateMenuItem_InvalidPrice_Returns400() throws Exception {
        MenuItemRequest request = new MenuItemRequest("Chicken Burger", "Tasty burger",
                new BigDecimal("0.00"), "http://image.url", sampleCategoryId);

        mockMvc.perform(post("/api/menu")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.validationErrors.price").exists());
    }

    @Test
    @DisplayName("POST /api/menu - Missing category returns 400")
    void testCreateMenuItem_MissingCategory_Returns400() throws Exception {
        MenuItemRequest request = new MenuItemRequest("Chicken Burger", "Tasty burger",
                new BigDecimal("1250.00"), "http://image.url", null);

        mockMvc.perform(post("/api/menu")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.validationErrors.categoryId").exists());
    }

    @Test
    @DisplayName("GET /api/menu - Returns all items with 200 OK")
    void testGetAllMenuItems() throws Exception {
        MenuItemResponse response = new MenuItemResponse(sampleItemId, "Chicken Burger", "Tasty burger",
                new BigDecimal("1250.00"), "http://image.url", true, sampleCategoryId, "Burgers",
                LocalDateTime.now(), LocalDateTime.now());

        when(menuService.getAllMenuItems()).thenReturn(List.of(response));

        mockMvc.perform(get("/api/menu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Chicken Burger"));
    }

    @Test
    @DisplayName("GET /api/menu/{id} - Found returns 200")
    void testGetMenuItemById_Found() throws Exception {
        MenuItemResponse response = new MenuItemResponse(sampleItemId, "Chicken Burger", "Tasty burger",
                new BigDecimal("1250.00"), "http://image.url", true, sampleCategoryId, "Burgers",
                LocalDateTime.now(), LocalDateTime.now());

        when(menuService.getMenuItemById(sampleItemId)).thenReturn(response);

        mockMvc.perform(get("/api/menu/" + sampleItemId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(sampleItemId.toString()));
    }

    @Test
    @DisplayName("GET /api/menu/{id} - Not found returns 404")
    void testGetMenuItemById_NotFound() throws Exception {
        when(menuService.getMenuItemById(sampleItemId))
                .thenThrow(new ResourceNotFoundException("Menu item not found with ID: " + sampleItemId));

        mockMvc.perform(get("/api/menu/" + sampleItemId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("PATCH /api/menu/{id}/availability - Updates availability")
    void testUpdateAvailability() throws Exception {
        AvailabilityRequest availReq = new AvailabilityRequest(false);
        MenuItemResponse response = new MenuItemResponse(sampleItemId, "Chicken Burger", "Tasty burger",
                new BigDecimal("1250.00"), "http://image.url", false, sampleCategoryId, "Burgers",
                LocalDateTime.now(), LocalDateTime.now());

        when(menuService.updateAvailability(eq(sampleItemId), any(AvailabilityRequest.class))).thenReturn(response);

        mockMvc.perform(patch("/api/menu/" + sampleItemId + "/availability")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(availReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false));
    }

    @Test
    @DisplayName("GET /api/menu/filter - Invalid price range returns 400")
    void testFilterMenuItemsByPrice_InvalidRange() throws Exception {
        when(menuService.filterMenuItemsByPrice(any(), any()))
                .thenThrow(new InvalidRequestException("Minimum price cannot be greater than maximum price"));

        mockMvc.perform(get("/api/menu/filter?minPrice=2000&maxPrice=500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Minimum price cannot be greater than maximum price"));
    }

    @Test
    @DisplayName("DELETE /api/menu - Unsupported method returns 405")
    void testMethodNotSupported_Returns405() throws Exception {
        mockMvc.perform(delete("/api/menu"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }
}
