package com.call91.call.domain;

public enum CallEventReason {
    SCHEDULED("스케줄러에 의한 호출"),
    AI_RESULT("AI 호출 결과"),
    TIMEOUT("대기 시간 초과"),
    DIRECT_CALL("대원 직접 전화"),
    PARAMEDIC_RESULT("대원이 결과 기록"),
    SELECT_OTHER("다른 병원 선택"),
    HOSPITAL_SELECTED("병원 선택"),
    AI_CALL_FAILED("AI 발신 요청 실패"),
    HOSPITAL_SCREEN("병원 화면 응답"),
    DOCTOR_LINK("담당의 링크 결정"),
    USER_CANCEL("사용자 취소");

    private final String description;

    CallEventReason(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
