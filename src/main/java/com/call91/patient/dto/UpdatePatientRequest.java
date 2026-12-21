package com.call91.patient.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDateTime;
import java.util.Map;

public record UpdatePatientRequest(
        Integer age,
        String sex,
        String chiefComplaint,
        String consciousness,
        Map<String, Object> vitalSigns,
        Boolean cprInProgress,
        String medications,
        String surgeryHistory,
        LocalDateTime onsetAt,
        // 대원이 고른 KTAS (1~5). 없으면 지금 값 유지 (AI는 대원이 직접 말했을 때만 준다)
        @Min(1) @Max(5) Integer ktasLevel
) {
}
