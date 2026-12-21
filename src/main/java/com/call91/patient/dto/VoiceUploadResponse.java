package com.call91.patient.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;

public record VoiceUploadResponse(
        @Schema(nullable = true, description = "대원이 \"KTAS 2\"처럼 직접 말했을 때만 숫자, 아니면 null (대원이 PUT /patient로 고른다)")
        Integer ktasLevel,
        String category,
        Map<String, Object> items,
        List<String> missing,
        List<String> warnings,
        List<String> questions,
        String transcript  // 확인 화면의 "이렇게 알아들었습니다"
) {
}
