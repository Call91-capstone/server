package com.call91.hospital.dto;

import java.util.List;

public record HospitalResponse(
        Long id,
        String name,
        String address,
        Double lat,
        Double lng,
        String phone,
        Boolean active,
        List<String> facilities
) {
}
