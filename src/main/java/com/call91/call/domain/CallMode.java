package com.call91.call.domain;

public enum CallMode {
    PARALLEL("병렬 호출"),
    SEQUENTIAL("순차 호출");

    private final String description;

    CallMode(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
