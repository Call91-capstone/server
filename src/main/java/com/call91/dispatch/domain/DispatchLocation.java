package com.call91.dispatch.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "dispatch_location")
public class DispatchLocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dispatch_id", nullable = false)
    private Dispatch dispatch;

    @Column(nullable = false)
    private Double lat;

    @Column(nullable = false)
    private Double lng;

    @Column(name = "remaining_km")
    private Double remainingKm;

    @Column(name = "eta_sec")
    private Integer etaSec;

    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt;

    protected DispatchLocation() {
    }

    public DispatchLocation(Dispatch dispatch, Double lat, Double lng, Double remainingKm, Integer etaSec) {
        this.dispatch = dispatch;
        this.lat = lat;
        this.lng = lng;
        this.remainingKm = remainingKm;
        this.etaSec = etaSec;
        this.recordedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Dispatch getDispatch() {
        return dispatch;
    }

    public Double getLat() {
        return lat;
    }

    public Double getLng() {
        return lng;
    }

    public Double getRemainingKm() {
        return remainingKm;
    }

    public Integer getEtaSec() {
        return etaSec;
    }

    public LocalDateTime getRecordedAt() {
        return recordedAt;
    }
}
