package com.call91.patient.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record PatientInfoResponse(
        Long id,
        Long dispatchId,
        Integer age,
        String sex,
        String chiefComplaint,
        String consciousness,
        Map<String, Object> vitalSigns,
        Boolean cprInProgress,
        String medications,
        String surgeryHistory,
        LocalDateTime onsetAt,
        List<String> missingItems,
        Boolean confirmed
) {
}
