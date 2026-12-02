package com.foodhub.payment.service;

import com.foodhub.payment.client.OrderServiceClient;
import com.foodhub.payment.config.KafkaConfig;
import com.foodhub.payment.dto.request.CreatePaymentRequest;
import com.foodhub.payment.dto.request.RefundRequest;
import com.foodhub.payment.dto.response.OrderSummaryDto;
import com.foodhub.payment.dto.response.PaymentResponse;
import com.foodhub.payment.dto.response.RefundResponse;
import com.foodhub.payment.entity.Payment;
import com.foodhub.payment.entity.Refund;
import com.foodhub.payment.enums.PaymentStatus;
import com.foodhub.payment.enums.RefundStatus;
import com.foodhub.payment.exception.PaymentNotFoundException;
import com.foodhub.payment.exception.PaymentProcessingException;
import com.foodhub.payment.repository.PaymentRepository;
import com.foodhub.payment.repository.RefundRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private RefundRepository refundRepository;
    @Mock
    private OrderServiceClient orderServiceClient;
    @Mock
    private StripePaymentService stripePaymentService;
    @Mock
    private PaymentEventService paymentEventService;

    @InjectMocks
    private PaymentService paymentService;

    private UUID orderId;
    private UUID customerId;
    private UUID paymentId;

    @BeforeEach
    void setUp() {
        orderId = UUID.randomUUID();
        customerId = UUID.randomUUID();
        paymentId = UUID.randomUUID();
    }

    @Test
    void createPayment_succeedsWhenOrderValidAndStripeSucceeds() {
        CreatePaymentRequest request = CreatePaymentRequest.builder()
                .orderId(orderId)
                .customerId(customerId)
                .amount(new BigDecimal("2500.00"))
                .currency("LKR")
                .paymentMethod("CARD")
                .build();

        OrderSummaryDto order = OrderSummaryDto.builder()
                .id(orderId)
                .totalAmount(new BigDecimal("2500.00"))
                .orderStatus("PENDING")
                .paymentStatus("PENDING")
                .build();

        when(paymentRepository.existsByOrderIdAndPaymentStatusIn(eq(orderId), anyList())).thenReturn(false);
        when(orderServiceClient.getOrderById(orderId)).thenReturn(order);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            if (p.getId() == null) {
                p.setId(paymentId);
            }
            return p;
        });
        when(stripePaymentService.createPaymentIntent(
                eq(paymentId), eq(orderId), eq(customerId),
                eq(new BigDecimal("2500.00")), eq("LKR"), anyString()))
                .thenReturn(new StripePaymentService.StripePaymentIntentResult(
                        "pi_123", "pi_123_secret_abc", "requires_payment_method", null));

        PaymentResponse response = paymentService.createPayment(request, "idem-key-1");

        assertNotNull(response);
        assertEquals(paymentId, response.getPaymentId());
        assertEquals(PaymentStatus.PENDING, response.getPaymentStatus());
        assertEquals("pi_123", response.getStripePaymentIntentId());
        assertEquals("pi_123_secret_abc", response.getClientSecret());
        verify(paymentEventService).recordPaymentEvent(
                eq(KafkaConfig.TOPIC_PAYMENT_INITIATED), eq("PaymentInitiatedEvent"), any(Payment.class));
    }

    @Test
    void createPayment_rejectsWhenAmountDoesNotMatchOrderTotal() {
        CreatePaymentRequest request = CreatePaymentRequest.builder()
                .orderId(orderId)
                .customerId(customerId)
                .amount(new BigDecimal("100.00"))
                .currency("LKR")
                .paymentMethod("CARD")
                .build();

        OrderSummaryDto order = OrderSummaryDto.builder()
                .id(orderId)
                .totalAmount(new BigDecimal("2500.00"))
                .orderStatus("PENDING")
                .paymentStatus("PENDING")
                .build();

        when(paymentRepository.existsByOrderIdAndPaymentStatusIn(eq(orderId), anyList())).thenReturn(false);
        when(orderServiceClient.getOrderById(orderId)).thenReturn(order);

        PaymentProcessingException ex = assertThrows(PaymentProcessingException.class,
                () -> paymentService.createPayment(request, null));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        verifyNoInteractions(stripePaymentService);
    }

    @Test
    void createPayment_preventsDuplicatePaymentByOrder() {
        CreatePaymentRequest request = CreatePaymentRequest.builder()
                .orderId(orderId)
                .customerId(customerId)
                .amount(new BigDecimal("2500.00"))
                .currency("LKR")
                .paymentMethod("CARD")
                .build();

        when(paymentRepository.existsByOrderIdAndPaymentStatusIn(eq(orderId), anyList())).thenReturn(true);

        PaymentProcessingException ex = assertThrows(PaymentProcessingException.class,
                () -> paymentService.createPayment(request, null));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        verifyNoInteractions(orderServiceClient, stripePaymentService);
    }

    @Test
    void createPayment_returnsExistingPaymentForDuplicateIdempotencyKey() {
        Payment existing = Payment.builder()
                .id(paymentId)
                .orderId(orderId)
                .customerId(customerId)
                .amount(new BigDecimal("2500.00"))
                .refundedAmount(BigDecimal.ZERO)
                .currency("LKR")
                .paymentMethod("CARD")
                .paymentStatus(PaymentStatus.PENDING)
                .stripePaymentIntentId("pi_existing")
                .idempotencyKey("idem-dup")
                .build();

        CreatePaymentRequest request = CreatePaymentRequest.builder()
                .orderId(orderId)
                .customerId(customerId)
                .amount(new BigDecimal("2500.00"))
                .currency("LKR")
                .paymentMethod("CARD")
                .build();

        when(paymentRepository.findByIdempotencyKey("idem-dup")).thenReturn(Optional.of(existing));

        PaymentResponse response = paymentService.createPayment(request, "idem-dup");

        assertEquals(paymentId, response.getPaymentId());
        assertEquals("pi_existing", response.getStripePaymentIntentId());
        verifyNoInteractions(orderServiceClient, stripePaymentService);
    }

    @Test
    void createPayment_marksFailedWhenStripeThrowsError() {
        CreatePaymentRequest request = CreatePaymentRequest.builder()
                .orderId(orderId)
                .customerId(customerId)
                .amount(new BigDecimal("2500.00"))
                .currency("LKR")
                .paymentMethod("CARD")
                .build();

        OrderSummaryDto order = OrderSummaryDto.builder()
                .id(orderId)
                .totalAmount(new BigDecimal("2500.00"))
                .orderStatus("PENDING")
                .paymentStatus("PENDING")
                .build();

        when(paymentRepository.existsByOrderIdAndPaymentStatusIn(eq(orderId), anyList())).thenReturn(false);
        when(orderServiceClient.getOrderById(orderId)).thenReturn(order);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            if (p.getId() == null) {
                p.setId(paymentId);
            }
            return p;
        });
        when(stripePaymentService.createPaymentIntent(any(), any(), any(), any(), any(), any()))
                .thenThrow(new PaymentProcessingException("Stripe timeout", HttpStatus.BAD_GATEWAY));

        assertThrows(PaymentProcessingException.class, () -> paymentService.createPayment(request, null));
        verify(paymentEventService).recordPaymentEvent(
                eq(KafkaConfig.TOPIC_PAYMENT_FAILED), eq("PaymentFailedEvent"), argThat(p ->
                        p.getPaymentStatus() == PaymentStatus.FAILED && "Stripe timeout".equals(p.getFailureReason())));
    }

    @Test
    void refundPayment_supportsPartialAndFullRefundsWithoutMutatingOriginalAmount() {
        Payment payment = Payment.builder()
                .id(paymentId)
                .orderId(orderId)
                .customerId(customerId)
                .amount(new BigDecimal("1000.00"))
                .refundedAmount(BigDecimal.ZERO)
                .currency("LKR")
                .paymentMethod("CARD")
                .paymentStatus(PaymentStatus.SUCCEEDED)
                .stripePaymentIntentId("pi_succeeded")
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(refundRepository.save(any(Refund.class))).thenAnswer(inv -> {
            Refund r = inv.getArgument(0);
            if (r.getId() == null) {
                r.setId(UUID.randomUUID());
            }
            return r;
        });
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(stripePaymentService.createRefund(eq("pi_succeeded"), eq(new BigDecimal("400.00")),
                eq("LKR"), eq("Partial item out of stock"), anyString()))
                .thenReturn(new StripePaymentService.StripeRefundResult("re_1", "succeeded", 40000L));

        RefundRequest partialRequest = RefundRequest.builder()
                .amount(new BigDecimal("400.00"))
                .reason("Partial item out of stock")
                .build();

        RefundResponse partialResponse = paymentService.refundPayment(paymentId, partialRequest, "ref-1");

        assertEquals(RefundStatus.SUCCEEDED, partialResponse.getStatus());
        assertEquals(PaymentStatus.PARTIALLY_REFUNDED, partialResponse.getPaymentStatus());
        assertEquals(new BigDecimal("600.00"), partialResponse.getRemainingRefundableAmount());
        assertEquals(new BigDecimal("1000.00"), payment.getAmount());
        assertEquals(new BigDecimal("400.00"), payment.getRefundedAmount());
        verify(paymentEventService).recordPaymentEvent(
                eq(KafkaConfig.TOPIC_PAYMENT_REFUNDED), eq("PaymentRefundedEvent"), any(Payment.class));
    }

    @Test
    void refundPayment_rejectsAmountExceedingRemainingRefundable() {
        Payment payment = Payment.builder()
                .id(paymentId)
                .orderId(orderId)
                .customerId(customerId)
                .amount(new BigDecimal("1000.00"))
                .refundedAmount(new BigDecimal("700.00"))
                .currency("LKR")
                .paymentMethod("CARD")
                .paymentStatus(PaymentStatus.PARTIALLY_REFUNDED)
                .stripePaymentIntentId("pi_partial")
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));

        RefundRequest request = RefundRequest.builder().amount(new BigDecimal("400.00")).build();
        PaymentProcessingException ex = assertThrows(PaymentProcessingException.class,
                () -> paymentService.refundPayment(paymentId, request, null));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        verifyNoInteractions(stripePaymentService);
    }

    @Test
    void cancelPayment_cancelsPendingPaymentAndPublishesEvent() {
        Payment payment = Payment.builder()
                .id(paymentId)
                .orderId(orderId)
                .customerId(customerId)
                .amount(new BigDecimal("500.00"))
                .refundedAmount(BigDecimal.ZERO)
                .currency("LKR")
                .paymentMethod("CARD")
                .paymentStatus(PaymentStatus.PENDING)
                .stripePaymentIntentId("pi_pending")
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse response = paymentService.cancelPayment(paymentId);

        assertEquals(PaymentStatus.CANCELLED, response.getPaymentStatus());
        verify(stripePaymentService).cancelPaymentIntent("pi_pending");
        verify(paymentEventService).recordPaymentEvent(
                eq(KafkaConfig.TOPIC_PAYMENT_CANCELLED), eq("PaymentCancelledEvent"), any(Payment.class));
    }

    @Test
    void getPaymentById_throwsNotFoundWhenMissing() {
        when(paymentRepository.findById(paymentId)).thenReturn(Optional.empty());
        assertThrows(PaymentNotFoundException.class, () -> paymentService.getPaymentById(paymentId));
    }

    @Test
    void createPayment_rejectsWhenOrderIsRejected() {
        CreatePaymentRequest request = CreatePaymentRequest.builder()
                .orderId(orderId)
                .customerId(customerId)
                .amount(new BigDecimal("2500.00"))
                .currency("LKR")
                .paymentMethod("CARD")
                .build();

        OrderSummaryDto order = OrderSummaryDto.builder()
                .id(orderId)
                .totalAmount(new BigDecimal("2500.00"))
                .orderStatus("REJECTED")
                .paymentStatus("PENDING")
                .build();

        when(paymentRepository.existsByOrderIdAndPaymentStatusIn(eq(orderId), anyList())).thenReturn(false);
        when(orderServiceClient.getOrderById(orderId)).thenReturn(order);

        PaymentProcessingException ex = assertThrows(PaymentProcessingException.class,
                () -> paymentService.createPayment(request, null));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        verifyNoInteractions(stripePaymentService);
    }
}
