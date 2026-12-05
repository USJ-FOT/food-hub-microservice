package com.foodhub.fulfilment.service.impl;

import com.foodhub.fulfilment.dto.AssignStaffRequest;
import com.foodhub.fulfilment.dto.FulfilmentRequest;
import com.foodhub.fulfilment.dto.FulfilmentResponse;
import com.foodhub.fulfilment.dto.FulfilmentStatusUpdateRequest;
import com.foodhub.fulfilment.dto.PagedResponse;
import com.foodhub.fulfilment.entity.DeliveryStaff;
import com.foodhub.fulfilment.entity.Fulfilment;
import com.foodhub.fulfilment.entity.OrderDeliveryInfo;
import com.foodhub.fulfilment.enums.FulfilmentStatus;
import com.foodhub.fulfilment.enums.FulfilmentType;
import com.foodhub.fulfilment.event.FulfilmentStatusChangedEvent;
import com.foodhub.fulfilment.exception.AssignmentNotAllowedException;
import com.foodhub.fulfilment.exception.DuplicateResourceException;
import com.foodhub.fulfilment.exception.InvalidFulfilmentException;
import com.foodhub.fulfilment.exception.InvalidStatusTransitionException;
import com.foodhub.fulfilment.exception.OrderDetailsUnavailableException;
import com.foodhub.fulfilment.exception.ResourceNotFoundException;
import com.foodhub.fulfilment.mapper.FulfilmentMapper;
import com.foodhub.fulfilment.repository.DeliveryStaffRepository;
import com.foodhub.fulfilment.repository.FulfilmentRepository;
import com.foodhub.fulfilment.repository.OrderDeliveryInfoRepository;
import com.foodhub.fulfilment.service.FulfilmentService;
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

import java.util.Optional;
import java.util.UUID;

@Service
public class FulfilmentServiceImpl implements FulfilmentService {

    private static final Logger log = LoggerFactory.getLogger(FulfilmentServiceImpl.class);

