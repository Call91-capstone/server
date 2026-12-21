package com.call91.call.dto;

import jakarta.validation.constraints.NotBlank;

public record RecordCallResultRequest(
        @NotBlank String result  // ACCEPTED, REJECTED, DOCTOR_CHECKING
) {
}
