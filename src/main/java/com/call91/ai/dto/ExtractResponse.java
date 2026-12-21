package com.call91.ai.dto;

import java.util.List;
import java.util.Map;

public record ExtractResponse(
        Integer ktasLevel,
        String category,
        List<String> warnings,
        Map<String, Object> items,
        List<String> missing,
        List<String> questions,  // 빠진 항목 되묻기 문장
        String transcript        // /extract/audio일 때만: AI가 알아들은 글자
) {
}
