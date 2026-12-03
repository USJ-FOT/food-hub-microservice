package com.foodhub.fulfilment.repository;

import com.foodhub.fulfilment.entity.OrderDeliveryInfo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrderDeliveryInfoRepository extends JpaRepository<OrderDeliveryInfo, UUID> {
}
