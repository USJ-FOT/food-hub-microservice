package com.foodhub.fulfilment.mapper;

import com.foodhub.fulfilment.dto.DeliveryStaffResponse;
import com.foodhub.fulfilment.dto.FulfilmentResponse;
import com.foodhub.fulfilment.entity.DeliveryStaff;
import com.foodhub.fulfilment.entity.Fulfilment;
import org.springframework.stereotype.Component;

@Component
public class FulfilmentMapper {

    public FulfilmentResponse toResponse(Fulfilment fulfilment) {
        FulfilmentResponse response = new FulfilmentResponse();
        response.setId(fulfilment.getId());
        response.setOrderId(fulfilment.getOrderId());
        response.setType(fulfilment.getType());
        response.setStatus(fulfilment.getStatus());
        response.setDeliveryAddress(fulfilment.getDeliveryAddress());
        DeliveryStaff staff = fulfilment.getAssignedStaff();
        if (staff != null) {
            response.setAssignedStaffId(staff.getId());
            response.setAssignedStaffName(staff.getName());
        }
        response.setCreatedAt(fulfilment.getCreatedAt());
        response.setUpdatedAt(fulfilment.getUpdatedAt());
        return response;
    }

    public DeliveryStaffResponse toResponse(DeliveryStaff staff) {
        return new DeliveryStaffResponse(
                staff.getId(), staff.getName(), staff.getPhone(), staff.isAvailable(), staff.getCreatedAt());
    }
}
