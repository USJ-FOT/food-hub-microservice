package com.foodhub.kitchen.service;

import com.foodhub.kitchen.dto.KitchenTicketItemRequest;
import com.foodhub.kitchen.dto.KitchenTicketRequest;
import com.foodhub.kitchen.dto.KitchenTicketResponse;
import com.foodhub.kitchen.dto.TicketStatusUpdateRequest;
import com.foodhub.kitchen.entity.KitchenTicket;
import com.foodhub.kitchen.entity.KitchenTicketItem;
import com.foodhub.kitchen.enums.TicketStatus;
import com.foodhub.kitchen.event.TicketReadyEvent;
import com.foodhub.kitchen.event.TicketStatusChangedEvent;
import com.foodhub.kitchen.exception.DuplicateResourceException;
import com.foodhub.kitchen.exception.InvalidStatusTransitionException;
import com.foodhub.kitchen.exception.ResourceNotFoundException;
import com.foodhub.kitchen.mapper.KitchenTicketMapper;
import com.foodhub.kitchen.repository.KitchenTicketRepository;
import com.foodhub.kitchen.service.impl.KitchenTicketServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class KitchenTicketServiceImplTest {

    private static final UUID TICKET_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID ORDER_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");

    @Mock
    private KitchenTicketRepository ticketRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private KitchenTicketServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new KitchenTicketServiceImpl(ticketRepository, new KitchenTicketMapper(), eventPublisher);
    }

    private KitchenTicketRequest validRequest() {
        KitchenTicketRequest request = new KitchenTicketRequest();
        request.setOrderId(ORDER_ID);
        request.setSpecialInstructions("  No peanuts  ");
        request.setItems(List.of(new KitchenTicketItemRequest(" Chicken Kottu ", 2, "Extra spicy")));
        return request;
    }

    private KitchenTicket ticketWithStatus(TicketStatus status) {
        KitchenTicket ticket = new KitchenTicket();
        ticket.setId(TICKET_ID);
        ticket.setOrderId(ORDER_ID);
        ticket.setStatus(status);
        ticket.setUpdatedAt(LocalDateTime.now());
        ticket.addItem(new KitchenTicketItem("Chicken Kottu", 2, null));
        return ticket;
    }

    @Test
    @DisplayName("createTicket saves a RECEIVED ticket with normalized text")
    void createTicket_success() {
        when(ticketRepository.existsByOrderId(ORDER_ID)).thenReturn(false);
        when(ticketRepository.saveAndFlush(any(KitchenTicket.class))).thenAnswer(inv -> {
            KitchenTicket t = inv.getArgument(0);
            t.setId(TICKET_ID);
            return t;
        });

        KitchenTicketResponse response = service.createTicket(validRequest());

        assertThat(response.getId()).isEqualTo(TICKET_ID);
        assertThat(response.getStatus()).isEqualTo(TicketStatus.RECEIVED);
        assertThat(response.getSpecialInstructions()).isEqualTo("No peanuts");
        assertThat(response.getItems()).singleElement()
                .satisfies(item -> {
                    assertThat(item.getItemName()).isEqualTo("Chicken Kottu");
                    assertThat(item.getQuantity()).isEqualTo(2);
                });
    }

    @Test
    @DisplayName("createTicket rejects a second ticket for the same order")
    void createTicket_duplicateOrder() {
        when(ticketRepository.existsByOrderId(ORDER_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.createTicket(validRequest()))
                .isInstanceOf(DuplicateResourceException.class);
        verify(ticketRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("createTicket maps a unique-constraint race to DuplicateResourceException")
    void createTicket_concurrentDuplicate() {
        when(ticketRepository.existsByOrderId(ORDER_ID)).thenReturn(false);
        when(ticketRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk"));

        assertThatThrownBy(() -> service.createTicket(validRequest()))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @ParameterizedTest(name = "{0} -> {1} succeeds")
    @CsvSource({"RECEIVED, PREPARING", "PREPARING, READY"})
    void updateStatus_validTransitions(TicketStatus from, TicketStatus to) {
        when(ticketRepository.findWithItemsById(TICKET_ID)).thenReturn(Optional.of(ticketWithStatus(from)));
        when(ticketRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        KitchenTicketResponse response = service.updateStatus(TICKET_ID, new TicketStatusUpdateRequest(to));

        assertThat(response.getStatus()).isEqualTo(to);
    }

    @ParameterizedTest(name = "{0} -> {1} is rejected")
    @CsvSource({
            "RECEIVED, RECEIVED", "RECEIVED, READY",
            "PREPARING, RECEIVED", "PREPARING, PREPARING",
            "READY, RECEIVED", "READY, PREPARING", "READY, READY"
    })
    void updateStatus_invalidTransitions(TicketStatus from, TicketStatus to) {
        when(ticketRepository.findWithItemsById(TICKET_ID)).thenReturn(Optional.of(ticketWithStatus(from)));

        assertThatThrownBy(() -> service.updateStatus(TICKET_ID, new TicketStatusUpdateRequest(to)))
                .isInstanceOf(InvalidStatusTransitionException.class);
        verify(ticketRepository, never()).saveAndFlush(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    @DisplayName("Moving to READY publishes TicketStatusChangedEvent and TicketReadyEvent")
    void updateStatus_readyPublishesEvent() {
        when(ticketRepository.findWithItemsById(TICKET_ID))
                .thenReturn(Optional.of(ticketWithStatus(TicketStatus.PREPARING)));
        when(ticketRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        service.updateStatus(TICKET_ID, new TicketStatusUpdateRequest(TicketStatus.READY));

        ArgumentCaptor<TicketReadyEvent> readyCaptor = ArgumentCaptor.forClass(TicketReadyEvent.class);
        verify(eventPublisher).publishEvent(readyCaptor.capture());
        assertThat(readyCaptor.getValue().ticketId()).isEqualTo(TICKET_ID);
        assertThat(readyCaptor.getValue().orderId()).isEqualTo(ORDER_ID);

        ArgumentCaptor<TicketStatusChangedEvent> statusCaptor = ArgumentCaptor.forClass(TicketStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(statusCaptor.capture());
        assertThat(statusCaptor.getValue().previousStatus()).isEqualTo(TicketStatus.PREPARING);
        assertThat(statusCaptor.getValue().status()).isEqualTo(TicketStatus.READY);
        assertThat(statusCaptor.getValue().orderId()).isEqualTo(ORDER_ID);
    }

    @Test
    @DisplayName("Moving to PREPARING publishes TicketStatusChangedEvent but not TicketReadyEvent")
    void updateStatus_preparingDoesNotPublish() {
        when(ticketRepository.findWithItemsById(TICKET_ID))
                .thenReturn(Optional.of(ticketWithStatus(TicketStatus.RECEIVED)));
        when(ticketRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        service.updateStatus(TICKET_ID, new TicketStatusUpdateRequest(TicketStatus.PREPARING));

        ArgumentCaptor<TicketStatusChangedEvent> statusCaptor = ArgumentCaptor.forClass(TicketStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(statusCaptor.capture());
        assertThat(statusCaptor.getValue().previousStatus()).isEqualTo(TicketStatus.RECEIVED);
        assertThat(statusCaptor.getValue().status()).isEqualTo(TicketStatus.PREPARING);
        verify(eventPublisher, never()).publishEvent(any(TicketReadyEvent.class));
    }

    @Test
    @DisplayName("cancelTicketByOrderId cancels RECEIVED ticket and ignores PREPARING/READY tickets")
    void cancelTicketByOrderId_behavior() {
        KitchenTicket received = ticketWithStatus(TicketStatus.RECEIVED);
        when(ticketRepository.findWithItemsByOrderId(ORDER_ID)).thenReturn(Optional.of(received));

        service.cancelTicketByOrderId(ORDER_ID);

        assertThat(received.getStatus()).isEqualTo(TicketStatus.CANCELLED);
        verify(ticketRepository).saveAndFlush(received);

        reset(ticketRepository);
        KitchenTicket preparing = ticketWithStatus(TicketStatus.PREPARING);
        when(ticketRepository.findWithItemsByOrderId(ORDER_ID)).thenReturn(Optional.of(preparing));

        service.cancelTicketByOrderId(ORDER_ID);

        assertThat(preparing.getStatus()).isEqualTo(TicketStatus.PREPARING);
        verify(ticketRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("updateStatus on a missing ticket throws ResourceNotFoundException")
    void updateStatus_notFound() {
        when(ticketRepository.findWithItemsById(TICKET_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateStatus(TICKET_ID, new TicketStatusUpdateRequest(TicketStatus.PREPARING)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("getTicketByOrderId on a missing order throws ResourceNotFoundException")
    void getByOrder_notFound() {
        when(ticketRepository.findWithItemsByOrderId(ORDER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getTicketByOrderId(ORDER_ID))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Page size is capped at 100 and negative pages become 0")
    void listTickets_pageBounds() {
        Page<KitchenTicket> empty = new PageImpl<>(List.of());
        when(ticketRepository.findAll(any(Pageable.class))).thenReturn(empty);

        service.listTickets(null, -5, 10_000);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(ticketRepository).findAll(captor.capture());
        assertThat(captor.getValue().getPageNumber()).isZero();
        assertThat(captor.getValue().getPageSize()).isEqualTo(KitchenTicketService.MAX_PAGE_SIZE);
    }

    @Test
    @DisplayName("Scheduled tickets are sorted by scheduledTime ascending")
    void listScheduled_sortedByScheduledTime() {
        when(ticketRepository.findByScheduledTimeIsNotNullAndStatus(eq(TicketStatus.RECEIVED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        service.listScheduledTickets(TicketStatus.RECEIVED, 0, 20);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(ticketRepository).findByScheduledTimeIsNotNullAndStatus(eq(TicketStatus.RECEIVED), captor.capture());
        assertThat(captor.getValue().getSort().iterator().next().getProperty()).isEqualTo("scheduledTime");
        assertThat(captor.getValue().getSort().iterator().next().isAscending()).isTrue();
    }
}
