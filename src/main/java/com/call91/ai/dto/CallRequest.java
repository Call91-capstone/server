package com.call91.ai.dto;

import java.util.Map;

public record CallRequest(
        Long callId,
        String hospitalPhone,
        Map<String, Object> script
) {
}
