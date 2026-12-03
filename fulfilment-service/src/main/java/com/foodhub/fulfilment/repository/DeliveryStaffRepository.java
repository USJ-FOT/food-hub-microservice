package com.foodhub.fulfilment.repository;

import com.foodhub.fulfilment.entity.DeliveryStaff;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DeliveryStaffRepository extends JpaRepository<DeliveryStaff, UUID> {

    Page<DeliveryStaff> findByAvailable(boolean available, Pageable pageable);

    boolean existsByPhone(String phone);
}
