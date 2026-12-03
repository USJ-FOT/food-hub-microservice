package com.foodhub.fulfilment.service;

import com.foodhub.fulfilment.dto.DeliveryStaffRequest;
import com.foodhub.fulfilment.dto.DeliveryStaffResponse;
import com.foodhub.fulfilment.dto.FulfilmentResponse;
import com.foodhub.fulfilment.dto.PagedResponse;

import java.util.UUID;

public interface DeliveryStaffService {

    int MAX_PAGE_SIZE = 100;

    DeliveryStaffResponse createStaff(DeliveryStaffRequest request);

    /** Lists staff by name; {@code available} null means all staff. */
    PagedResponse<DeliveryStaffResponse> listStaff(Boolean available, int page, int size);

    /** Orders assigned to a courier (current and past), newest first. */
    PagedResponse<FulfilmentResponse> listStaffOrders(UUID staffId, int page, int size);
}
