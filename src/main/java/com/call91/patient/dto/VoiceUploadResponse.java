package com.call91.patient.dto;

import java.util.List;
import java.util.Map;

public record VoiceUploadResponse(
        Integer ktasLevel,
        String category,
        Map<String, Object> items,
        List<String> missing,
        List<String> warnings,
        List<String> questions,
        String transcript  // 확인 화면의 "이렇게 알아들었습니다"
) {
}
