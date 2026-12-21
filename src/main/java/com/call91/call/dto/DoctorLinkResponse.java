package com.call91.call.dto;

import com.call91.call.domain.HospitalCallStatus;

import java.time.LocalDateTime;

// 담당의 링크 화면 (TOSS 30-1)
public record DoctorLinkResponse(
        HospitalRequestResponse request,
        String requestedBy,          // 의사 확인을 누른 근무자 (결정 전 acceptor 칸 값)
        LocalDateTime requestedAt,   // 마지막으로 의사 확인 중이 된 시각
        LocalDateTime expiresAt,     // = waitUntil
        Decided decided              // 아직 결정 전이면 null
) {
    public record Decided(HospitalCallStatus decision, String name, LocalDateTime at) {
    }
}
