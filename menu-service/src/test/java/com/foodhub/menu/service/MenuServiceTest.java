package com.foodhub.menu.service;

import com.foodhub.menu.dto.AvailabilityRequest;
import com.foodhub.menu.dto.MenuItemRequest;
import com.foodhub.menu.dto.MenuItemResponse;
import com.foodhub.menu.entity.Category;
import com.foodhub.menu.entity.MenuItem;
import com.foodhub.menu.exception.InvalidRequestException;
import com.foodhub.menu.exception.ResourceNotFoundException;
import com.foodhub.menu.mapper.MenuMapper;
import com.foodhub.menu.producer.MenuEventProducer;
import com.foodhub.menu.repository.CategoryRepository;
import com.foodhub.menu.repository.MenuRepository;
import com.foodhub.menu.service.impl.MenuServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MenuServiceTest {

    @Mock
    private MenuRepository menuRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private MenuMapper menuMapper;

    @Mock
    private MenuEventProducer menuEventProducer;

    @InjectMocks
    private MenuServiceImpl menuService;

    private final UUID sampleCategoryId = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private final UUID sampleItemId = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private final UUID notFoundId = UUID.fromString("99999999-9999-9999-9999-999999999999");

    private Category category;
    private MenuItem menuItem;
    private MenuItemRequest menuItemRequest;
    private MenuItemResponse menuItemResponse;

    @BeforeEach
    void setUp() {
        category = new Category(sampleCategoryId, "Burgers", "Juicy burgers");
        menuItem = new MenuItem(sampleItemId, "Chicken Burger", "Grilled chicken burger",
                new BigDecimal("1250.00"), "http://image.url", true, category);
        menuItem.setCreatedAt(LocalDateTime.now());
        menuItem.setUpdatedAt(LocalDateTime.now());

        menuItemRequest = new MenuItemRequest("Chicken Burger", "Grilled chicken burger",
                new BigDecimal("1250.00"), "http://image.url", sampleCategoryId);

        menuItemResponse = new MenuItemResponse(sampleItemId, "Chicken Burger", "Grilled chicken burger",
                new BigDecimal("1250.00"), "http://image.url", true, sampleCategoryId, "Burgers",
                menuItem.getCreatedAt(), menuItem.getUpdatedAt());
    }

    @Test
    @DisplayName("Create food item successfully")
    void testCreateMenuItem_Success() {
        when(categoryRepository.findById(sampleCategoryId)).thenReturn(Optional.of(category));
        when(menuMapper.toEntity(menuItemRequest, category)).thenReturn(menuItem);
        when(menuRepository.save(menuItem)).thenReturn(menuItem);
        when(menuMapper.toResponse(menuItem)).thenReturn(menuItemResponse);

        MenuItemResponse result = menuService.createMenuItem(menuItemRequest);

        assertNotNull(result);
        assertEquals("Chicken Burger", result.getName());
        verify(menuRepository, times(1)).save(menuItem);
    }

    @Test
    @DisplayName("Create food item with non-existing category throws ResourceNotFoundException")
    void testCreateMenuItem_InvalidCategory_ThrowsException() {
        when(categoryRepository.findById(notFoundId)).thenReturn(Optional.empty());
        menuItemRequest.setCategoryId(notFoundId);

        assertThrows(ResourceNotFoundException.class, () -> menuService.createMenuItem(menuItemRequest));
        verify(menuRepository, never()).save(any());
    }

    @Test
    @DisplayName("Get all food items successfully")
    void testGetAllMenuItems_Success() {
        when(menuRepository.findAll()).thenReturn(List.of(menuItem));
        when(menuMapper.toResponse(menuItem)).thenReturn(menuItemResponse);

        List<MenuItemResponse> result = menuService.getAllMenuItems();

        assertEquals(1, result.size());
        assertEquals("Chicken Burger", result.get(0).getName());
    }

    @Test
    @DisplayName("Get food item by ID when found")
    void testGetMenuItemById_Found() {
        when(menuRepository.findById(sampleItemId)).thenReturn(Optional.of(menuItem));
        when(menuMapper.toResponse(menuItem)).thenReturn(menuItemResponse);

        MenuItemResponse result = menuService.getMenuItemById(sampleItemId);

        assertNotNull(result);
        assertEquals(sampleItemId, result.getId());
    }

    @Test
    @DisplayName("Get food item by ID when not found throws ResourceNotFoundException")
    void testGetMenuItemById_NotFound() {
        when(menuRepository.findById(notFoundId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> menuService.getMenuItemById(notFoundId));
    }

    @Test
    @DisplayName("Update food item successfully")
    void testUpdateMenuItem_Success() {
        MenuItemRequest updateRequest = new MenuItemRequest("Large Chicken Burger", "Updated desc",
                new BigDecimal("1450.00"), "http://image.url", sampleCategoryId);

        when(menuRepository.findById(sampleItemId)).thenReturn(Optional.of(menuItem));
        when(menuRepository.save(menuItem)).thenReturn(menuItem);
        when(menuMapper.toResponse(menuItem)).thenReturn(menuItemResponse);

        MenuItemResponse result = menuService.updateMenuItem(sampleItemId, updateRequest);

        assertNotNull(result);
        verify(menuMapper, times(1)).updateEntityFromRequest(menuItem, updateRequest, category);
        verify(menuRepository, times(1)).save(menuItem);
    }

    @Test
    @DisplayName("Delete food item successfully")
    void testDeleteMenuItem_Success() {
        when(menuRepository.findById(sampleItemId)).thenReturn(Optional.of(menuItem));

        menuService.deleteMenuItem(sampleItemId);

        verify(menuRepository, times(1)).delete(menuItem);
    }

    @Test
    @DisplayName("Delete food item when not found throws ResourceNotFoundException")
    void testDeleteMenuItem_NotFound() {
        when(menuRepository.findById(notFoundId)).thenReturn(Optional.empty());
        when(menuRepository.existsById(notFoundId)).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> menuService.deleteMenuItem(notFoundId));
        verify(menuRepository, never()).deleteById(any(UUID.class));
    }

    @Test
    @DisplayName("Change food availability")
    void testUpdateAvailability_Success() {
        AvailabilityRequest availReq = new AvailabilityRequest(false);
        when(menuRepository.findById(sampleItemId)).thenReturn(Optional.of(menuItem));
        when(menuRepository.save(menuItem)).thenReturn(menuItem);

        menuItemResponse.setAvailable(false);
        when(menuMapper.toResponse(menuItem)).thenReturn(menuItemResponse);

        MenuItemResponse result = menuService.updateAvailability(sampleItemId, availReq);

        assertNotNull(result);
        assertFalse(result.getAvailable());
        verify(menuRepository, times(1)).save(menuItem);
    }

    @Test
    @DisplayName("Get food items by category")
    void testGetMenuItemsByCategory_Success() {
        when(categoryRepository.existsById(sampleCategoryId)).thenReturn(true);
        when(menuRepository.findByCategoryId(sampleCategoryId)).thenReturn(List.of(menuItem));
        when(menuMapper.toResponse(menuItem)).thenReturn(menuItemResponse);

        List<MenuItemResponse> result = menuService.getMenuItemsByCategory(sampleCategoryId);

        assertEquals(1, result.size());
    }

    @Test
    @DisplayName("Get food items by category throws 404 when category does not exist")
    void testGetMenuItemsByCategory_CategoryNotFound() {
        when(categoryRepository.existsById(notFoundId)).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> menuService.getMenuItemsByCategory(notFoundId));
    }

    @Test
    @DisplayName("Search food items by name")
    void testSearchMenuItemsByName() {
        when(menuRepository.findByNameContainingIgnoreCase("chicken")).thenReturn(List.of(menuItem));
        when(menuMapper.toResponse(menuItem)).thenReturn(menuItemResponse);

        List<MenuItemResponse> result = menuService.searchMenuItemsByName("chicken");

        assertEquals(1, result.size());
    }

    @Test
    @DisplayName("Filter food items by valid price range")
    void testFilterMenuItemsByPrice_Success() {
        BigDecimal min = new BigDecimal("500.00");
        BigDecimal max = new BigDecimal("2000.00");
        when(menuRepository.findByPriceRange(min, max)).thenReturn(List.of(menuItem));
        when(menuMapper.toResponse(menuItem)).thenReturn(menuItemResponse);

        List<MenuItemResponse> result = menuService.filterMenuItemsByPrice(min, max);

        assertEquals(1, result.size());
    }

    @Test
    @DisplayName("Filter food items with minPrice > maxPrice throws InvalidRequestException")
    void testFilterMenuItemsByPrice_InvalidRange() {
        BigDecimal min = new BigDecimal("2000.00");
        BigDecimal max = new BigDecimal("500.00");

        assertThrows(InvalidRequestException.class, () -> menuService.filterMenuItemsByPrice(min, max));
        verify(menuRepository, never()).findByPriceRange(any(), any());
    }

    @Test
    @DisplayName("Filter food items with minPrice only uses findByPriceGreaterThanEqual")
    void testFilterMenuItemsByPrice_MinOnly() {
        BigDecimal min = new BigDecimal("500.00");
        when(menuRepository.findByPriceGreaterThanEqual(min)).thenReturn(List.of(menuItem));
        when(menuMapper.toResponse(menuItem)).thenReturn(menuItemResponse);

        List<MenuItemResponse> result = menuService.filterMenuItemsByPrice(min, null);

        assertEquals(1, result.size());
        verify(menuRepository, times(1)).findByPriceGreaterThanEqual(min);
        verify(menuRepository, never()).findByPriceRange(any(), any());
    }

    @Test
    @DisplayName("Filter food items with maxPrice only uses findByPriceLessThanEqual")
    void testFilterMenuItemsByPrice_MaxOnly() {
        BigDecimal max = new BigDecimal("2000.00");
        when(menuRepository.findByPriceLessThanEqual(max)).thenReturn(List.of(menuItem));
        when(menuMapper.toResponse(menuItem)).thenReturn(menuItemResponse);

        List<MenuItemResponse> result = menuService.filterMenuItemsByPrice(null, max);

        assertEquals(1, result.size());
        verify(menuRepository, times(1)).findByPriceLessThanEqual(max);
        verify(menuRepository, never()).findByPriceRange(any(), any());
    }

    @Test
    @DisplayName("Filter food items with no bounds returns all items")
    void testFilterMenuItemsByPrice_NoBounds() {
        when(menuRepository.findAll()).thenReturn(List.of(menuItem));
        when(menuMapper.toResponse(menuItem)).thenReturn(menuItemResponse);

        List<MenuItemResponse> result = menuService.filterMenuItemsByPrice(null, null);

        assertEquals(1, result.size());
        verify(menuRepository, times(1)).findAll();
        verify(menuRepository, never()).findByPriceRange(any(), any());
    }
}
