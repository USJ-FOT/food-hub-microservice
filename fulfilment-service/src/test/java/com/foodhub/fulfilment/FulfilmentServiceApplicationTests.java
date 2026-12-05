package com.foodhub.fulfilment;

import com.foodhub.fulfilment.dto.AssignStaffRequest;
import com.foodhub.fulfilment.dto.DeliveryStaffRequest;
import com.foodhub.fulfilment.dto.FulfilmentRequest;
import com.foodhub.fulfilment.dto.FulfilmentResponse;
import com.foodhub.fulfilment.dto.FulfilmentStatusUpdateRequest;
import com.foodhub.fulfilment.entity.DeliveryStaff;
import com.foodhub.fulfilment.entity.Fulfilment;
import com.foodhub.fulfilment.entity.OrderDeliveryInfo;
import com.foodhub.fulfilment.enums.FulfilmentStatus;
import com.foodhub.fulfilment.enums.FulfilmentType;
import com.foodhub.fulfilment.producer.FulfilmentEventProducer;
import com.foodhub.fulfilment.repository.DeliveryStaffRepository;
import com.foodhub.fulfilment.repository.FulfilmentRepository;
import com.foodhub.fulfilment.repository.OrderDeliveryInfoRepository;
import com.foodhub.fulfilment.service.DeliveryStaffService;
import com.foodhub.fulfilment.service.FulfilmentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;

/**
 * Stage 1: the application starts, Hibernate creates the tables, and the
 * entity mappings and database constraints behave as intended (H2).
 */
