package com.foodhub.fulfilment.service;

import com.foodhub.fulfilment.dto.AssignStaffRequest;
import com.foodhub.fulfilment.dto.FulfilmentRequest;
import com.foodhub.fulfilment.dto.FulfilmentResponse;
import com.foodhub.fulfilment.dto.FulfilmentStatusUpdateRequest;
import com.foodhub.fulfilment.dto.PagedResponse;
import com.foodhub.fulfilment.enums.FulfilmentStatus;
import com.foodhub.fulfilment.enums.FulfilmentType;

import java.util.UUID;

public interface FulfilmentService {

    int MAX_PAGE_SIZE = 100;

    /** Creates the record for a READY order: COLLECTION starts AWAITING_COLLECTION, DELIVERY starts UNASSIGNED. */
    FulfilmentResponse createFulfilment(FulfilmentRequest request);

    /**
     * Stores (or refreshes) an order's fulfilment type and address from order.created,
     * so a later READY call carrying only the orderId can create the right record.
     */
    void recordOrderDetails(UUID orderId, FulfilmentType type, String deliveryAddress);

    /** Customer/restaurant lookup of the latest status for an order. */
    FulfilmentResponse getByOrderId(UUID orderId);

    /** Lists fulfilments oldest first, optionally filtered by status and/or type. */
    PagedResponse<FulfilmentResponse> listFulfilments(FulfilmentStatus status, FulfilmentType type, int page, int size);

    /** Assigns an available courier to an UNASSIGNED delivery and marks the courier unavailable. */
    FulfilmentResponse assignStaff(UUID fulfilmentId, AssignStaffRequest request);

    /** Advances the status one step; DELIVERED frees the courier. ASSIGNED is only reachable via assignStaff. */
    FulfilmentResponse updateStatus(UUID fulfilmentId, FulfilmentStatusUpdateRequest request);
}
