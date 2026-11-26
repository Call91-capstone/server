package com.call91.dispatch.dto;

public record LocationResponse(
        Double lat,
        Double lng,
        Double remainingKm,
        Integer etaSec
) {
}
