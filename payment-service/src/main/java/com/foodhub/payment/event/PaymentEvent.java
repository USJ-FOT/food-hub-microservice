package com.foodhub.payment.event;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.foodhub.payment.enums.PaymentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PaymentEvent {

    private UUID eventId;
    private String eventType;
    private UUID paymentId;
    private UUID orderId;
    private UUID customerId;
    private BigDecimal amount;
    private BigDecimal refundedAmount;
    private String currency;
    private PaymentStatus paymentStatus;
    private String failureReason;
    private LocalDateTime occurredAt;
}
