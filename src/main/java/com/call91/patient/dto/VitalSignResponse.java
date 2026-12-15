package com.call91.patient.dto;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 활력징후 한 번. vitals 키는 AI items와 같다 (bloodPressure, pulse, spo2, respiratoryRate, temperature, oxygen, consciousness, gcs).
 * 말하지 않은 항목은 없다. NEWS2 점수는 앱이 계산한다
 */
public record VitalSignResponse(
        Long id,
        LocalDateTime recordedAt,
        Map<String, Object> vitals,
        String transcript
) {
}
