package com.call91.dispatch.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record CreateDispatchRequest(
        @NotNull Long teamId,
        @NotNull Long paramedicId,
        @NotNull
        @DecimalMin(value = "-90.0", message = "위도는 -90.0 이상이어야 합니다")
        @DecimalMax(value = "90.0", message = "위도는 90.0 이하여야 합니다")
        Double originLat,
        @NotNull
        @DecimalMin(value = "-180.0", message = "경도는 -180.0 이상이어야 합니다")
        @DecimalMax(value = "180.0", message = "경도는 180.0 이하여야 합니다")
        Double originLng
) {
}
