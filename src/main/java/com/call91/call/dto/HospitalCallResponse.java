package com.call91.call.dto;

import com.call91.call.domain.CallCaller;
import com.call91.call.domain.HospitalCallStatus;

import java.time.LocalDateTime;

public record HospitalCallResponse(
        Long id,
        Long dispatchId,
        Long hospitalId,
        String hospitalName,
        String hospitalPhone, // 앱 "직접 전화" 버튼이 거는 번호
        HospitalCallStatus status,
        CallCaller caller,
        Integer sequenceNo,
        Double distanceKm,
        Integer etaMin,
        LocalDateTime calledAt,
        LocalDateTime respondedAt,
        LocalDateTime waitUntil,
        String acceptor // 수락한 사람이 말한 이름·직책 (음성 인식 그대로, 없으면 null)
) {
}
