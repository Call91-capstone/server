package com.call91.call.domain;

public enum HospitalCallStatus {
    QUEUED("대기 중"),
    DIALING("발신 중"),
    ACCEPTED("수락"),
    REJECTED("거절"),
    DOCTOR_CHECKING("의사 확인 중"),
    CONFIRMING("수락 확인 중"),
    NO_ANSWER("무응답"),
    CANCELLED("취소됨"),
    SELECTED("선택됨");

    private final String description;

    HospitalCallStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
