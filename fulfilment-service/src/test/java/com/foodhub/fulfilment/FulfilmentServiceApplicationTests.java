package com.foodhub.fulfilment;

import com.foodhub.fulfilment.entity.DeliveryStaff;
import com.foodhub.fulfilment.entity.Fulfilment;
import com.foodhub.fulfilment.entity.OrderDeliveryInfo;
import com.foodhub.fulfilment.enums.FulfilmentStatus;
import com.foodhub.fulfilment.enums.FulfilmentType;
import com.foodhub.fulfilment.repository.DeliveryStaffRepository;
import com.foodhub.fulfilment.repository.FulfilmentRepository;
import com.foodhub.fulfilment.repository.OrderDeliveryInfoRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
    void orderDeliveryInfoProjectionSaves() {
        UUID orderId = UUID.randomUUID();
        deliveryInfoRepository.saveAndFlush(new OrderDeliveryInfo(orderId, FulfilmentType.DELIVERY, "5 Lake Rd"));

        OrderDeliveryInfo info = deliveryInfoRepository.findById(orderId).orElseThrow();
        assertThat(info.getFulfilmentType()).isEqualTo(FulfilmentType.DELIVERY);
        assertThat(info.getReceivedAt()).isNotNull();
    }
}
