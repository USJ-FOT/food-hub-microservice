package com.foodhub.kitchen.event;

import com.foodhub.kitchen.client.FulfilmentClient;
import com.foodhub.kitchen.client.FulfilmentOrderRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Calls Fulfilment only after the READY status is committed, so a rolled-back
 * update never notifies, and the HTTP call never holds a DB transaction open.
 */
@Component
public class TicketReadyListener {

    private final FulfilmentClient fulfilmentClient;

    public TicketReadyListener(FulfilmentClient fulfilmentClient) {
        this.fulfilmentClient = fulfilmentClient;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTicketReady(TicketReadyEvent event) {
        fulfilmentClient.notifyOrderReady(
                new FulfilmentOrderRequest(event.orderId(), event.ticketId(), event.readyAt()));
    }
}
