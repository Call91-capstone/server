package com.call91.hospital.domain;

import com.call91.global.common.BaseTimeEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "hospital_staff")
public class HospitalStaff extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hospital_id", nullable = false)
    private Hospital hospital;

    @Column(nullable = false, length = 100)
    private String name;

    protected HospitalStaff() {
    }

    public HospitalStaff(Hospital hospital, String name) {
        this.hospital = hospital;
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public Hospital getHospital() {
        return hospital;
    }

    public String getName() {
        return name;
    }

    public void updateName(String name) {
        this.name = name;
    }
}
