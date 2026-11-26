package com.call91.ai.dto;

public record CallResultCallback(
        Long callId,
        String result,  // ACCEPTED, REJECTED, DOCTOR_CHECKING, NO_ANSWER
        String transcript,
        String recordingUrl
) {
}
