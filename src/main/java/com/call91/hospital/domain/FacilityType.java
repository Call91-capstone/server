package com.call91.hospital.domain;

public enum FacilityType {
    ICU("중환자실"),
    CEREBROVASCULAR("뇌혈관센터"),
    CARDIAC("심장센터"),
    TRAUMA("외상센터"),
    POISON("중독센터"),
    BURN("화상센터"),
    NEONATAL("신생아중환자실"),
    PSYCHIATRIC("정신과"),
    EMERGENCY_ROOM("응급실");

    private final String description;

    FacilityType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
