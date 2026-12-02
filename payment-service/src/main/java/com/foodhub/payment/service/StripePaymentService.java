package com.foodhub.payment.service;

import com.foodhub.payment.exception.PaymentProcessingException;
import com.foodhub.payment.util.CurrencyUtils;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.stripe.net.RequestOptions;
import com.stripe.param.PaymentIntentCancelParams;
import com.stripe.param.PaymentIntentCreateParams;
import com.stripe.param.RefundCreateParams;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;

@Slf4j
@Service
public class StripePaymentService {

    public record StripePaymentIntentResult(
            String paymentIntentId,
            String clientSecret,
            String status,
            String latestChargeId
    ) {
    }

    public record StripeRefundResult(
            String refundId,
            String status,
            Long amountInSmallestUnit
    ) {
    }

    public StripePaymentIntentResult createPaymentIntent(
            UUID paymentId,
            UUID orderId,
            UUID customerId,
            BigDecimal amount,
            String currency,
            String idempotencyKey
    ) {
        long amountInSmallestUnit = CurrencyUtils.toSmallestUnit(amount, currency);
        String normalizedCurrency = currency.trim().toLowerCase();

        PaymentIntentCreateParams params = PaymentIntentCreateParams.builder()
                .setAmount(amountInSmallestUnit)
                .setCurrency(normalizedCurrency)
                .setAutomaticPaymentMethods(
                        PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                                .setEnabled(true)
                                .build()
                )
                .putMetadata("paymentId", paymentId.toString())
                .putMetadata("orderId", orderId.toString())
                .putMetadata("customerId", customerId.toString())
                .setDescription("FoodHub Order Payment - " + orderId)
                .build();

        RequestOptions requestOptions = RequestOptions.builder()
                .setIdempotencyKey(idempotencyKey)
                .build();

        try {
            PaymentIntent paymentIntent = PaymentIntent.create(params, requestOptions);
            log.info("Created Stripe PaymentIntent {} for payment {} (order {})",
                    paymentIntent.getId(), paymentId, orderId);
            return new StripePaymentIntentResult(
                    paymentIntent.getId(),
                    paymentIntent.getClientSecret(),
                    paymentIntent.getStatus(),
                    paymentIntent.getLatestCharge()
            );
        } catch (StripeException ex) {
            log.error("Stripe PaymentIntent creation failed for payment {}: {}", paymentId, ex.getMessage());
            throw new PaymentProcessingException(
                    "Payment gateway error while creating payment intent",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        }
    }

    public StripePaymentIntentResult cancelPaymentIntent(String paymentIntentId) {
        try {
            PaymentIntent paymentIntent = PaymentIntent.retrieve(paymentIntentId);
            PaymentIntentCancelParams params = PaymentIntentCancelParams.builder()
                    .setCancellationReason(PaymentIntentCancelParams.CancellationReason.REQUESTED_BY_CUSTOMER)
                    .build();
            PaymentIntent cancelled = paymentIntent.cancel(params);
            log.info("Cancelled Stripe PaymentIntent {}", paymentIntentId);
            return new StripePaymentIntentResult(
                    cancelled.getId(),
                    null,
                    cancelled.getStatus(),
                    cancelled.getLatestCharge()
            );
        } catch (StripeException ex) {
            log.error("Stripe PaymentIntent cancellation failed for {}: {}", paymentIntentId, ex.getMessage());
            throw new PaymentProcessingException(
                    "Payment gateway error while cancelling payment",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        }
    }

    public StripeRefundResult createRefund(
            String paymentIntentId,
            BigDecimal amount,
            String currency,
            String reason,
            String idempotencyKey
    ) {
        long amountInSmallestUnit = CurrencyUtils.toSmallestUnit(amount, currency);

        RefundCreateParams.Builder paramsBuilder = RefundCreateParams.builder()
                .setPaymentIntent(paymentIntentId)
                .setAmount(amountInSmallestUnit);

        if (reason != null && !reason.isBlank()) {
            paramsBuilder.putMetadata("reason", reason);
        }

        RequestOptions requestOptions = RequestOptions.builder()
                .setIdempotencyKey(idempotencyKey)
                .build();

        try {
            Refund refund = Refund.create(paramsBuilder.build(), requestOptions);
            log.info("Created Stripe Refund {} for PaymentIntent {}", refund.getId(), paymentIntentId);
            return new StripeRefundResult(
                    refund.getId(),
                    refund.getStatus(),
                    refund.getAmount()
            );
        } catch (StripeException ex) {
            log.error("Stripe Refund creation failed for PaymentIntent {}: {}", paymentIntentId, ex.getMessage());
            throw new PaymentProcessingException(
                    "Payment gateway error while processing refund",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        }
    }
}
