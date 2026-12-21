package com.call91.dispatch.domain;

import com.call91.global.common.BaseTimeEntity;
import com.call91.hospital.domain.Hospital;
import com.call91.paramedic.domain.Paramedic;
import com.call91.team.domain.Team;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "dispatch")
public class Dispatch extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "paramedic_id", nullable = false)
    private Paramedic paramedic;

    @Column(name = "ktas_level")
    private Integer ktasLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "emergency_category", length = 30)
    private EmergencyCategory emergencyCategory;

    @Enumerated(EnumType.STRING)
    @Column(name = "call_mode", length = 20)
    private DispatchCallMode callMode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DispatchStatus status;

    @Column(name = "origin_lat", nullable = false)
    private Double originLat;

    @Column(name = "origin_lng", nullable = false)
    private Double originLng;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "selected_hospital_id")
    private Hospital selectedHospital;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    protected Dispatch() {
    }

    public Dispatch(Team team, Paramedic paramedic, Double originLat, Double originLng) {
        this.team = team;
        this.paramedic = paramedic;
        this.originLat = originLat;
        this.originLng = originLng;
        this.status = DispatchStatus.VOICE;
        this.startedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Team getTeam() {
        return team;
    }

    public Paramedic getParamedic() {
        return paramedic;
    }

    public Integer getKtasLevel() {
        return ktasLevel;
    }

    public EmergencyCategory getEmergencyCategory() {
        return emergencyCategory;
    }

    public DispatchCallMode getCallMode() {
        return callMode;
    }

    public DispatchStatus getStatus() {
        return status;
    }

    public Double getOriginLat() {
        return originLat;
    }

    public Double getOriginLng() {
        return originLng;
    }

    public Hospital getSelectedHospital() {
        return selectedHospital;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public LocalDateTime getClosedAt() {
        return closedAt;
    }

    public void confirmPatientInfo(Integer ktasLevel, EmergencyCategory emergencyCategory) {
        this.ktasLevel = ktasLevel;
        this.emergencyCategory = emergencyCategory;
    }

    public void startCalling(DispatchCallMode callMode) {
        this.callMode = callMode;
        this.status = DispatchStatus.CALLING;
    }

    public void selectHospital(Hospital hospital) {
        this.selectedHospital = hospital;
        this.status = DispatchStatus.SELECTED;
    }

    public void startTransporting() {
        this.status = DispatchStatus.TRANSPORTING;
    }

    public void close() {
        this.status = DispatchStatus.CLOSED;
        this.closedAt = LocalDateTime.now();
    }

    public void cancel() {
        this.status = DispatchStatus.CANCELLED;
        this.closedAt = LocalDateTime.now();
    }
}
