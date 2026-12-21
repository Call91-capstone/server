package com.call91.call.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 병원이 대시보드에서 누른 응답 (TOSS 26-2). result: ACCEPTED | DOCTOR_CHECKING | REJECTED
public record HospitalScreenResponseRequest(
        @NotBlank String result,
        @Size(max = 100) String acceptor
) {
}
