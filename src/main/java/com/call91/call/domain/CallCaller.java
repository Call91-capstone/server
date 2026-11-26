package com.call91.call.domain;

public enum CallCaller {
    AI("AI 자동 호출"),
    PARAMEDIC("대원 직접 전화");

    private final String description;

    CallCaller(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
