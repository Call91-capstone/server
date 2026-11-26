package com.call91.hospital.domain;

import com.call91.global.common.BaseTimeEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "hospital")
public class Hospital extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(nullable = false, length = 500)
    private String address;

    @Column(nullable = false)
    private Double lat;

    @Column(nullable = false)
    private Double lng;

    @Column(length = 20)
    private String phone;

    @Column(nullable = false)
    private Boolean active = true;

    protected Hospital() {
    }

    public Hospital(String name, String address, Double lat, Double lng, String phone) {
        this.name = name;
        this.address = address;
        this.lat = lat;
        this.lng = lng;
        this.phone = phone;
        this.active = true;
    }

    public Long getId() {
        return id;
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

    public Boolean isActive() {
        return active;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    public void updatePhone(String phone) {
        this.phone = phone;
    }

    public void updateLocation(Double lat, Double lng) {
        this.lat = lat;
        this.lng = lng;
    }
}
