package com.foodhub.payment.repository;

import com.foodhub.payment.entity.Refund;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RefundRepository extends JpaRepository<Refund, UUID> {

    List<Refund> findByPaymentIdOrderByCreatedAtDesc(UUID paymentId);

    Optional<Refund> findByStripeRefundId(String stripeRefundId);

    Optional<Refund> findByIdempotencyKey(String idempotencyKey);
}
