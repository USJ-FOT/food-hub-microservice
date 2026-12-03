package com.foodhub.fulfilment.repository;

import com.foodhub.fulfilment.entity.Fulfilment;
import com.foodhub.fulfilment.enums.FulfilmentStatus;
import com.foodhub.fulfilment.enums.FulfilmentType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Read queries fetch the assigned staff member in the same query
 * (@EntityGraph on a to-one relation is safe with pagination), avoiding N+1.
 */
public interface FulfilmentRepository extends JpaRepository<Fulfilment, UUID> {

    @EntityGraph(attributePaths = "assignedStaff")
    Optional<Fulfilment> findWithStaffById(UUID id);

    @EntityGraph(attributePaths = "assignedStaff")
    Optional<Fulfilment> findByOrderId(UUID orderId);

    boolean existsByOrderId(UUID orderId);

    @EntityGraph(attributePaths = "assignedStaff")
    Page<Fulfilment> findAllBy(Pageable pageable);

    @EntityGraph(attributePaths = "assignedStaff")
    Page<Fulfilment> findByStatus(FulfilmentStatus status, Pageable pageable);

    @EntityGraph(attributePaths = "assignedStaff")
    Page<Fulfilment> findByType(FulfilmentType type, Pageable pageable);

    @EntityGraph(attributePaths = "assignedStaff")
    Page<Fulfilment> findByStatusAndType(FulfilmentStatus status, FulfilmentType type, Pageable pageable);

    @EntityGraph(attributePaths = "assignedStaff")
    Page<Fulfilment> findByAssignedStaffId(UUID staffId, Pageable pageable);
}
