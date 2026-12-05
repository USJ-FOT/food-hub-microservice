package com.foodhub.fulfilment.service.impl;

import com.foodhub.fulfilment.dto.DeliveryStaffRequest;
import com.foodhub.fulfilment.dto.DeliveryStaffResponse;
import com.foodhub.fulfilment.dto.FulfilmentResponse;
import com.foodhub.fulfilment.dto.PagedResponse;
import com.foodhub.fulfilment.entity.DeliveryStaff;
import com.foodhub.fulfilment.exception.DuplicateResourceException;
import com.foodhub.fulfilment.exception.ResourceNotFoundException;
import com.foodhub.fulfilment.mapper.FulfilmentMapper;
import com.foodhub.fulfilment.repository.DeliveryStaffRepository;
import com.foodhub.fulfilment.repository.FulfilmentRepository;
import com.foodhub.fulfilment.service.DeliveryStaffService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class DeliveryStaffServiceImpl implements DeliveryStaffService {

    private static final Logger log = LoggerFactory.getLogger(DeliveryStaffServiceImpl.class);

    private static final Sort STAFF_SORT = Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id"));
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"));

    private final DeliveryStaffRepository staffRepository;
    private final FulfilmentRepository fulfilmentRepository;
    private final FulfilmentMapper mapper;

    public DeliveryStaffServiceImpl(DeliveryStaffRepository staffRepository,
                                    FulfilmentRepository fulfilmentRepository,
                                    FulfilmentMapper mapper) {
        this.staffRepository = staffRepository;
        this.fulfilmentRepository = fulfilmentRepository;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public DeliveryStaffResponse createStaff(DeliveryStaffRequest request) {
        String name = request.getName().trim();
        String phone = request.getPhone().trim();
        if (staffRepository.existsByPhone(phone)) {
            throw duplicatePhone();
        }
        try {
            DeliveryStaff saved = staffRepository.saveAndFlush(new DeliveryStaff(name, phone));
            // Staff id only: names and phone numbers are personal data and stay out of logs
            log.info("Delivery staff {} created", saved.getId());
            return mapper.toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw duplicatePhone();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<DeliveryStaffResponse> listStaff(Boolean available, int page, int size) {
        Pageable pageable = FulfilmentServiceImpl.pageRequest(page, size, STAFF_SORT);
        Page<DeliveryStaff> result = (available == null)
                ? staffRepository.findAll(pageable)
                : staffRepository.findByAvailable(available, pageable);
        return PagedResponse.from(result.map(mapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<FulfilmentResponse> listStaffOrders(UUID staffId, int page, int size) {
        if (!staffRepository.existsById(staffId)) {
            throw new ResourceNotFoundException("Delivery staff not found with ID: " + staffId);
        }
        Pageable pageable = FulfilmentServiceImpl.pageRequest(page, size, NEWEST_FIRST);
        return PagedResponse.from(fulfilmentRepository.findByAssignedStaffId(staffId, pageable).map(mapper::toResponse));
    }

    private DuplicateResourceException duplicatePhone() {
        return new DuplicateResourceException("A delivery staff member with this phone number already exists");
    }
}
