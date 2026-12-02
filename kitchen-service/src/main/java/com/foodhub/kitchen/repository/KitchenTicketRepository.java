package com.foodhub.kitchen.repository;

import com.foodhub.kitchen.entity.KitchenTicket;
import com.foodhub.kitchen.enums.TicketStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface KitchenTicketRepository extends JpaRepository<KitchenTicket, UUID> {

    /** Single-ticket reads load the items in the same query. */
    @EntityGraph(attributePaths = "items")
    Optional<KitchenTicket> findWithItemsById(UUID id);

    @EntityGraph(attributePaths = "items")
    Optional<KitchenTicket> findWithItemsByOrderId(UUID orderId);

    boolean existsByOrderId(UUID orderId);

    /*
     * Paged list queries deliberately do not fetch-join the items collection
     * (that would force Hibernate to paginate in memory). Items are loaded in
     * batches instead via hibernate.default_batch_fetch_size, avoiding N+1.
     */
    Page<KitchenTicket> findByStatus(TicketStatus status, Pageable pageable);

    Page<KitchenTicket> findByScheduledTimeIsNotNull(Pageable pageable);

    Page<KitchenTicket> findByScheduledTimeIsNotNullAndStatus(TicketStatus status, Pageable pageable);
}
