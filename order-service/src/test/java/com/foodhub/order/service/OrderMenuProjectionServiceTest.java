package com.foodhub.order.service;

import com.foodhub.order.entity.OrderMenuItem;
import com.foodhub.order.event.MenuItemEventPayload;
import com.foodhub.order.repository.OrderMenuItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderMenuProjectionServiceTest {

    @Mock
    private OrderMenuItemRepository orderMenuItemRepository;

    @InjectMocks
    private OrderMenuProjectionService projectionService;

    private final UUID sampleItemId = UUID.fromString("10101010-1010-1010-1010-101010101010");
    private MenuItemEventPayload sampleEvent;

    @BeforeEach
    void setUp() {
        sampleEvent = new MenuItemEventPayload(
                "evt-100",
                "MENU_ITEM_CREATED",
                1L,
                sampleItemId,
                "Seafood Kottu",
                "Spicy seafood kottu",
                new BigDecimal("1500.00"),
                "Kottu",
                "http://img.jpg",
                true,
                LocalDateTime.now()
        );
    }

    @Test
    @DisplayName("Process new item creation event saves new record to projection")
    void testProcessMenuEvent_NewItem_Success() {
        when(orderMenuItemRepository.findById(sampleItemId)).thenReturn(Optional.empty());

        projectionService.processMenuEvent(sampleEvent);

        ArgumentCaptor<OrderMenuItem> captor = ArgumentCaptor.forClass(OrderMenuItem.class);
        verify(orderMenuItemRepository, times(1)).save(captor.capture());

        OrderMenuItem saved = captor.getValue();
        assertEquals(sampleItemId, saved.getId());
        assertEquals("Seafood Kottu", saved.getName());
        assertEquals(new BigDecimal("1500.00"), saved.getPrice());
        assertEquals(1L, saved.getEventVersion());
        assertEquals("evt-100", saved.getLastEventId());
        assertTrue(saved.getAvailable());
    }

    @Test
    @DisplayName("Process update event updates existing record when version is higher")
    void testProcessMenuEvent_Update_Success() {
        OrderMenuItem existing = new OrderMenuItem(sampleItemId, "Old Name", "Old Desc",
                new BigDecimal("1400.00"), "Kottu", "old.jpg", true, 1L, "evt-old", LocalDateTime.now());

        when(orderMenuItemRepository.findById(sampleItemId)).thenReturn(Optional.of(existing));

        sampleEvent.setEventType("MENU_ITEM_UPDATED");
        sampleEvent.setEventVersion(2L);
        sampleEvent.setPrice(new BigDecimal("1600.00"));

        projectionService.processMenuEvent(sampleEvent);

        verify(orderMenuItemRepository, times(1)).save(existing);
        assertEquals(new BigDecimal("1600.00"), existing.getPrice());
        assertEquals(2L, existing.getEventVersion());
    }

    @Test
    @DisplayName("Idempotency: duplicate event with same lastEventId is ignored")
    void testProcessMenuEvent_DuplicateEvent_Ignored() {
        OrderMenuItem existing = new OrderMenuItem(sampleItemId, "Seafood Kottu", "Spicy",
                new BigDecimal("1500.00"), "Kottu", "http://img.jpg", true, 1L, "evt-100", LocalDateTime.now());

        when(orderMenuItemRepository.findById(sampleItemId)).thenReturn(Optional.of(existing));

        projectionService.processMenuEvent(sampleEvent);

        verify(orderMenuItemRepository, never()).save(any());
    }

    @Test
    @DisplayName("Out-of-order event with lower eventVersion is ignored")
    void testProcessMenuEvent_OutOfOrder_Ignored() {
        OrderMenuItem existing = new OrderMenuItem(sampleItemId, "Seafood Kottu", "Spicy",
                new BigDecimal("1500.00"), "Kottu", "http://img.jpg", true, 3L, "evt-3", LocalDateTime.now());

        when(orderMenuItemRepository.findById(sampleItemId)).thenReturn(Optional.of(existing));

        sampleEvent.setEventVersion(2L); // Lower than 3L
        projectionService.processMenuEvent(sampleEvent);

        verify(orderMenuItemRepository, never()).save(any());
    }

    @Test
    @DisplayName("Process deletion event marks item unavailable in projection")
    void testProcessMenuEvent_Deleted_MarksUnavailable() {
        OrderMenuItem existing = new OrderMenuItem(sampleItemId, "Seafood Kottu", "Spicy",
                new BigDecimal("1500.00"), "Kottu", "http://img.jpg", true, 1L, "evt-1", LocalDateTime.now());

        when(orderMenuItemRepository.findById(sampleItemId)).thenReturn(Optional.of(existing));

        sampleEvent.setEventType("MENU_ITEM_DELETED");
        sampleEvent.setEventVersion(2L);

        projectionService.processMenuEvent(sampleEvent);

        verify(orderMenuItemRepository, times(1)).save(existing);
        assertFalse(existing.getAvailable());
    }
}
