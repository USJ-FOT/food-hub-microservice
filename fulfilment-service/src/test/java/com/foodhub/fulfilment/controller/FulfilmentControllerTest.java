package com.foodhub.fulfilment.controller;

import com.foodhub.fulfilment.dto.FulfilmentResponse;
import com.foodhub.fulfilment.dto.PagedResponse;
import com.foodhub.fulfilment.enums.FulfilmentStatus;
import com.foodhub.fulfilment.enums.FulfilmentType;
import com.foodhub.fulfilment.exception.AssignmentNotAllowedException;
import com.foodhub.fulfilment.exception.DuplicateResourceException;
import com.foodhub.fulfilment.exception.InvalidFulfilmentException;
import com.foodhub.fulfilment.exception.InvalidStatusTransitionException;
import com.foodhub.fulfilment.exception.OrderDetailsUnavailableException;
import com.foodhub.fulfilment.exception.ResourceNotFoundException;
import com.foodhub.fulfilment.service.FulfilmentService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = FulfilmentController.class)
class FulfilmentControllerTest {

    private static final String BASE = "/api/fulfilment/orders";
    private static final UUID ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID ORDER_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final UUID STAFF_ID = UUID.fromString("77777777-7777-7777-7777-777777777777");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FulfilmentService fulfilmentService;

    private FulfilmentResponse response(FulfilmentType type, FulfilmentStatus status) {
        FulfilmentResponse r = new FulfilmentResponse();
        r.setId(ID);
        r.setOrderId(ORDER_ID);
        r.setType(type);
        r.setStatus(status);
        r.setDeliveryAddress(type == FulfilmentType.DELIVERY ? "12 Galle Rd" : null);
        return r;
    }

    // ---------- POST ----------

    @Test
    @DisplayName("POST with kitchen-service's exact body: 201, Location and X-Request-Id")
    void create_kitchenBody_returns201() throws Exception {
        when(fulfilmentService.createFulfilment(any()))
                .thenReturn(response(FulfilmentType.DELIVERY, FulfilmentStatus.UNASSIGNED));

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("""
                        {"orderId":"%s","kitchenTicketId":"%s","readyAt":"2026-12-03T10:15:30"}
                        """.formatted(ORDER_ID, UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith(BASE + "/" + ORDER_ID)))
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.status").value("UNASSIGNED"))
                .andExpect(jsonPath("$.type").value("DELIVERY"));
    }

