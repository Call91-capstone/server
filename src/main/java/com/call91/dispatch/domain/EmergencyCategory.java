package com.call91.dispatch.domain;

public enum EmergencyCategory {
    CARDIAC_ARREST("심정지"),
    SEVERE_TRAUMA("중증외상"),
    MI("급성심근경색"),
    STROKE("뇌졸중"),
    OTHER("기타");

    private final String description;

    EmergencyCategory(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
