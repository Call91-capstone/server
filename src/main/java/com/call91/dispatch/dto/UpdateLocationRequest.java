package com.call91.dispatch.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateLocationRequest(
        @NotNull Double lat,
        @NotNull Double lng
) {
}