@SpringBootTest
@ActiveProfiles("test")
class FulfilmentServiceApplicationTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private FulfilmentRepository fulfilmentRepository;

    @Autowired
    private DeliveryStaffRepository staffRepository;

    @Autowired
    private OrderDeliveryInfoRepository deliveryInfoRepository;

    @Autowired
    private FulfilmentService fulfilmentService;

    @Autowired
    private DeliveryStaffService staffService;

    @MockitoBean
    private FulfilmentEventProducer fulfilmentEventProducer;

    @AfterEach
    void cleanUp() {
        fulfilmentRepository.deleteAll();
        staffRepository.deleteAll();
        deliveryInfoRepository.deleteAll();
    }

    private Fulfilment fulfilment(UUID orderId, FulfilmentType type, FulfilmentStatus status, String address) {
        Fulfilment f = new Fulfilment();
        f.setOrderId(orderId);
        f.setType(type);
        f.setStatus(status);
        f.setDeliveryAddress(address);
        return f;
    }

    @Test
    void contextLoadsAndCreatesTables() {
        for (String table : new String[]{"FULFILMENTS", "DELIVERY_STAFF", "ORDER_DELIVERY_INFO"}) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = ?", Integer.class, table);
            assertThat(count).as("table %s exists", table).isEqualTo(1);
        }
    }

    @Test
    void savesFulfilmentWithAssignedStaffAndTimestamps() {
        DeliveryStaff staff = staffRepository.saveAndFlush(new DeliveryStaff("Nimal Perera", "+94771234567"));
        Fulfilment f = fulfilment(UUID.randomUUID(), FulfilmentType.DELIVERY, FulfilmentStatus.ASSIGNED, "12 Galle Rd, Colombo");
        f.setAssignedStaff(staff);
        Fulfilment saved = fulfilmentRepository.saveAndFlush(f);

        Fulfilment loaded = fulfilmentRepository.findByOrderId(saved.getOrderId()).orElseThrow();
        assertThat(loaded.getId()).isNotNull();
        assertThat(loaded.getAssignedStaff().getName()).isEqualTo("Nimal Perera");
        assertThat(loaded.getCreatedAt()).isNotNull();
        assertThat(loaded.getUpdatedAt()).isNotNull();
        assertThat(staff.isAvailable()).as("new staff start available").isTrue();
    }

    @Test
    void orderIdIsUnique() {
        UUID orderId = UUID.randomUUID();
        fulfilmentRepository.saveAndFlush(
                fulfilment(orderId, FulfilmentType.COLLECTION, FulfilmentStatus.AWAITING_COLLECTION, null));

        assertThatThrownBy(() -> fulfilmentRepository.saveAndFlush(
                fulfilment(orderId, FulfilmentType.COLLECTION, FulfilmentStatus.AWAITING_COLLECTION, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deliveryWithoutAddressIsRejectedByDatabase() {
        assertThatThrownBy(() -> fulfilmentRepository.saveAndFlush(
                fulfilment(UUID.randomUUID(), FulfilmentType.DELIVERY, FulfilmentStatus.UNASSIGNED, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void staffPhoneIsUnique() {
        staffRepository.saveAndFlush(new DeliveryStaff("A", "+94770000001"));

        assertThatThrownBy(() -> staffRepository.saveAndFlush(new DeliveryStaff("B", "+94770000001")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void filterQueriesWork() {
        fulfilmentRepository.saveAndFlush(
                fulfilment(UUID.randomUUID(), FulfilmentType.COLLECTION, FulfilmentStatus.AWAITING_COLLECTION, null));
        fulfilmentRepository.saveAndFlush(
                fulfilment(UUID.randomUUID(), FulfilmentType.DELIVERY, FulfilmentStatus.UNASSIGNED, "1 Main St"));
        DeliveryStaff busy = new DeliveryStaff("Busy", "+94770000002");
        busy.setAvailable(false);
        staffRepository.saveAndFlush(busy);
        staffRepository.saveAndFlush(new DeliveryStaff("Free", "+94770000003"));

        PageRequest page = PageRequest.of(0, 10);
        assertThat(fulfilmentRepository.findByType(FulfilmentType.DELIVERY, page).getTotalElements()).isEqualTo(1);
        assertThat(fulfilmentRepository.findByStatus(FulfilmentStatus.AWAITING_COLLECTION, page).getTotalElements()).isEqualTo(1);
        assertThat(fulfilmentRepository.findByStatusAndType(FulfilmentStatus.UNASSIGNED, FulfilmentType.COLLECTION, page)
                .getTotalElements()).isZero();
        assertThat(staffRepository.findByAvailable(true, page).getContent())
                .extracting(DeliveryStaff::getName).containsExactly("Free");
    }

    @Test
    void fullDeliveryFlowFromOrderCreatedDetailsFreesTheCourierAtTheEnd() {
        UUID orderId = UUID.randomUUID();
        fulfilmentService.recordOrderDetails(orderId, FulfilmentType.DELIVERY, "5 Lake Rd");
        UUID staffId = staffService.createStaff(new DeliveryStaffRequest("Nimal", "+94771234567")).getId();

        // What kitchen-service sends: only the orderId (plus ticket id / readyAt)
        FulfilmentResponse created = fulfilmentService.createFulfilment(new FulfilmentRequest(orderId, null, null));
        assertThat(created.getStatus()).isEqualTo(FulfilmentStatus.UNASSIGNED);
        assertThat(created.getDeliveryAddress()).isEqualTo("5 Lake Rd");

        fulfilmentService.assignStaff(created.getId(), new AssignStaffRequest(staffId));
        assertThat(staffRepository.findById(staffId).orElseThrow().isAvailable()).isFalse();

        fulfilmentService.updateStatus(created.getId(), new FulfilmentStatusUpdateRequest(FulfilmentStatus.OUT_FOR_DELIVERY));
        FulfilmentResponse delivered = fulfilmentService.updateStatus(created.getId(),
                new FulfilmentStatusUpdateRequest(FulfilmentStatus.DELIVERED));

        assertThat(delivered.getStatus()).isEqualTo(FulfilmentStatus.DELIVERED);
        assertThat(fulfilmentService.getByOrderId(orderId).getStatus()).isEqualTo(FulfilmentStatus.DELIVERED);
        assertThat(staffRepository.findById(staffId).orElseThrow().isAvailable()).as("courier freed").isTrue();
        assertThat(staffService.listStaffOrders(staffId, 0, 10).getContent())
                .extracting(FulfilmentResponse::getOrderId).containsExactly(orderId);
        verify(fulfilmentEventProducer).publishFulfilmentStatusChanged(argThat(evt ->
                orderId.equals(evt.getOrderId()) && "OUT_FOR_DELIVERY".equals(evt.getStatus())));
        verify(fulfilmentEventProducer).publishFulfilmentStatusChanged(argThat(evt ->
                orderId.equals(evt.getOrderId()) && "DELIVERED".equals(evt.getStatus())));
    }

    @Test
    void fullCollectionFlow() {
        UUID orderId = UUID.randomUUID();
        FulfilmentResponse created = fulfilmentService.createFulfilment(
                new FulfilmentRequest(orderId, FulfilmentType.COLLECTION, null));
        assertThat(created.getStatus()).isEqualTo(FulfilmentStatus.AWAITING_COLLECTION);

        fulfilmentService.updateStatus(created.getId(), new FulfilmentStatusUpdateRequest(FulfilmentStatus.COLLECTED));

        assertThat(fulfilmentService.getByOrderId(orderId).getStatus()).isEqualTo(FulfilmentStatus.COLLECTED);
        assertThat(fulfilmentService.listFulfilments(FulfilmentStatus.COLLECTED, FulfilmentType.COLLECTION, 0, 10)
                .getTotalElements()).isEqualTo(1);
        verify(fulfilmentEventProducer).publishFulfilmentStatusChanged(argThat(evt ->
                orderId.equals(evt.getOrderId()) && "COLLECTED".equals(evt.getStatus())));
    }

    @Test
    void orderDeliveryInfoProjectionSaves() {
        UUID orderId = UUID.randomUUID();
        deliveryInfoRepository.saveAndFlush(new OrderDeliveryInfo(orderId, FulfilmentType.DELIVERY, "5 Lake Rd"));

        OrderDeliveryInfo info = deliveryInfoRepository.findById(orderId).orElseThrow();
        assertThat(info.getFulfilmentType()).isEqualTo(FulfilmentType.DELIVERY);
        assertThat(info.getReceivedAt()).isNotNull();
    }
}
