package com.call91.patient.dto;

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
        LocalDateTime onsetAt
) {
}
