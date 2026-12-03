package com.foodhub.fulfilment.controller;

import com.foodhub.fulfilment.dto.DeliveryStaffResponse;
import com.foodhub.fulfilment.dto.PagedResponse;
import com.foodhub.fulfilment.exception.DuplicateResourceException;
import com.foodhub.fulfilment.exception.ResourceNotFoundException;
import com.foodhub.fulfilment.service.DeliveryStaffService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = DeliveryStaffController.class)
class DeliveryStaffControllerTest {

    private static final String BASE = "/api/fulfilment/delivery-staff";
    private static final UUID STAFF_ID = UUID.fromString("77777777-7777-7777-7777-777777777777");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DeliveryStaffService staffService;

    private DeliveryStaffResponse staff(boolean available) {
        return new DeliveryStaffResponse(STAFF_ID, "Nimal Perera", "+94771234567", available, LocalDateTime.now());
    }

    @Test
    @DisplayName("POST staff: 201 and available")
    void create_returns201() throws Exception {
        when(staffService.createStaff(any())).thenReturn(staff(true));

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Nimal Perera\",\"phone\":\"+94771234567\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(STAFF_ID.toString()))
                .andExpect(jsonPath("$.available").value(true));
    }

    @Test
    @DisplayName("POST staff with bad phone and blank name: 400 with both field errors")
    void create_invalid_returns400() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\" \",\"phone\":\"call me\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.phone").exists());
        verify(staffService, never()).createStaff(any());
    }

    @Test
    @DisplayName("POST staff trying to set available: 400 (unknown field)")
    void create_settingAvailable_returns400() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"A\",\"phone\":\"+94771234567\",\"available\":false}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("POST staff with duplicate phone: 409")
    void create_duplicatePhone_returns409() throws Exception {
        when(staffService.createStaff(any()))
                .thenThrow(new DuplicateResourceException("A delivery staff member with this phone number already exists"));

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"A\",\"phone\":\"+94771234567\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("GET available=true lists available staff")
    void listAvailable_returns200() throws Exception {
        when(staffService.listStaff(eq(true), anyInt(), anyInt()))
                .thenReturn(new PagedResponse<>(List.of(staff(true)), 0, 20, 1, 1));

        mockMvc.perform(get(BASE).param("available", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].available").value(true));
    }

    @Test
    @DisplayName("GET staff orders for unknown staff: 404")
    void staffOrders_unknown_returns404() throws Exception {
        when(staffService.listStaffOrders(eq(STAFF_ID), anyInt(), anyInt()))
                .thenThrow(new ResourceNotFoundException("Delivery staff not found with ID: " + STAFF_ID));

        mockMvc.perform(get(BASE + "/" + STAFF_ID + "/orders"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("GET staff orders: 200")
    void staffOrders_returns200() throws Exception {
        when(staffService.listStaffOrders(eq(STAFF_ID), anyInt(), anyInt()))
                .thenReturn(new PagedResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get(BASE + "/" + STAFF_ID + "/orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }
}
