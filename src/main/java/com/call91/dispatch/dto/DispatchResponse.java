package com.call91.dispatch.dto;

import com.call91.dispatch.domain.DispatchStatus;

import java.time.LocalDateTime;

public record DispatchResponse(
        Long id,
        Long teamId,
        Long paramedicId,
        Integer ktasLevel,
        String emergencyCategory,
        DispatchStatus status,
        Double originLat,
        Double originLng,
        Long selectedHospitalId,
        LocalDateTime startedAt
) {
}
