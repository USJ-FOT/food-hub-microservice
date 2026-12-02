package com.foodhub.payment.service;

import com.foodhub.payment.client.OrderServiceClient;
import com.foodhub.payment.dto.request.CreatePaymentRequest;
import com.foodhub.payment.dto.response.OrderSummaryDto;
import com.foodhub.payment.dto.response.PaymentResponse;
import com.foodhub.payment.entity.Payment;
import com.foodhub.payment.enums.PaymentStatus;
import com.foodhub.payment.exception.PaymentNotFoundException;
import com.foodhub.payment.exception.PaymentProcessingException;
import com.foodhub.payment.repository.PaymentRepository;
import com.foodhub.payment.util.CurrencyUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final List<PaymentStatus> ACTIVE_OR_COMPLETED_STATUSES = List.of(
            PaymentStatus.INITIATED,
            PaymentStatus.PENDING,
            PaymentStatus.SUCCEEDED,
            PaymentStatus.PARTIALLY_REFUNDED
    );

    private final PaymentRepository paymentRepository;
    private final OrderServiceClient orderServiceClient;
    private final StripePaymentService stripePaymentService;

    @Transactional
    public PaymentResponse createPayment(CreatePaymentRequest request, String idempotencyKeyHeader) {
        String currency = request.getCurrency().trim().toUpperCase();
        CurrencyUtils.validateAndGetCurrency(currency);

        if (request.getAmount() == null || request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new PaymentProcessingException("Payment amount must be greater than zero");
        }

        String resolvedIdempotencyKey = resolveIdempotencyKey(idempotencyKeyHeader, request.getIdempotencyKey());
        if (StringUtils.hasText(resolvedIdempotencyKey)) {
            Optional<Payment> existingByKey = paymentRepository.findByIdempotencyKey(resolvedIdempotencyKey);
            if (existingByKey.isPresent()) {
                log.info("Returning existing payment {} for idempotency key {}",
                        existingByKey.get().getId(), resolvedIdempotencyKey);
                return PaymentResponse.fromEntity(existingByKey.get());
            }
        }

        if (paymentRepository.existsByOrderIdAndPaymentStatusIn(request.getOrderId(), ACTIVE_OR_COMPLETED_STATUSES)) {
            throw new PaymentProcessingException(
                    "An active or completed payment already exists for order: " + request.getOrderId(),
                    HttpStatus.CONFLICT
            );
        }

        OrderSummaryDto order = orderServiceClient.getOrderById(request.getOrderId());
        validateOrderForPayment(order, request.getAmount());

        String finalIdempotencyKey = StringUtils.hasText(resolvedIdempotencyKey)
                ? resolvedIdempotencyKey
                : "pay_" + request.getOrderId() + "_" + UUID.randomUUID();

        Payment payment = Payment.builder()
                .orderId(request.getOrderId())
                .customerId(request.getCustomerId())
                .amount(request.getAmount())
                .refundedAmount(BigDecimal.ZERO)
                .currency(currency)
                .paymentMethod(request.getPaymentMethod().trim().toUpperCase())
                .paymentStatus(PaymentStatus.INITIATED)
                .idempotencyKey(finalIdempotencyKey)
                .build();

        payment = paymentRepository.save(payment);

        try {
            StripePaymentService.StripePaymentIntentResult intentResult =
                    stripePaymentService.createPaymentIntent(
                            payment.getId(),
                            payment.getOrderId(),
                            payment.getCustomerId(),
                            payment.getAmount(),
                            payment.getCurrency(),
                            finalIdempotencyKey
                    );

            payment.setStripePaymentIntentId(intentResult.paymentIntentId());
            payment.setStripeChargeId(intentResult.latestChargeId());
            payment.setPaymentStatus(PaymentStatus.PENDING);
            payment = paymentRepository.save(payment);

            return PaymentResponse.fromEntity(payment, intentResult.clientSecret());
        } catch (PaymentProcessingException ex) {
            payment.setPaymentStatus(PaymentStatus.FAILED);
            payment.setFailureReason(ex.getMessage());
            paymentRepository.save(payment);
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPaymentById(UUID paymentId) {
        Payment payment = findPaymentOrThrow(paymentId);
        return PaymentResponse.fromEntity(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getPaymentsByOrderId(UUID orderId) {
        return paymentRepository.findByOrderIdOrderByCreatedAtDesc(orderId)
                .stream()
                .map(PaymentResponse::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<PaymentResponse> getPaymentHistoryByCustomerId(UUID customerId, Pageable pageable) {
        return paymentRepository.findByCustomerIdOrderByCreatedAtDesc(customerId, pageable)
                .map(PaymentResponse::fromEntity);
    }

    @Transactional
    public PaymentResponse cancelPayment(UUID paymentId) {
        Payment payment = findPaymentOrThrow(paymentId);

        if (payment.getPaymentStatus() != PaymentStatus.INITIATED
                && payment.getPaymentStatus() != PaymentStatus.PENDING) {
            throw new PaymentProcessingException(
                    "Payment cannot be cancelled in status: " + payment.getPaymentStatus(),
                    HttpStatus.CONFLICT
            );
        }

        if (StringUtils.hasText(payment.getStripePaymentIntentId())) {
            stripePaymentService.cancelPaymentIntent(payment.getStripePaymentIntentId());
        }

        payment.setPaymentStatus(PaymentStatus.CANCELLED);
        payment = paymentRepository.save(payment);
        log.info("Payment {} cancelled successfully", paymentId);
        return PaymentResponse.fromEntity(payment);
    }

    public Payment findPaymentOrThrow(UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found with ID: " + paymentId));
    }

    private void validateOrderForPayment(OrderSummaryDto order, BigDecimal requestedAmount) {
        if ("CANCELLED".equalsIgnoreCase(order.getOrderStatus())) {
            throw new PaymentProcessingException(
                    "Cannot initiate payment for a cancelled order: " + order.getId(),
                    HttpStatus.CONFLICT
            );
        }
        if ("PAID".equalsIgnoreCase(order.getPaymentStatus())
                || "REFUNDED".equalsIgnoreCase(order.getPaymentStatus())) {
            throw new PaymentProcessingException(
                    "Order already has payment status " + order.getPaymentStatus(),
                    HttpStatus.CONFLICT
            );
        }
        if (order.getTotalAmount() == null || order.getTotalAmount().compareTo(requestedAmount) != 0) {
            throw new PaymentProcessingException(
                    "Requested payment amount does not match authoritative order total",
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    private String resolveIdempotencyKey(String headerKey, String bodyKey) {
        if (StringUtils.hasText(headerKey)) {
            return headerKey.trim();
        }
        if (StringUtils.hasText(bodyKey)) {
            return bodyKey.trim();
        }
        return null;
    }
}
