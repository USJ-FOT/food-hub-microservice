package com.foodhub.kitchen.service.impl;

import com.foodhub.kitchen.dto.KitchenTicketRequest;
import com.foodhub.kitchen.dto.KitchenTicketResponse;
import com.foodhub.kitchen.dto.PagedResponse;
import com.foodhub.kitchen.dto.TicketStatusUpdateRequest;
import com.foodhub.kitchen.entity.KitchenTicket;
import com.foodhub.kitchen.enums.TicketStatus;
import com.foodhub.kitchen.event.TicketReadyEvent;
import com.foodhub.kitchen.event.TicketStatusChangedEvent;
import com.foodhub.kitchen.exception.DuplicateResourceException;
import com.foodhub.kitchen.exception.InvalidStatusTransitionException;
import com.foodhub.kitchen.exception.ResourceNotFoundException;
import com.foodhub.kitchen.mapper.KitchenTicketMapper;
import com.foodhub.kitchen.repository.KitchenTicketRepository;
import com.foodhub.kitchen.service.KitchenTicketService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class KitchenTicketServiceImpl implements KitchenTicketService {

    private static final Logger log = LoggerFactory.getLogger(KitchenTicketServiceImpl.class);

    /** Kitchen queue: oldest tickets first. Sorting is fixed server-side, never taken from the client. */
    private static final Sort QUEUE_SORT = Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));
    private static final Sort SCHEDULE_SORT = Sort.by(
            Sort.Order.asc("scheduledTime"), Sort.Order.asc("createdAt"), Sort.Order.asc("id"));

    private final KitchenTicketRepository ticketRepository;
    private final KitchenTicketMapper ticketMapper;
    private final ApplicationEventPublisher eventPublisher;

    public KitchenTicketServiceImpl(KitchenTicketRepository ticketRepository,
                                    KitchenTicketMapper ticketMapper,
                                    ApplicationEventPublisher eventPublisher) {
        this.ticketRepository = ticketRepository;
        this.ticketMapper = ticketMapper;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public KitchenTicketResponse createTicket(KitchenTicketRequest request) {
        UUID orderId = request.getOrderId();
        if (ticketRepository.existsByOrderId(orderId)) {
            throw duplicateTicket(orderId);
        }

        KitchenTicket ticket = ticketMapper.toEntity(request);
        try {
            // Flush now so a concurrent insert for the same order hits the unique
            // constraint here and is reported as a 409, not a generic 500.
            KitchenTicket saved = ticketRepository.saveAndFlush(ticket);
            log.info("Kitchen ticket {} created for order {}", saved.getId(), orderId);
            return ticketMapper.toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw duplicateTicket(orderId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public KitchenTicketResponse getTicket(UUID ticketId) {
        return ticketMapper.toResponse(findTicket(ticketId));
    }

    @Override
    @Transactional(readOnly = true)
    public KitchenTicketResponse getTicketByOrderId(UUID orderId) {
        KitchenTicket ticket = ticketRepository.findWithItemsByOrderId(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Kitchen ticket not found for order ID: " + orderId));
        return ticketMapper.toResponse(ticket);
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<KitchenTicketResponse> listTickets(TicketStatus status, int page, int size) {
        Pageable pageable = pageRequest(page, size, QUEUE_SORT);
        Page<KitchenTicket> tickets = (status == null)
                ? ticketRepository.findAll(pageable)
                : ticketRepository.findByStatus(status, pageable);
        return PagedResponse.from(tickets.map(ticketMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<KitchenTicketResponse> listScheduledTickets(TicketStatus status, int page, int size) {
        Pageable pageable = pageRequest(page, size, SCHEDULE_SORT);
        Page<KitchenTicket> tickets = (status == null)
                ? ticketRepository.findByScheduledTimeIsNotNull(pageable)
                : ticketRepository.findByScheduledTimeIsNotNullAndStatus(status, pageable);
        return PagedResponse.from(tickets.map(ticketMapper::toResponse));
    }

    @Override
    @Transactional
    public KitchenTicketResponse updateStatus(UUID ticketId, TicketStatusUpdateRequest request) {
        KitchenTicket ticket = findTicket(ticketId);
        TicketStatus current = ticket.getStatus();
        TicketStatus requested = request.getStatus();

        if (!current.canTransitionTo(requested)) {
            throw new InvalidStatusTransitionException(current, requested);
        }

        ticket.setStatus(requested);
        // Flush inside the transaction so an optimistic-lock conflict (@Version)
        // surfaces here rather than at commit time.
        KitchenTicket saved = ticketRepository.saveAndFlush(ticket);
        log.info("Kitchen ticket {} status changed {} -> {}", saved.getId(), current, requested);

        // Propagate every kitchen status transition (PREPARING, READY) to Order Service after commit.
        eventPublisher.publishEvent(new TicketStatusChangedEvent(
                saved.getId(), saved.getOrderId(), current, requested, saved.getUpdatedAt()));

        if (requested == TicketStatus.READY) {
            // Handled after commit by TicketReadyListener (notifies Fulfilment).
            eventPublisher.publishEvent(new TicketReadyEvent(saved.getId(), saved.getOrderId(), saved.getUpdatedAt()));
        }
        return ticketMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public void cancelTicketByOrderId(UUID orderId) {
        if (orderId == null) {
            return;
        }
        ticketRepository.findWithItemsByOrderId(orderId).ifPresentOrElse(ticket -> {
            if (ticket.getStatus() == TicketStatus.CANCELLED) {
                log.debug("Kitchen ticket {} for order {} is already CANCELLED", ticket.getId(), orderId);
                return;
            }
            if (ticket.getStatus() != TicketStatus.RECEIVED) {
                log.warn("Ignoring order.cancelled for order {} because kitchen ticket {} is already {}",
                        orderId, ticket.getId(), ticket.getStatus());
                return;
            }
            ticket.setStatus(TicketStatus.CANCELLED);
            ticketRepository.saveAndFlush(ticket);
            log.info("Kitchen ticket {} cancelled due to order {} cancellation", ticket.getId(), orderId);
        }, () -> log.debug("No kitchen ticket found for cancelled order {}", orderId));
    }

    private KitchenTicket findTicket(UUID ticketId) {
        return ticketRepository.findWithItemsById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Kitchen ticket not found with ID: " + ticketId));
    }

    private DuplicateResourceException duplicateTicket(UUID orderId) {
        return new DuplicateResourceException("A kitchen ticket already exists for order ID: " + orderId);
    }

    /** Defensive bounds even though the controller validates too: page >= 0, 1 <= size <= MAX_PAGE_SIZE. */
    private Pageable pageRequest(int page, int size, Sort sort) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        return PageRequest.of(safePage, safeSize, sort);
    }
}
