package com.foodhub.fulfilment.service;

import com.foodhub.fulfilment.dto.DeliveryStaffRequest;
import com.foodhub.fulfilment.dto.DeliveryStaffResponse;
import com.foodhub.fulfilment.entity.DeliveryStaff;
import com.foodhub.fulfilment.exception.DuplicateResourceException;
import com.foodhub.fulfilment.exception.ResourceNotFoundException;
import com.foodhub.fulfilment.mapper.FulfilmentMapper;
import com.foodhub.fulfilment.repository.DeliveryStaffRepository;
import com.foodhub.fulfilment.repository.FulfilmentRepository;
import com.foodhub.fulfilment.service.impl.DeliveryStaffServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DeliveryStaffServiceImplTest {

    @Mock
    private DeliveryStaffRepository staffRepository;
    @Mock
    private FulfilmentRepository fulfilmentRepository;

    private DeliveryStaffServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DeliveryStaffServiceImpl(staffRepository, fulfilmentRepository, new FulfilmentMapper());
    }

    @Test
    void newStaffStartAvailable() {
        when(staffRepository.saveAndFlush(any(DeliveryStaff.class))).thenAnswer(inv -> inv.getArgument(0));

        DeliveryStaffResponse r = service.createStaff(new DeliveryStaffRequest(" Nimal Perera ", "+94771234567"));

        assertThat(r.getName()).isEqualTo("Nimal Perera");
        assertThat(r.isAvailable()).isTrue();
    }

    @Test
    void duplicatePhoneIsRejected() {
        when(staffRepository.existsByPhone("+94771234567")).thenReturn(true);

        assertThatThrownBy(() -> service.createStaff(new DeliveryStaffRequest("A", "+94771234567")))
                .isInstanceOf(DuplicateResourceException.class);
        verify(staffRepository, never()).saveAndFlush(any());
    }

    @Test
    void listsOnlyAvailableStaffWhenAsked() {
        Page<DeliveryStaff> page = new PageImpl<>(List.of(new DeliveryStaff("Free", "+94770000003")));
        when(staffRepository.findByAvailable(eq(true), any(Pageable.class))).thenReturn(page);

        assertThat(service.listStaff(true, 0, 20).getContent())
                .extracting(DeliveryStaffResponse::getName).containsExactly("Free");
        verify(staffRepository, never()).findAll(any(Pageable.class));
    }

    @Test
    void ordersOfUnknownStaffAreNotFound() {
        UUID staffId = UUID.randomUUID();
        when(staffRepository.existsById(staffId)).thenReturn(false);

        assertThatThrownBy(() -> service.listStaffOrders(staffId, 0, 20))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void pageSizeIsCapped() {
        when(staffRepository.findAll(any(Pageable.class))).thenReturn(Page.empty());

        service.listStaff(null, 0, 10_000);

        verify(staffRepository).findAll(argThat((Pageable p) -> p.getPageSize() == DeliveryStaffService.MAX_PAGE_SIZE));
    }
}
