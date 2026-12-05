package com.foodhub.kitchen.event;

import com.foodhub.kitchen.producer.KitchenEventProducer;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Publishes kitchen ticket status changes to Kafka only after the DB transaction commits,
 * so rolled-back updates never leak to Order or Fulfilment services.
 */
@Component
public class TicketStatusChangedListener {

    private final KitchenEventProducer kitchenEventProducer;

    public TicketStatusChangedListener(KitchenEventProducer kitchenEventProducer) {
        this.kitchenEventProducer = kitchenEventProducer;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTicketStatusChanged(TicketStatusChangedEvent event) {
        KitchenTicketStatusEvent payload = new KitchenTicketStatusEvent(
                UUID.randomUUID(),
                event.ticketId(),
                event.orderId(),
                event.previousStatus() != null ? event.previousStatus().name() : null,
                event.status() != null ? event.status().name() : null,
                event.occurredAt() != null ? event.occurredAt() : LocalDateTime.now()
        );
        kitchenEventProducer.publishTicketStatusChanged(payload);
    }
}
