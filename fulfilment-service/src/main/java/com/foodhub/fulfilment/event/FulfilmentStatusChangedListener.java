package com.foodhub.fulfilment.event;

import com.foodhub.fulfilment.producer.FulfilmentEventProducer;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Publishes fulfilment status changes to Kafka only after the DB transaction commits,
 * so rolled-back status transitions never propagate to Order Service.
 */
@Component
public class FulfilmentStatusChangedListener {

    private final FulfilmentEventProducer fulfilmentEventProducer;

    public FulfilmentStatusChangedListener(FulfilmentEventProducer fulfilmentEventProducer) {
        this.fulfilmentEventProducer = fulfilmentEventProducer;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onFulfilmentStatusChanged(FulfilmentStatusChangedEvent event) {
        FulfilmentStatusEvent payload = new FulfilmentStatusEvent(
                UUID.randomUUID(),
                event.fulfilmentId(),
                event.orderId(),
                event.fulfilmentType() != null ? event.fulfilmentType().name() : null,
                event.previousStatus() != null ? event.previousStatus().name() : null,
                event.status() != null ? event.status().name() : null,
                event.occurredAt() != null ? event.occurredAt() : LocalDateTime.now()
        );
        fulfilmentEventProducer.publishFulfilmentStatusChanged(payload);
    }
}
