package com.call91.call.dto;

import jakarta.validation.constraints.NotNull;

public record SelectHospitalRequest(
        @NotNull Long hospitalCallId
) {
}
