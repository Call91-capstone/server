package com.call91.call.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 담당의 링크 결정 (TOSS 30-2). decision: ACCEPTED | REJECTED
public record DoctorDecisionRequest(
        @NotBlank String decision,
        @NotBlank @Size(max = 100) String name
) {
}
