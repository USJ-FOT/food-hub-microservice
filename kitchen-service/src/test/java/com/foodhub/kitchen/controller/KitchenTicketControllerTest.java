package com.foodhub.kitchen.controller;

import com.foodhub.kitchen.dto.KitchenTicketItemRequest;
import com.foodhub.kitchen.dto.KitchenTicketItemResponse;
import com.foodhub.kitchen.dto.KitchenTicketRequest;
import com.foodhub.kitchen.dto.KitchenTicketResponse;
import com.foodhub.kitchen.dto.PagedResponse;
import com.foodhub.kitchen.dto.TicketStatusUpdateRequest;
import com.foodhub.kitchen.enums.TicketStatus;
import com.foodhub.kitchen.exception.DuplicateResourceException;
import com.foodhub.kitchen.exception.InvalidStatusTransitionException;
import com.foodhub.kitchen.exception.ResourceNotFoundException;
import com.foodhub.kitchen.service.KitchenTicketService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = KitchenTicketController.class)
class KitchenTicketControllerTest {

    private static final String BASE = "/api/kitchen/tickets";
    private static final UUID TICKET_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID ORDER_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private KitchenTicketService ticketService;

    private KitchenTicketRequest validRequest() {
        KitchenTicketRequest request = new KitchenTicketRequest();
        request.setOrderId(ORDER_ID);
        request.setScheduledTime(LocalDateTime.of(2026, 12, 24, 18, 30));
        request.setSpecialInstructions("No peanuts");
        request.setItems(List.of(new KitchenTicketItemRequest("Chicken Kottu", 2, "Extra spicy")));
        return request;
    }

    private KitchenTicketResponse response(TicketStatus status) {
        KitchenTicketResponse response = new KitchenTicketResponse();
        response.setId(TICKET_ID);
        response.setOrderId(ORDER_ID);
        response.setStatus(status);
        response.setItems(List.of(new KitchenTicketItemResponse(UUID.randomUUID(), "Chicken Kottu", 2, "Extra spicy")));
        return response;
    }

    // ---------- POST ----------

