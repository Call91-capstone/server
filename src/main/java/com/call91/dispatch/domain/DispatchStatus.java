package com.call91.dispatch.domain;

public enum DispatchStatus {
    VOICE("음성 분석 중"),
    CALLING("병원 호출 중"),
    SELECTED("병원 선택 완료"),
    TRANSPORTING("이송 중"),
    CLOSED("출동 종료"),
    CANCELLED("출동 취소");

    private final String description;

    DispatchStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
