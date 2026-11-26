package com.call91.dispatch.domain;

public enum DispatchCallMode {
    AI("AI 자동 호출"),
    DIRECT("대원 직접 전화");

    private final String description;

    DispatchCallMode(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