    /** Oldest first, so the longest-waiting order is at the top. Fixed server-side. */
    private static final Sort QUEUE_SORT = Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));

    private final FulfilmentRepository fulfilmentRepository;
    private final DeliveryStaffRepository staffRepository;
    private final OrderDeliveryInfoRepository deliveryInfoRepository;
    private final FulfilmentMapper mapper;
    private final ApplicationEventPublisher eventPublisher;

    public FulfilmentServiceImpl(FulfilmentRepository fulfilmentRepository,
                                 DeliveryStaffRepository staffRepository,
                                 OrderDeliveryInfoRepository deliveryInfoRepository,
                                 FulfilmentMapper mapper,
                                 ApplicationEventPublisher eventPublisher) {
        this.fulfilmentRepository = fulfilmentRepository;
        this.staffRepository = staffRepository;
        this.deliveryInfoRepository = deliveryInfoRepository;
        this.mapper = mapper;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public FulfilmentResponse createFulfilment(FulfilmentRequest request) {
        UUID orderId = request.getOrderId();
        if (fulfilmentRepository.existsByOrderId(orderId)) {
            throw duplicate(orderId);
        }

        // Explicit values in the request win; otherwise use the order.created details.
        Optional<OrderDeliveryInfo> known = deliveryInfoRepository.findById(orderId);
        FulfilmentType type = request.getType() != null
                ? request.getType()
                : known.map(OrderDeliveryInfo::getFulfilmentType)
                .orElseThrow(() -> new OrderDetailsUnavailableException(
                        "Fulfilment type is not known for order " + orderId
                                + ". Provide 'type' (and 'deliveryAddress' for DELIVERY)."));

        String address = trimToNull(request.getDeliveryAddress());
        if (address == null && type == FulfilmentType.DELIVERY) {
            address = known.map(OrderDeliveryInfo::getDeliveryAddress).map(this::trimToNull).orElse(null);
        }
        if (type == FulfilmentType.DELIVERY && address == null) {
            throw new InvalidFulfilmentException("A delivery address is required for DELIVERY orders");
        }

        Fulfilment fulfilment = new Fulfilment();
        fulfilment.setOrderId(orderId);
        fulfilment.setType(type);
        fulfilment.setStatus(FulfilmentStatus.initialFor(type));
        // A collection order never needs an address, so none is kept (data minimisation)
        fulfilment.setDeliveryAddress(type == FulfilmentType.DELIVERY ? address : null);

        try {
            // Flush now so a concurrent create for the same order is reported as 409, not 500
            Fulfilment saved = fulfilmentRepository.saveAndFlush(fulfilment);
            log.info("Fulfilment {} created for order {} as {} ({})",
                    saved.getId(), orderId, type, saved.getStatus());
            return mapper.toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw duplicate(orderId);
        }
    }

    @Override
    @Transactional
    public void recordOrderDetails(UUID orderId, FulfilmentType type, String deliveryAddress) {
        OrderDeliveryInfo info = deliveryInfoRepository.findById(orderId)
                .orElseGet(() -> new OrderDeliveryInfo(orderId, type, null));
        info.setFulfilmentType(type);
        info.setDeliveryAddress(type == FulfilmentType.DELIVERY ? trimToNull(deliveryAddress) : null);
        deliveryInfoRepository.save(info);
        log.info("Recorded fulfilment details for order {} ({})", orderId, type);
    }

    @Override
    @Transactional(readOnly = true)
    public FulfilmentResponse getByOrderId(UUID orderId) {
        return fulfilmentRepository.findByOrderId(orderId)
                .map(mapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Fulfilment not found for order ID: " + orderId));
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<FulfilmentResponse> listFulfilments(FulfilmentStatus status, FulfilmentType type,
                                                             int page, int size) {
        Pageable pageable = pageRequest(page, size, QUEUE_SORT);
        Page<Fulfilment> result;
        if (status != null && type != null) {
            result = fulfilmentRepository.findByStatusAndType(status, type, pageable);
        } else if (status != null) {
            result = fulfilmentRepository.findByStatus(status, pageable);
        } else if (type != null) {
            result = fulfilmentRepository.findByType(type, pageable);
        } else {
            result = fulfilmentRepository.findAllBy(pageable);
        }
        return PagedResponse.from(result.map(mapper::toResponse));
    }

    @Override
    @Transactional
    public FulfilmentResponse assignStaff(UUID fulfilmentId, AssignStaffRequest request) {
        Fulfilment fulfilment = findFulfilment(fulfilmentId);

        if (fulfilment.getType() == FulfilmentType.COLLECTION) {
            throw new AssignmentNotAllowedException("COLLECTION orders are collected by the customer and cannot be assigned");
        }
        if (fulfilment.getStatus() != FulfilmentStatus.UNASSIGNED) {
            throw new InvalidStatusTransitionException(fulfilment.getStatus(), FulfilmentStatus.ASSIGNED,
                    "Only UNASSIGNED deliveries can be assigned; current status is " + fulfilment.getStatus());
        }

        DeliveryStaff staff = staffRepository.findById(request.getStaffId())
                .orElseThrow(() -> new ResourceNotFoundException("Delivery staff not found with ID: " + request.getStaffId()));
        if (!staff.isAvailable()) {
            throw new AssignmentNotAllowedException("Delivery staff member " + staff.getId() + " is not available");
        }

        staff.setAvailable(false);
        fulfilment.setAssignedStaff(staff);
        fulfilment.setStatus(FulfilmentStatus.ASSIGNED);

        // Flush both inside the transaction so a concurrent assignment of the same
        // courier or order fails here (optimistic lock) instead of double-booking.
        staffRepository.saveAndFlush(staff);
        Fulfilment saved = fulfilmentRepository.saveAndFlush(fulfilment);
        log.info("Fulfilment {} (order {}) assigned to staff {}", saved.getId(), saved.getOrderId(), staff.getId());
        return mapper.toResponse(saved);
    }

    @Override
    @Transactional
    public FulfilmentResponse updateStatus(UUID fulfilmentId, FulfilmentStatusUpdateRequest request) {
        Fulfilment fulfilment = findFulfilment(fulfilmentId);
        FulfilmentStatus current = fulfilment.getStatus();
        FulfilmentStatus requested = request.getStatus();

        if (requested == FulfilmentStatus.ASSIGNED) {
            throw new InvalidStatusTransitionException(current, requested,
                    "Use the assign endpoint to assign a delivery to a staff member");
        }
        if (!current.canTransitionTo(requested)) {
            throw new InvalidStatusTransitionException(current, requested);
        }

        fulfilment.setStatus(requested);
        if (requested == FulfilmentStatus.DELIVERED && fulfilment.getAssignedStaff() != null) {
            // The courier is free for the next delivery; the assignment stays recorded on the order
            DeliveryStaff staff = fulfilment.getAssignedStaff();
            staff.setAvailable(true);
            staffRepository.saveAndFlush(staff);
        }

        Fulfilment saved = fulfilmentRepository.saveAndFlush(fulfilment);
        log.info("Fulfilment {} (order {}) status changed {} -> {}",
                saved.getId(), saved.getOrderId(), current, requested);
        eventPublisher.publishEvent(new FulfilmentStatusChangedEvent(
                saved.getId(),
                saved.getOrderId(),
                saved.getType(),
                current,
                requested,
                saved.getUpdatedAt()
        ));
        return mapper.toResponse(saved);
    }

    private Fulfilment findFulfilment(UUID fulfilmentId) {
        return fulfilmentRepository.findWithStaffById(fulfilmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Fulfilment not found with ID: " + fulfilmentId));
    }

    private DuplicateResourceException duplicate(UUID orderId) {
        return new DuplicateResourceException("A fulfilment record already exists for order ID: " + orderId);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** Defensive bounds even though the controller validates too. */
    static Pageable pageRequest(int page, int size, Sort sort) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        return PageRequest.of(safePage, safeSize, sort);
    }
}
