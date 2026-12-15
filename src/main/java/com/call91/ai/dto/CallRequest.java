package com.call91.ai.dto;

import java.util.Map;

public record CallRequest(
        Long callId,
        String hospitalPhone,
        Map<String, Object> script,
        Integer etaMin  // 병원 도착 예상 시간(분). AI가 대본 끝에 "도착까지 약 N분"으로 말한다 (null이면 빠짐)
) {
}
