package com.call91.notification.domain;

public enum SendStatus {
    SENT("전송 완료"),
    FAILED("전송 실패");

    private final String description;

    SendStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
