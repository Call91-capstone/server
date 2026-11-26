package com.call91.patient.dto;

import java.util.List;
import java.util.Map;

public record VoiceUploadResponse(
        Integer ktasLevel,
        String category,
        Map<String, Object> items,
        List<String> missing,
        List<String> warnings
) {
}
