package com.foodhub.kitchen.consumer;

import com.foodhub.kitchen.dto.KitchenTicketRequest;
import com.foodhub.kitchen.event.OrderConfirmedEventPayload;
import com.foodhub.kitchen.exception.DuplicateResourceException;
import com.foodhub.kitchen.service.KitchenTicketService;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class OrderConfirmedConsumerTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    private KitchenTicketService ticketService;
    private OrderConfirmedConsumer consumer;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @BeforeEach
    void setUp() {
        ticketService = mock(KitchenTicketService.class);
        consumer = new OrderConfirmedConsumer(ticketService, validator);
    }

    private OrderConfirmedEventPayload validEvent() {
        OrderConfirmedEventPayload event = new OrderConfirmedEventPayload();
        event.setOrderId(UUID.randomUUID());
        event.setOrderNumber("ORD-1");
        event.setSpecialInstructions("No nuts");
        event.setScheduledOrder(true);
        event.setScheduledFor(LocalDateTime.of(2026, 12, 24, 18, 30));
        event.setItems(List.of(
                new OrderConfirmedEventPayload.Item("Chicken Kottu", 2, "Extra spicy"),
                new OrderConfirmedEventPayload.Item("Lime Juice", 1, null)));
        return event;
    }

    @Test
    void validEventCreatesTicketWithItemsAndSchedule() {
        OrderConfirmedEventPayload event = validEvent();

        consumer.onOrderConfirmed(event);

        ArgumentCaptor<KitchenTicketRequest> captor = ArgumentCaptor.forClass(KitchenTicketRequest.class);
        verify(ticketService).createTicket(captor.capture());
        KitchenTicketRequest request = captor.getValue();
        assertThat(request.getOrderId()).isEqualTo(event.getOrderId());
        assertThat(request.getSpecialInstructions()).isEqualTo("No nuts");
        assertThat(request.getScheduledTime()).isEqualTo(LocalDateTime.of(2026, 12, 24, 18, 30));
        assertThat(request.getItems()).hasSize(2);
        assertThat(request.getItems().get(0).getItemName()).isEqualTo("Chicken Kottu");
        assertThat(request.getItems().get(0).getQuantity()).isEqualTo(2);
        assertThat(request.getItems().get(0).getCustomization()).isEqualTo("Extra spicy");
    }

    @Test
    void asapOrderHasNoScheduledTime() {
        OrderConfirmedEventPayload event = validEvent();
        event.setScheduledOrder(false);

        consumer.onOrderConfirmed(event);

        ArgumentCaptor<KitchenTicketRequest> captor = ArgumentCaptor.forClass(KitchenTicketRequest.class);
        verify(ticketService).createTicket(captor.capture());
        assertThat(captor.getValue().getScheduledTime()).isNull();
    }

    @Test
    void redeliveredEventForExistingTicketIsIgnored() {
        when(ticketService.createTicket(any())).thenThrow(new DuplicateResourceException("exists"));

        assertThatCode(() -> consumer.onOrderConfirmed(validEvent())).doesNotThrowAnyException();
    }

    @Test
    void nullEventOrMissingOrderIdIsSkipped() {
        OrderConfirmedEventPayload noOrderId = validEvent();
        noOrderId.setOrderId(null);

        consumer.onOrderConfirmed(null);
        consumer.onOrderConfirmed(noOrderId);

        verifyNoInteractions(ticketService);
    }

    @Test
    void eventWithoutItemsIsSkipped() {
        OrderConfirmedEventPayload event = validEvent();
        event.setItems(List.of());

        consumer.onOrderConfirmed(event);

        verifyNoInteractions(ticketService);
    }

    @Test
    void eventWithInvalidItemIsSkipped() {
        OrderConfirmedEventPayload event = validEvent();
        event.setItems(List.of(new OrderConfirmedEventPayload.Item(" ", 0, null)));

        consumer.onOrderConfirmed(event);

        verifyNoInteractions(ticketService);
    }

    @Test
    void unexpectedErrorPropagatesSoKafkaCanRetry() {
        when(ticketService.createTicket(any())).thenThrow(new IllegalStateException("database down"));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> consumer.onOrderConfirmed(validEvent()))
                .isInstanceOf(IllegalStateException.class);
    }
}
