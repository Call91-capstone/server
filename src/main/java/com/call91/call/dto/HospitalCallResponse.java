package com.call91.call.dto;

import com.call91.call.domain.CallCaller;
import com.call91.call.domain.HospitalCallStatus;

import java.time.LocalDateTime;

public record HospitalCallResponse(
        Long id,
        Long dispatchId,
        Long hospitalId,
        String hospitalName,
        HospitalCallStatus status,
        CallCaller caller,
        Integer sequenceNo,
        Double distanceKm,
        Integer etaMin,
        LocalDateTime calledAt,
        LocalDateTime respondedAt,
        LocalDateTime waitUntil
) {
}
