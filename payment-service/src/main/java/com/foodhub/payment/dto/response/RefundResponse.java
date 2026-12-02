package com.foodhub.payment.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.foodhub.payment.entity.Payment;
import com.foodhub.payment.entity.Refund;
import com.foodhub.payment.enums.PaymentStatus;
import com.foodhub.payment.enums.RefundStatus;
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
public class RefundResponse {

    private UUID refundId;
    private UUID paymentId;
    private String stripeRefundId;
    private BigDecimal amount;
    private String currency;
    private String reason;
    private RefundStatus status;
    private PaymentStatus paymentStatus;
    private BigDecimal remainingRefundableAmount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static RefundResponse fromEntity(Refund refund, Payment payment) {
        return RefundResponse.builder()
                .refundId(refund.getId())
                .paymentId(refund.getPaymentId())
                .stripeRefundId(refund.getStripeRefundId())
                .amount(refund.getAmount())
                .currency(refund.getCurrency())
                .reason(refund.getReason())
                .status(refund.getStatus())
                .paymentStatus(payment != null ? payment.getPaymentStatus() : null)
                .remainingRefundableAmount(payment != null ? payment.getRemainingRefundableAmount() : null)
                .createdAt(refund.getCreatedAt())
                .updatedAt(refund.getUpdatedAt())
                .build();
    }
}
