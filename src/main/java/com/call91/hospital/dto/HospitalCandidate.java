package com.call91.hospital.dto;

import com.call91.hospital.domain.Hospital;

/**
 * 병원 후보 DTO
 * 거리와 ETA 정보를 포함한 병원 후보
 */
public class HospitalCandidate {

    private final Hospital hospital;
    private final Long hospitalId;
    private final String name;
    private final String address;
    private final Double lat;
    private final Double lng;
    private final String phone;
    private final Double distanceKm;
    private final Integer etaMin;

    public HospitalCandidate(Hospital hospital, Double distanceKm, Integer etaMin) {
        this.hospital = hospital;
        this.hospitalId = hospital.getId();
        this.name = hospital.getName();
        this.address = hospital.getAddress();
        this.lat = hospital.getLat();
        this.lng = hospital.getLng();
        this.phone = hospital.getPhone();
        this.distanceKm = distanceKm;
        this.etaMin = etaMin;
    }

    public Hospital getHospital() {
        return hospital;
    }

    public Long getHospitalId() {
        return hospitalId;
    }

    public String getName() {
        return name;
    }

    public String getAddress() {
        return address;
    }

    public Double getLat() {
        return lat;
    }

    public Double getLng() {
        return lng;
    }

    public String getPhone() {
        return phone;
    }

    public Double getDistanceKm() {
        return distanceKm;
    }

    public Integer getEtaMin() {
        return etaMin;
    }
}
