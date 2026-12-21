package com.call91.hospital.domain;

import com.call91.global.common.BaseTimeEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "hospital_facility")
public class HospitalFacility extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hospital_id", nullable = false)
    private Hospital hospital;

    @Enumerated(EnumType.STRING)
    @Column(name = "facility_type", nullable = false, length = 50)
    private FacilityType facilityType;

    protected HospitalFacility() {
    }

    public HospitalFacility(Hospital hospital, FacilityType facilityType) {
        this.hospital = hospital;
        this.facilityType = facilityType;
    }

    public Long getId() {
        return id;
    }

    public Hospital getHospital() {
        return hospital;
    }

    public FacilityType getFacilityType() {
        return facilityType;
    }
}
