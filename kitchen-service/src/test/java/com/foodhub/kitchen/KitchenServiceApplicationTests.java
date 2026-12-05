package com.foodhub.kitchen;

import com.foodhub.kitchen.client.FulfilmentClient;
import com.foodhub.kitchen.client.FulfilmentOrderRequest;
import com.foodhub.kitchen.dto.KitchenTicketItemRequest;
import com.foodhub.kitchen.dto.KitchenTicketRequest;
import com.foodhub.kitchen.dto.KitchenTicketResponse;
import com.foodhub.kitchen.dto.TicketStatusUpdateRequest;
import com.foodhub.kitchen.enums.TicketStatus;
import com.foodhub.kitchen.event.KitchenTicketStatusEvent;
import com.foodhub.kitchen.exception.DuplicateResourceException;
import com.foodhub.kitchen.exception.InvalidStatusTransitionException;
import com.foodhub.kitchen.producer.KitchenEventProducer;
import com.foodhub.kitchen.repository.KitchenTicketRepository;
import com.foodhub.kitchen.service.KitchenTicketService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Full-context tests against in-memory H2: JPA mappings, constraints,
 * transactions and the after-commit Fulfilment and Kafka notifications.
 */
@SpringBootTest
@ActiveProfiles("test")
class KitchenServiceApplicationTests {

    @Autowired
    private KitchenTicketService ticketService;

    @Autowired
    private KitchenTicketRepository ticketRepository;

    @MockitoBean
    private FulfilmentClient fulfilmentClient;

    @MockitoBean
    private KitchenEventProducer kitchenEventProducer;

    @AfterEach
    void cleanUp() {
        ticketRepository.deleteAll();
    }

    private KitchenTicketRequest request(UUID orderId, LocalDateTime scheduledTime) {
        KitchenTicketRequest request = new KitchenTicketRequest();
        request.setOrderId(orderId);
        request.setScheduledTime(scheduledTime);
        request.setItems(List.of(
                new KitchenTicketItemRequest("Chicken Kottu", 2, "Extra spicy"),
                new KitchenTicketItemRequest("Lime Juice", 1, null)));
        return request;
    }

    @Test
    void contextLoads() {
    }

    @Test
    @DisplayName("Full lifecycle RECEIVED -> PREPARING -> READY notifies Fulfilment and Order Service after commit")
    void fullLifecycle() {
        UUID orderId = UUID.randomUUID();
        KitchenTicketResponse created = ticketService.createTicket(request(orderId, null));
        assertThat(created.getStatus()).isEqualTo(TicketStatus.RECEIVED);
        assertThat(created.getItems()).hasSize(2);

        ticketService.updateStatus(created.getId(), new TicketStatusUpdateRequest(TicketStatus.PREPARING));
        verify(fulfilmentClient, never()).notifyOrderReady(any());
        verify(kitchenEventProducer, times(1)).publishTicketStatusChanged(
                argThat((KitchenTicketStatusEvent e) -> e.getOrderId().equals(orderId)
                        && "PREPARING".equals(e.getStatus())));

        KitchenTicketResponse ready =
                ticketService.updateStatus(created.getId(), new TicketStatusUpdateRequest(TicketStatus.READY));
        assertThat(ready.getStatus()).isEqualTo(TicketStatus.READY);
        verify(fulfilmentClient, times(1)).notifyOrderReady(
                argThat((FulfilmentOrderRequest r) -> r.getOrderId().equals(orderId)
                        && r.getKitchenTicketId().equals(created.getId())));
        verify(kitchenEventProducer, times(1)).publishTicketStatusChanged(
                argThat((KitchenTicketStatusEvent e) -> e.getOrderId().equals(orderId)
                        && "READY".equals(e.getStatus())));

        assertThat(ticketService.getTicketByOrderId(orderId).getStatus()).isEqualTo(TicketStatus.READY);
    }

    @Test
    @DisplayName("Skipping PREPARING is rejected and the status is unchanged")
    void skipTransitionRejected() {
        KitchenTicketResponse created = ticketService.createTicket(request(UUID.randomUUID(), null));

        assertThatThrownBy(() ->
                ticketService.updateStatus(created.getId(), new TicketStatusUpdateRequest(TicketStatus.READY)))
                .isInstanceOf(InvalidStatusTransitionException.class);

        assertThat(ticketService.getTicket(created.getId()).getStatus()).isEqualTo(TicketStatus.RECEIVED);
        verify(fulfilmentClient, never()).notifyOrderReady(any());
    }

    @Test
    @DisplayName("A second ticket for the same order is rejected")
    void duplicateOrderRejected() {
        UUID orderId = UUID.randomUUID();
        ticketService.createTicket(request(orderId, null));

        assertThatThrownBy(() -> ticketService.createTicket(request(orderId, null)))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    @DisplayName("Scheduled tickets come back earliest first; ASAP tickets are excluded")
    void scheduledSorted() {
        LocalDateTime base = LocalDateTime.of(2026, 12, 24, 12, 0);
        ticketService.createTicket(request(UUID.randomUUID(), base.plusHours(3)));
        ticketService.createTicket(request(UUID.randomUUID(), null));
        ticketService.createTicket(request(UUID.randomUUID(), base.plusHours(1)));

        List<KitchenTicketResponse> scheduled = ticketService.listScheduledTickets(null, 0, 20).getContent();

        assertThat(scheduled).extracting(KitchenTicketResponse::getScheduledTime)
                .containsExactly(base.plusHours(1), base.plusHours(3));
        assertThat(scheduled).allSatisfy(t -> assertThat(t.getItems()).hasSize(2));
    }
}
