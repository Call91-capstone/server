package com.call91.ai.dto;

public record CallResultCallback(
        Long callId,
        String result,  // ACCEPTED, REJECTED, DOCTOR_CHECKING, CONFIRMING, NO_ANSWER
        String transcript,
        String recordingUrl,
        String acceptor,     // 수락 뒤 간호사가 말한 이름·직책 (들은 그대로). 두 번째 ACCEPTED 콜백에만 온다
        String spokenScript  // AI가 그 병원에 실제로 읽어 준 대본. 모든 콜백에 온다
) {
}
