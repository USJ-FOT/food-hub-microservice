package com.foodhub.order.repository;

import com.foodhub.order.entity.OrderMenuItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OrderMenuItemRepository extends JpaRepository<OrderMenuItem, UUID> {

    Optional<OrderMenuItem> findByIdAndAvailableTrue(UUID id);

    List<OrderMenuItem> findByAvailableTrue();

    List<OrderMenuItem> findByCategoryIgnoreCase(String category);
}
