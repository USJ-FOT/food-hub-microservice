package com.foodhub.menu.service.impl;

import com.foodhub.menu.dto.AvailabilityRequest;
import com.foodhub.menu.dto.MenuItemRequest;
import com.foodhub.menu.dto.MenuItemResponse;
import com.foodhub.menu.entity.Category;
import com.foodhub.menu.entity.MenuItem;
import com.foodhub.menu.event.MenuItemEvent;
import com.foodhub.menu.exception.InvalidRequestException;
import com.foodhub.menu.exception.ResourceNotFoundException;
import com.foodhub.menu.mapper.MenuMapper;
import com.foodhub.menu.producer.MenuEventProducer;
import com.foodhub.menu.repository.CategoryRepository;
import com.foodhub.menu.repository.MenuRepository;
import com.foodhub.menu.service.MenuService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class MenuServiceImpl implements MenuService {

    private static final Logger log = LoggerFactory.getLogger(MenuServiceImpl.class);

    private final MenuRepository menuRepository;
    private final CategoryRepository categoryRepository;
    private final MenuMapper menuMapper;
    private final MenuEventProducer menuEventProducer;

    public MenuServiceImpl(MenuRepository menuRepository,
                           CategoryRepository categoryRepository,
                           MenuMapper menuMapper,
                           MenuEventProducer menuEventProducer) {
        this.menuRepository = menuRepository;
        this.categoryRepository = categoryRepository;
        this.menuMapper = menuMapper;
        this.menuEventProducer = menuEventProducer;
    }

    @Override
    @Transactional
    public MenuItemResponse createMenuItem(MenuItemRequest request) {
        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with ID: " + request.getCategoryId()));

        MenuItem menuItem = menuMapper.toEntity(request, category);
        MenuItem savedMenuItem = menuRepository.save(menuItem);
        menuRepository.flush();
        MenuItemResponse response = menuMapper.toResponse(savedMenuItem);

        publishMenuItemEvent(savedMenuItem, MenuItemEvent.EventType.MENU_ITEM_CREATED);
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MenuItemResponse> getAllMenuItems() {
        return menuRepository.findAll().stream()
                .map(menuMapper::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public MenuItemResponse getMenuItemById(UUID id) {
        MenuItem menuItem = menuRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Menu item not found with ID: " + id));
        return menuMapper.toResponse(menuItem);
    }

    @Override
    @Transactional
    public MenuItemResponse updateMenuItem(UUID id, MenuItemRequest request) {
        MenuItem menuItem = menuRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Menu item not found with ID: " + id));

        Category category = menuItem.getCategory();
        if (request.getCategoryId() != null && !request.getCategoryId().equals(category.getId())) {
            category = categoryRepository.findById(request.getCategoryId())
                    .orElseThrow(() -> new ResourceNotFoundException("Category not found with ID: " + request.getCategoryId()));
        }

        menuMapper.updateEntityFromRequest(menuItem, request, category);
        MenuItem updatedMenuItem = menuRepository.save(menuItem);
        menuRepository.flush();
        MenuItemResponse response = menuMapper.toResponse(updatedMenuItem);

        publishMenuItemEvent(updatedMenuItem, MenuItemEvent.EventType.MENU_ITEM_UPDATED);
        return response;
    }

    @Override
    @Transactional
    public void deleteMenuItem(UUID id) {
        MenuItem menuItem = menuRepository.findById(id).orElse(null);
        if (menuItem != null) {
            menuRepository.delete(menuItem);
            menuRepository.flush();
            publishMenuItemEvent(menuItem, MenuItemEvent.EventType.MENU_ITEM_DELETED);
            return;
        }

        if (!menuRepository.existsById(id)) {
            throw new ResourceNotFoundException("Menu item not found with ID: " + id);
        }
        menuRepository.deleteById(id);
    }

    @Override
    @Transactional
    public MenuItemResponse updateAvailability(UUID id, AvailabilityRequest request) {
        MenuItem menuItem = menuRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Menu item not found with ID: " + id));

        menuItem.setAvailable(request.getAvailable());
        MenuItem updatedMenuItem = menuRepository.save(menuItem);
        menuRepository.flush();
        MenuItemResponse response = menuMapper.toResponse(updatedMenuItem);

        publishMenuItemEvent(updatedMenuItem, MenuItemEvent.EventType.MENU_ITEM_AVAILABILITY_CHANGED);
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MenuItemResponse> getMenuItemsByCategory(UUID categoryId) {
        if (!categoryRepository.existsById(categoryId)) {
            throw new ResourceNotFoundException("Category not found with ID: " + categoryId);
        }
        return menuRepository.findByCategoryId(categoryId).stream()
                .map(menuMapper::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<MenuItemResponse> searchMenuItemsByName(String name) {
        if (name == null || name.trim().isEmpty()) {
            return getAllMenuItems();
        }
        return menuRepository.findByNameContainingIgnoreCase(name.trim()).stream()
                .map(menuMapper::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<MenuItemResponse> getAvailableMenuItems() {
        return menuRepository.findByAvailable(true).stream()
                .map(menuMapper::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<MenuItemResponse> getUnavailableMenuItems() {
        return menuRepository.findByAvailable(false).stream()
                .map(menuMapper::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<MenuItemResponse> filterMenuItemsByPrice(BigDecimal minPrice, BigDecimal maxPrice) {
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new InvalidRequestException("Minimum price cannot be greater than maximum price");
        }

        if (minPrice != null && minPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidRequestException("Minimum price cannot be negative");
        }

        if (maxPrice != null && maxPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidRequestException("Maximum price cannot be negative");
        }

        List<MenuItem> items;
        if (minPrice == null && maxPrice == null) {
            items = menuRepository.findAll();
        } else if (minPrice != null && maxPrice == null) {
            items = menuRepository.findByPriceGreaterThanEqual(minPrice);
        } else if (minPrice == null) {
            items = menuRepository.findByPriceLessThanEqual(maxPrice);
        } else {
            items = menuRepository.findByPriceRange(minPrice, maxPrice);
        }

        return items.stream()
                .map(menuMapper::toResponse)
                .collect(Collectors.toList());
    }

    private void publishMenuItemEvent(MenuItem item, MenuItemEvent.EventType eventType) {
        try {
            String categoryName = (item.getCategory() != null) ? item.getCategory().getName() : "General";
            Long version = item.getVersion() != null ? item.getVersion() : 1L;

            MenuItemEvent event = new MenuItemEvent(
                    eventType,
                    version,
                    item.getId(),
                    item.getName(),
                    item.getDescription(),
                    item.getPrice(),
                    categoryName,
                    item.getImageUrl(),
                    item.getAvailable()
            );

            menuEventProducer.publishMenuItemEvent(event);
        } catch (Exception e) {
            log.error("Failed to publish MenuItemEvent [{}] for item {}: {}",
                    eventType, item.getId(), e.getMessage(), e);
        }
    }
}