    @Test
    @DisplayName("POST creates a ticket: 201 with Location and X-Request-Id")
    void create_returns201() throws Exception {
        when(ticketService.createTicket(any())).thenReturn(response(TicketStatus.RECEIVED));

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith(BASE + "/" + TICKET_ID)))
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.status").value("RECEIVED"))
                .andExpect(jsonPath("$.items[0].itemName").value("Chicken Kottu"));
    }

    @Test
    @DisplayName("POST with missing orderId and no items returns 400 with field errors")
    void create_invalidBody_returns400() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{\"items\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.orderId").exists())
                .andExpect(jsonPath("$.errors.items").exists())
                .andExpect(jsonPath("$.requestId").isNotEmpty());
        verify(ticketService, never()).createTicket(any());
    }

    @Test
    @DisplayName("POST with quantity 0 returns 400")
    void create_badQuantity_returns400() throws Exception {
        KitchenTicketRequest request = validRequest();
        request.setItems(List.of(new KitchenTicketItemRequest("Rice", 0, null)));

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['items[0].quantity']").exists());
    }

    @Test
    @DisplayName("POST with an unknown field (e.g. status) returns 400 (no mass assignment)")
    void create_unknownField_returns400() throws Exception {
        String body = "{\"orderId\":\"" + ORDER_ID + "\",\"status\":\"READY\","
                + "\"items\":[{\"itemName\":\"Rice\",\"quantity\":1}]}";

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        verify(ticketService, never()).createTicket(any());
    }

    @Test
    @DisplayName("POST with malformed JSON returns 400 without echoing parser details")
    void create_malformedJson_returns400() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{\"orderId\": <script>"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", not(containsString("<script>"))))
                .andExpect(content().string(not(containsString("Exception"))));
    }

    @Test
    @DisplayName("POST for an order that already has a ticket returns 409")
    void create_duplicate_returns409() throws Exception {
        when(ticketService.createTicket(any()))
                .thenThrow(new DuplicateResourceException("A kitchen ticket already exists for order ID: " + ORDER_ID));

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.path").value(BASE));
    }

    @Test
    @DisplayName("POST with text/plain returns 415")
    void create_wrongContentType_returns415() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isUnsupportedMediaType());
    }

    // ---------- GET ----------

    @Test
    @DisplayName("GET list passes the status filter and returns a page")
    void list_withStatus() throws Exception {
        when(ticketService.listTickets(eq(TicketStatus.PREPARING), eq(0), eq(20)))
                .thenReturn(new PagedResponse<>(List.of(response(TicketStatus.PREPARING)), 0, 20, 1, 1));

        mockMvc.perform(get(BASE).param("status", "PREPARING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].status").value("PREPARING"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("GET list without status passes null")
    void list_withoutStatus() throws Exception {
        when(ticketService.listTickets(isNull(), anyInt(), anyInt()))
                .thenReturn(new PagedResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get(BASE)).andExpect(status().isOk());
        verify(ticketService).listTickets(null, 0, 20);
    }

    @Test
    @DisplayName("GET list with an unknown status returns 400")
    void list_invalidStatus_returns400() throws Exception {
        mockMvc.perform(get(BASE).param("status", "COOKED"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET list with size above 100 returns 400")
    void list_sizeTooLarge_returns400() throws Exception {
        mockMvc.perform(get(BASE).param("size", "1000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.size").exists());
    }

    @Test
    @DisplayName("GET /scheduled returns scheduled tickets")
    void scheduled_returns200() throws Exception {
        KitchenTicketResponse scheduled = response(TicketStatus.RECEIVED);
        scheduled.setScheduledTime(LocalDateTime.of(2026, 12, 24, 18, 30));
        when(ticketService.listScheduledTickets(isNull(), eq(0), eq(20)))
                .thenReturn(new PagedResponse<>(List.of(scheduled), 0, 20, 1, 1));

        mockMvc.perform(get(BASE + "/scheduled"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].scheduledTime").value("2026-12-24T18:30:00"));
    }

    @Test
    @DisplayName("GET /{id} returns the ticket")
    void getById_returns200() throws Exception {
        when(ticketService.getTicket(TICKET_ID)).thenReturn(response(TicketStatus.PREPARING));

        mockMvc.perform(get(BASE + "/" + TICKET_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(TICKET_ID.toString()))
                .andExpect(jsonPath("$.status").value("PREPARING"));
    }

    @Test
    @DisplayName("GET /{id} for a missing ticket returns 404")
    void getById_missing_returns404() throws Exception {
        when(ticketService.getTicket(TICKET_ID))
                .thenThrow(new ResourceNotFoundException("Kitchen ticket not found with ID: " + TICKET_ID));

        mockMvc.perform(get(BASE + "/" + TICKET_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("GET /{id} with a non-UUID id returns 400")
    void getById_badId_returns400() throws Exception {
        mockMvc.perform(get(BASE + "/not-a-uuid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET /order/{orderId} returns the latest status for the order")
    void getByOrder_returns200() throws Exception {
        when(ticketService.getTicketByOrderId(ORDER_ID)).thenReturn(response(TicketStatus.READY));

        mockMvc.perform(get(BASE + "/order/" + ORDER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(ORDER_ID.toString()))
                .andExpect(jsonPath("$.status").value("READY"));
    }

    // ---------- PATCH ----------

    @Test
    @DisplayName("PATCH status with a valid transition returns 200")
    void patchStatus_returns200() throws Exception {
        when(ticketService.updateStatus(eq(TICKET_ID), any())).thenReturn(response(TicketStatus.PREPARING));

        mockMvc.perform(patch(BASE + "/" + TICKET_ID + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TicketStatusUpdateRequest(TicketStatus.PREPARING))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PREPARING"));
    }

    @Test
    @DisplayName("PATCH status with an invalid transition returns 409")
    void patchStatus_invalidTransition_returns409() throws Exception {
        when(ticketService.updateStatus(eq(TICKET_ID), any()))
                .thenThrow(new InvalidStatusTransitionException(TicketStatus.RECEIVED, TicketStatus.READY));

        mockMvc.perform(patch(BASE + "/" + TICKET_ID + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"READY\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("RECEIVED -> PREPARING -> READY")));
    }

    @Test
    @DisplayName("PATCH status without a status returns 400")
    void patchStatus_missingStatus_returns400() throws Exception {
        mockMvc.perform(patch(BASE + "/" + TICKET_ID + "/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").exists());
    }

    @Test
    @DisplayName("DELETE is not supported: 405")
    void delete_returns405() throws Exception {
        mockMvc.perform(delete(BASE + "/" + TICKET_ID))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    @DisplayName("Unexpected errors return a generic 500 without internals")
    void unexpectedError_returnsGeneric500() throws Exception {
        when(ticketService.getTicket(TICKET_ID)).thenThrow(new IllegalStateException("db password=secret"));

        mockMvc.perform(get(BASE + "/" + TICKET_ID))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Something went wrong. Please try again."))
                .andExpect(content().string(not(containsString("secret"))));
    }

    @Test
    @DisplayName("A well-formed incoming X-Request-Id is echoed; a malicious one is replaced")
    void requestIdHeader() throws Exception {
        when(ticketService.getTicket(TICKET_ID)).thenReturn(response(TicketStatus.RECEIVED));

        mockMvc.perform(get(BASE + "/" + TICKET_ID).header("X-Request-Id", "gateway-req-12345"))
                .andExpect(header().string("X-Request-Id", "gateway-req-12345"));

        mockMvc.perform(get(BASE + "/" + TICKET_ID).header("X-Request-Id", "bad\r\nInjected: yes"))
                .andExpect(header().string("X-Request-Id", not(containsString("Injected"))));
    }
}