    @Test
    @DisplayName("POST manual collection: 201")
    void create_manualCollection_returns201() throws Exception {
        when(fulfilmentService.createFulfilment(argThat(r -> r.getType() == FulfilmentType.COLLECTION)))
                .thenReturn(response(FulfilmentType.COLLECTION, FulfilmentStatus.AWAITING_COLLECTION));

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + ORDER_ID + "\",\"type\":\"COLLECTION\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AWAITING_COLLECTION"));
    }

    @Test
    @DisplayName("POST without orderId: 400 with field error")
    void create_missingOrderId_returns400() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"COLLECTION\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.orderId").value("Order ID is required"))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
        verify(fulfilmentService, never()).createFulfilment(any());
    }

    @Test
    @DisplayName("POST trying to set status or id: 400 (unknown fields rejected)")
    void create_unknownField_returns400() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + ORDER_ID + "\",\"type\":\"DELIVERY\",\"deliveryAddress\":\"x\",\"status\":\"DELIVERED\"}"))
                .andExpect(status().isBadRequest());
        verify(fulfilmentService, never()).createFulfilment(any());
    }

    @Test
    @DisplayName("POST with invalid type value: 400")
    void create_invalidType_returns400() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + ORDER_ID + "\",\"type\":\"DRONE\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("POST delivery without address: 400")
    void create_deliveryWithoutAddress_returns400() throws Exception {
        when(fulfilmentService.createFulfilment(any()))
                .thenThrow(new InvalidFulfilmentException("A delivery address is required for DELIVERY orders"));

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + ORDER_ID + "\",\"type\":\"DELIVERY\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("delivery address is required")));
    }

    @Test
    @DisplayName("POST address over 255 chars: 400")
    void create_addressTooLong_returns400() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + ORDER_ID + "\",\"type\":\"DELIVERY\",\"deliveryAddress\":\"" + "a".repeat(256) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.deliveryAddress").exists());
    }

    @Test
    @DisplayName("POST when the order's type is unknown: 422")
    void create_typeUnknown_returns422() throws Exception {
        when(fulfilmentService.createFulfilment(any()))
                .thenThrow(new OrderDetailsUnavailableException("Fulfilment type is not known"));

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + ORDER_ID + "\"}"))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    @DisplayName("POST duplicate orderId: 409")
    void create_duplicate_returns409() throws Exception {
        when(fulfilmentService.createFulfilment(any()))
                .thenThrow(new DuplicateResourceException("A fulfilment record already exists for order ID: " + ORDER_ID));

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"" + ORDER_ID + "\",\"type\":\"COLLECTION\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"));
    }

    @Test
    @DisplayName("POST malformed JSON: 400 without echoing parser details")
    void create_malformedJson_returns400() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(not(containsString("Exception"))))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    // ---------- GET ----------

    @Test
    @DisplayName("GET by orderId: 200")
    void getByOrderId_returns200() throws Exception {
        when(fulfilmentService.getByOrderId(ORDER_ID))
                .thenReturn(response(FulfilmentType.DELIVERY, FulfilmentStatus.DELIVERED));

        mockMvc.perform(get(BASE + "/" + ORDER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(ORDER_ID.toString()))
                .andExpect(jsonPath("$.status").value("DELIVERED"));
    }

    @Test
    @DisplayName("GET by unknown orderId: 404")
    void getByOrderId_notFound_returns404() throws Exception {
        when(fulfilmentService.getByOrderId(ORDER_ID))
                .thenThrow(new ResourceNotFoundException("Fulfilment not found for order ID: " + ORDER_ID));

        mockMvc.perform(get(BASE + "/" + ORDER_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.path").value(BASE + "/" + ORDER_ID));
    }

    @Test
    @DisplayName("GET with a non-UUID id: 400")
    void getByOrderId_badUuid_returns400() throws Exception {
        mockMvc.perform(get(BASE + "/not-a-uuid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET list passes status and type filters")
    void list_withFilters_returns200() throws Exception {
        when(fulfilmentService.listFulfilments(eq(FulfilmentStatus.UNASSIGNED), eq(FulfilmentType.DELIVERY), eq(0), eq(20)))
                .thenReturn(new PagedResponse<>(List.of(response(FulfilmentType.DELIVERY, FulfilmentStatus.UNASSIGNED)),
                        0, 20, 1, 1));

        mockMvc.perform(get(BASE).param("status", "UNASSIGNED").param("type", "DELIVERY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("GET list without filters")
    void list_noFilters_returns200() throws Exception {
        when(fulfilmentService.listFulfilments(isNull(), isNull(), anyInt(), anyInt()))
                .thenReturn(new PagedResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get(BASE)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("GET list with invalid status value: 400")
    void list_invalidStatus_returns400() throws Exception {
        mockMvc.perform(get(BASE).param("status", "LOST"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET list with size over 100: 400")
    void list_sizeTooLarge_returns400() throws Exception {
        mockMvc.perform(get(BASE).param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.size").exists());
    }

    // ---------- PATCH assign ----------

    @Test
    @DisplayName("PATCH assign: 200 and ASSIGNED")
    void assign_returns200() throws Exception {
        FulfilmentResponse assigned = response(FulfilmentType.DELIVERY, FulfilmentStatus.ASSIGNED);
        assigned.setAssignedStaffId(STAFF_ID);
        assigned.setAssignedStaffName("Nimal");
        when(fulfilmentService.assignStaff(eq(ID), argThat(r -> STAFF_ID.equals(r.getStaffId())))).thenReturn(assigned);

        mockMvc.perform(patch(BASE + "/" + ID + "/assign").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staffId\":\"" + STAFF_ID + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.assignedStaffName").value("Nimal"))
                .andExpect(jsonPath("$.assignedStaffPhone").doesNotExist());
    }

    @Test
    @DisplayName("PATCH assign without staffId: 400")
    void assign_missingStaffId_returns400() throws Exception {
        mockMvc.perform(patch(BASE + "/" + ID + "/assign").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.staffId").value("Staff ID is required"));
    }

    @Test
    @DisplayName("PATCH assign a COLLECTION order: 409")
    void assign_collection_returns409() throws Exception {
        when(fulfilmentService.assignStaff(eq(ID), any()))
                .thenThrow(new AssignmentNotAllowedException("COLLECTION orders ... cannot be assigned"));

        mockMvc.perform(patch(BASE + "/" + ID + "/assign").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staffId\":\"" + STAFF_ID + "\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("PATCH assign to unknown staff: 404")
    void assign_unknownStaff_returns404() throws Exception {
        when(fulfilmentService.assignStaff(eq(ID), any()))
                .thenThrow(new ResourceNotFoundException("Delivery staff not found with ID: " + STAFF_ID));

        mockMvc.perform(patch(BASE + "/" + ID + "/assign").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staffId\":\"" + STAFF_ID + "\"}"))
                .andExpect(status().isNotFound());
    }

    // ---------- PATCH status ----------

    @Test
    @DisplayName("PATCH status valid: 200")
    void status_valid_returns200() throws Exception {
        when(fulfilmentService.updateStatus(eq(ID), argThat(r -> r.getStatus() == FulfilmentStatus.OUT_FOR_DELIVERY)))
                .thenReturn(response(FulfilmentType.DELIVERY, FulfilmentStatus.OUT_FOR_DELIVERY));

        mockMvc.perform(patch(BASE + "/" + ID + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OUT_FOR_DELIVERY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OUT_FOR_DELIVERY"));
    }

    @Test
    @DisplayName("PATCH status invalid transition: 409 with allowed flow in message")
    void status_invalidTransition_returns409() throws Exception {
        when(fulfilmentService.updateStatus(eq(ID), any()))
                .thenThrow(new InvalidStatusTransitionException(FulfilmentStatus.UNASSIGNED, FulfilmentStatus.DELIVERED));

        mockMvc.perform(patch(BASE + "/" + ID + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("UNASSIGNED to DELIVERED")));
    }

    @Test
    @DisplayName("PATCH status missing: 400")
    void status_missing_returns400() throws Exception {
        mockMvc.perform(patch(BASE + "/" + ID + "/status").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").value("Status is required"));
    }

    @Test
    @DisplayName("Unsupported method: 405")
    void unsupportedMethod_returns405() throws Exception {
        mockMvc.perform(delete(BASE + "/" + ORDER_ID))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    @DisplayName("Unexpected error: generic 500 without internals")
    void unexpectedError_returnsGeneric500() throws Exception {
        when(fulfilmentService.getByOrderId(ORDER_ID)).thenThrow(new IllegalStateException("db password=secret"));

        mockMvc.perform(get(BASE + "/" + ORDER_ID))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Something went wrong. Please try again."))
                .andExpect(content().string(not(containsString("secret"))));
    }
}
