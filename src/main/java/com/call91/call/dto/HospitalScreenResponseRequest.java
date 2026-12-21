package com.call91.call.dto;

import jakarta.validation.constraints.NotBlank;

// 병원이 대시보드에서 누른 응답 (TOSS 26-2). result: ACCEPTED | DOCTOR_CHECKING | REJECTED
public record HospitalScreenResponseRequest(
        @NotBlank String result,
        String acceptor
) {
}
