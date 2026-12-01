package com.foodhub.order.repository;

import com.foodhub.order.entity.CustomerOrder;
import com.foodhub.order.enums.FulfillmentType;
import com.foodhub.order.enums.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, UUID> {

    Optional<CustomerOrder> findByOrderNumber(String orderNumber);

    List<CustomerOrder> findByCustomerEmailIgnoreCaseOrderByCreatedAtDesc(String customerEmail);

    List<CustomerOrder> findByOrderStatusOrderByCreatedAtDesc(OrderStatus orderStatus);

    List<CustomerOrder> findByFulfillmentTypeOrderByCreatedAtDesc(FulfillmentType fulfillmentType);

    List<CustomerOrder> findByScheduledOrderTrueOrderByScheduledForAsc();

    @Query("SELECT o FROM CustomerOrder o WHERE " +
           "LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(o.customerName) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(o.customerEmail) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(o.customerPhone) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "ORDER BY o.createdAt DESC")
    List<CustomerOrder> searchOrders(@Param("keyword") String keyword);

    @Query("SELECT o FROM CustomerOrder o WHERE " +
           "(:keyword IS NULL OR " +
           "LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(o.customerName) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(o.customerEmail) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(o.customerPhone) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    Page<CustomerOrder> searchOrdersPaged(@Param("keyword") String keyword, Pageable pageable);
}
