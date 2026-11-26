package com.call91.dispatch.dto;

import jakarta.validation.constraints.NotNull;

public record CreateDispatchRequest(
        @NotNull Long teamId,
        @NotNull Long paramedicId,
        @NotNull Double originLat,
        @NotNull Double originLng
) {
}
