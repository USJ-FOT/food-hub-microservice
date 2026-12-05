package com.foodhub.fulfilment.service;

import com.foodhub.fulfilment.dto.AssignStaffRequest;
import com.foodhub.fulfilment.dto.FulfilmentRequest;
import com.foodhub.fulfilment.dto.FulfilmentResponse;
import com.foodhub.fulfilment.dto.FulfilmentStatusUpdateRequest;
import com.foodhub.fulfilment.entity.DeliveryStaff;
import com.foodhub.fulfilment.entity.Fulfilment;
import com.foodhub.fulfilment.entity.OrderDeliveryInfo;
import com.foodhub.fulfilment.enums.FulfilmentStatus;
import com.foodhub.fulfilment.enums.FulfilmentType;
import com.foodhub.fulfilment.event.FulfilmentStatusChangedEvent;
import com.foodhub.fulfilment.exception.*;
import com.foodhub.fulfilment.mapper.FulfilmentMapper;
import com.foodhub.fulfilment.repository.DeliveryStaffRepository;
import com.foodhub.fulfilment.repository.FulfilmentRepository;
import com.foodhub.fulfilment.repository.OrderDeliveryInfoRepository;
import com.foodhub.fulfilment.service.impl.FulfilmentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FulfilmentServiceImplTest {

    @Mock
    private FulfilmentRepository fulfilmentRepository;
    @Mock
    private DeliveryStaffRepository staffRepository;
    @Mock
    private OrderDeliveryInfoRepository deliveryInfoRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private FulfilmentServiceImpl service;

    private final UUID orderId = UUID.randomUUID();
    private final UUID fulfilmentId = UUID.randomUUID();
    private final UUID staffId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new FulfilmentServiceImpl(fulfilmentRepository, staffRepository, deliveryInfoRepository,
                new FulfilmentMapper(), eventPublisher);
    }

    private Fulfilment fulfilment(FulfilmentType type, FulfilmentStatus status) {
        Fulfilment f = new Fulfilment();
        f.setId(fulfilmentId);
        f.setOrderId(orderId);
        f.setType(type);
        f.setStatus(status);
        f.setDeliveryAddress(type == FulfilmentType.DELIVERY ? "12 Galle Rd" : null);
        return f;
    }

    private DeliveryStaff staff(boolean available) {
        DeliveryStaff s = new DeliveryStaff("Nimal", "+94771234567");
        s.setId(staffId);
        s.setAvailable(available);
        return s;
    }

    private void returnSavedArgument() {
        when(fulfilmentRepository.saveAndFlush(any(Fulfilment.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Nested
    class Create {

        @Test
        void collectionStartsAwaitingCollectionWithoutAddress() {
            returnSavedArgument();

            FulfilmentResponse r = service.createFulfilment(
                    new FulfilmentRequest(orderId, FulfilmentType.COLLECTION, "ignored address"));

            assertThat(r.getStatus()).isEqualTo(FulfilmentStatus.AWAITING_COLLECTION);
            assertThat(r.getDeliveryAddress()).as("collection keeps no address").isNull();
        }

        @Test
        void deliveryStartsUnassignedWithTrimmedAddress() {
            returnSavedArgument();

            FulfilmentResponse r = service.createFulfilment(
                    new FulfilmentRequest(orderId, FulfilmentType.DELIVERY, "  12 Galle Rd  "));

            assertThat(r.getStatus()).isEqualTo(FulfilmentStatus.UNASSIGNED);
            assertThat(r.getDeliveryAddress()).isEqualTo("12 Galle Rd");
        }

        @Test
        void deliveryWithoutAddressIsRejected() {
            assertThatThrownBy(() -> service.createFulfilment(
                    new FulfilmentRequest(orderId, FulfilmentType.DELIVERY, "   ")))
                    .isInstanceOf(InvalidFulfilmentException.class);
            verify(fulfilmentRepository, never()).saveAndFlush(any());
        }

        @Test
        void kitchenCallWithOnlyOrderIdUsesOrderCreatedDetails() {
            when(deliveryInfoRepository.findById(orderId)).thenReturn(Optional.of(
                    new OrderDeliveryInfo(orderId, FulfilmentType.DELIVERY, "5 Lake Rd")));
            returnSavedArgument();

            FulfilmentResponse r = service.createFulfilment(new FulfilmentRequest(orderId, null, null));

            assertThat(r.getType()).isEqualTo(FulfilmentType.DELIVERY);
            assertThat(r.getStatus()).isEqualTo(FulfilmentStatus.UNASSIGNED);
            assertThat(r.getDeliveryAddress()).isEqualTo("5 Lake Rd");
        }

        @Test
        void unknownTypeWithoutOrderDetailsIsRejected() {
            when(deliveryInfoRepository.findById(orderId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.createFulfilment(new FulfilmentRequest(orderId, null, null)))
                    .isInstanceOf(OrderDetailsUnavailableException.class);
        }

        @Test
        void duplicateOrderIsRejected() {
            when(fulfilmentRepository.existsByOrderId(orderId)).thenReturn(true);

            assertThatThrownBy(() -> service.createFulfilment(
                    new FulfilmentRequest(orderId, FulfilmentType.COLLECTION, null)))
                    .isInstanceOf(DuplicateResourceException.class);
        }

        @Test
        void concurrentDuplicateHittingUniqueConstraintIsRejectedAsDuplicate() {
            when(fulfilmentRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk"));

            assertThatThrownBy(() -> service.createFulfilment(
                    new FulfilmentRequest(orderId, FulfilmentType.COLLECTION, null)))
                    .isInstanceOf(DuplicateResourceException.class);
        }
    }

    @Nested
    class Assign {

        @Test
        void assignsAvailableStaffAndMarksThemUnavailable() {
            Fulfilment f = fulfilment(FulfilmentType.DELIVERY, FulfilmentStatus.UNASSIGNED);
            DeliveryStaff s = staff(true);
            when(fulfilmentRepository.findWithStaffById(fulfilmentId)).thenReturn(Optional.of(f));
            when(staffRepository.findById(staffId)).thenReturn(Optional.of(s));
            returnSavedArgument();

            FulfilmentResponse r = service.assignStaff(fulfilmentId, new AssignStaffRequest(staffId));

            assertThat(r.getStatus()).isEqualTo(FulfilmentStatus.ASSIGNED);
            assertThat(r.getAssignedStaffId()).isEqualTo(staffId);
            assertThat(s.isAvailable()).isFalse();
            verify(staffRepository).saveAndFlush(s);
        }

        @Test
        void collectionOrderCannotBeAssigned() {
            when(fulfilmentRepository.findWithStaffById(fulfilmentId))
                    .thenReturn(Optional.of(fulfilment(FulfilmentType.COLLECTION, FulfilmentStatus.AWAITING_COLLECTION)));

            assertThatThrownBy(() -> service.assignStaff(fulfilmentId, new AssignStaffRequest(staffId)))
                    .isInstanceOf(AssignmentNotAllowedException.class);
            verifyNoInteractions(staffRepository);
        }

        @Test
        void unavailableStaffCannotBeAssigned() {
            when(fulfilmentRepository.findWithStaffById(fulfilmentId))
                    .thenReturn(Optional.of(fulfilment(FulfilmentType.DELIVERY, FulfilmentStatus.UNASSIGNED)));
            when(staffRepository.findById(staffId)).thenReturn(Optional.of(staff(false)));

            assertThatThrownBy(() -> service.assignStaff(fulfilmentId, new AssignStaffRequest(staffId)))
                    .isInstanceOf(AssignmentNotAllowedException.class);
            verify(fulfilmentRepository, never()).saveAndFlush(any());
        }

        @Test
        void alreadyAssignedOrderCannotBeReassigned() {
            when(fulfilmentRepository.findWithStaffById(fulfilmentId))
                    .thenReturn(Optional.of(fulfilment(FulfilmentType.DELIVERY, FulfilmentStatus.ASSIGNED)));

            assertThatThrownBy(() -> service.assignStaff(fulfilmentId, new AssignStaffRequest(staffId)))
                    .isInstanceOf(InvalidStatusTransitionException.class);
        }

        @Test
        void unknownStaffIsNotFound() {
            when(fulfilmentRepository.findWithStaffById(fulfilmentId))
                    .thenReturn(Optional.of(fulfilment(FulfilmentType.DELIVERY, FulfilmentStatus.UNASSIGNED)));
            when(staffRepository.findById(staffId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.assignStaff(fulfilmentId, new AssignStaffRequest(staffId)))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void unknownFulfilmentIsNotFound() {
            when(fulfilmentRepository.findWithStaffById(fulfilmentId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.assignStaff(fulfilmentId, new AssignStaffRequest(staffId)))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    class Status {

        @Test
        void collectionCanBeCollected() {
            when(fulfilmentRepository.findWithStaffById(fulfilmentId))
                    .thenReturn(Optional.of(fulfilment(FulfilmentType.COLLECTION, FulfilmentStatus.AWAITING_COLLECTION)));
            returnSavedArgument();

            assertThat(service.updateStatus(fulfilmentId, new FulfilmentStatusUpdateRequest(FulfilmentStatus.COLLECTED))
                    .getStatus()).isEqualTo(FulfilmentStatus.COLLECTED);

            ArgumentCaptor<FulfilmentStatusChangedEvent> captor =
                    ArgumentCaptor.forClass(FulfilmentStatusChangedEvent.class);
            verify(eventPublisher).publishEvent(captor.capture());
            assertThat(captor.getValue().orderId()).isEqualTo(orderId);
            assertThat(captor.getValue().previousStatus()).isEqualTo(FulfilmentStatus.AWAITING_COLLECTION);
            assertThat(captor.getValue().status()).isEqualTo(FulfilmentStatus.COLLECTED);
        }

        @Test
        void assignedCanGoOutForDeliveryAndStaffStaysBusy() {
            Fulfilment f = fulfilment(FulfilmentType.DELIVERY, FulfilmentStatus.ASSIGNED);
            DeliveryStaff s = staff(false);
            f.setAssignedStaff(s);
            when(fulfilmentRepository.findWithStaffById(fulfilmentId)).thenReturn(Optional.of(f));
            returnSavedArgument();

            service.updateStatus(fulfilmentId, new FulfilmentStatusUpdateRequest(FulfilmentStatus.OUT_FOR_DELIVERY));

            assertThat(f.getStatus()).isEqualTo(FulfilmentStatus.OUT_FOR_DELIVERY);
            assertThat(s.isAvailable()).isFalse();

            ArgumentCaptor<FulfilmentStatusChangedEvent> captor =
                    ArgumentCaptor.forClass(FulfilmentStatusChangedEvent.class);
            verify(eventPublisher).publishEvent(captor.capture());
            assertThat(captor.getValue().orderId()).isEqualTo(orderId);
            assertThat(captor.getValue().status()).isEqualTo(FulfilmentStatus.OUT_FOR_DELIVERY);
        }

        @Test
        void deliveredFreesTheStaffMemberAndKeepsTheAssignment() {
            Fulfilment f = fulfilment(FulfilmentType.DELIVERY, FulfilmentStatus.OUT_FOR_DELIVERY);
            DeliveryStaff s = staff(false);
            f.setAssignedStaff(s);
            when(fulfilmentRepository.findWithStaffById(fulfilmentId)).thenReturn(Optional.of(f));
            returnSavedArgument();

            FulfilmentResponse r = service.updateStatus(fulfilmentId,
                    new FulfilmentStatusUpdateRequest(FulfilmentStatus.DELIVERED));

            assertThat(r.getStatus()).isEqualTo(FulfilmentStatus.DELIVERED);
            assertThat(r.getAssignedStaffId()).as("final record keeps who delivered it").isEqualTo(staffId);
            assertThat(s.isAvailable()).isTrue();
            verify(staffRepository).saveAndFlush(s);

            ArgumentCaptor<FulfilmentStatusChangedEvent> captor =
                    ArgumentCaptor.forClass(FulfilmentStatusChangedEvent.class);
            verify(eventPublisher).publishEvent(captor.capture());
            assertThat(captor.getValue().status()).isEqualTo(FulfilmentStatus.DELIVERED);
        }

        @Test
        void skippingAStepIsRejected() {
            when(fulfilmentRepository.findWithStaffById(fulfilmentId))
                    .thenReturn(Optional.of(fulfilment(FulfilmentType.DELIVERY, FulfilmentStatus.ASSIGNED)));

            assertThatThrownBy(() -> service.updateStatus(fulfilmentId,
                    new FulfilmentStatusUpdateRequest(FulfilmentStatus.DELIVERED)))
                    .isInstanceOf(InvalidStatusTransitionException.class);
            verify(fulfilmentRepository, never()).saveAndFlush(any());
            verifyNoInteractions(eventPublisher);
        }

        @Test
        void collectionCannotUseDeliveryStatuses() {
            when(fulfilmentRepository.findWithStaffById(fulfilmentId))
                    .thenReturn(Optional.of(fulfilment(FulfilmentType.COLLECTION, FulfilmentStatus.AWAITING_COLLECTION)));

            assertThatThrownBy(() -> service.updateStatus(fulfilmentId,
                    new FulfilmentStatusUpdateRequest(FulfilmentStatus.OUT_FOR_DELIVERY)))
                    .isInstanceOf(InvalidStatusTransitionException.class);
        }

        @Test
        void assignedCanOnlyBeReachedThroughAssign() {
            when(fulfilmentRepository.findWithStaffById(fulfilmentId))
                    .thenReturn(Optional.of(fulfilment(FulfilmentType.DELIVERY, FulfilmentStatus.UNASSIGNED)));

            assertThatThrownBy(() -> service.updateStatus(fulfilmentId,
                    new FulfilmentStatusUpdateRequest(FulfilmentStatus.ASSIGNED)))
                    .isInstanceOf(InvalidStatusTransitionException.class)
                    .hasMessageContaining("assign endpoint");
        }

        @Test
        void finalStatusCannotChange() {
            when(fulfilmentRepository.findWithStaffById(fulfilmentId))
                    .thenReturn(Optional.of(fulfilment(FulfilmentType.DELIVERY, FulfilmentStatus.DELIVERED)));

            assertThatThrownBy(() -> service.updateStatus(fulfilmentId,
                    new FulfilmentStatusUpdateRequest(FulfilmentStatus.OUT_FOR_DELIVERY)))
                    .isInstanceOf(InvalidStatusTransitionException.class);
        }
    }

    @Nested
    class OrderDetails {

        @Test
        void recordsDeliveryDetails() {
            when(deliveryInfoRepository.findById(orderId)).thenReturn(Optional.empty());

            service.recordOrderDetails(orderId, FulfilmentType.DELIVERY, " 5 Lake Rd ");

            ArgumentCaptor<OrderDeliveryInfo> captor = ArgumentCaptor.forClass(OrderDeliveryInfo.class);
            verify(deliveryInfoRepository).save(captor.capture());
            assertThat(captor.getValue().getFulfilmentType()).isEqualTo(FulfilmentType.DELIVERY);
            assertThat(captor.getValue().getDeliveryAddress()).isEqualTo("5 Lake Rd");
        }

        @Test
        void collectionDetailsKeepNoAddress() {
            when(deliveryInfoRepository.findById(orderId)).thenReturn(Optional.empty());

            service.recordOrderDetails(orderId, FulfilmentType.COLLECTION, "some address");

            ArgumentCaptor<OrderDeliveryInfo> captor = ArgumentCaptor.forClass(OrderDeliveryInfo.class);
            verify(deliveryInfoRepository).save(captor.capture());
            assertThat(captor.getValue().getDeliveryAddress()).isNull();
        }
    }
}
