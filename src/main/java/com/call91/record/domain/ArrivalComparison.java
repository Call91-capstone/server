package com.call91.record.domain;

import com.call91.dispatch.domain.Dispatch;
import com.call91.global.common.BaseTimeEntity;
import com.call91.hospital.domain.Hospital;
import com.call91.hospital.domain.HospitalStaff;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "arrival_comparison")
public class ArrivalComparison extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dispatch_id", nullable = false, unique = true)
    private Dispatch dispatch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hospital_id", nullable = false)
    private Hospital hospital;

    @Column(name = "actual_ktas_level")
    private Integer actualKtasLevel;

    @Column(name = "actual_condition", columnDefinition = "TEXT")
    private String actualCondition;

    @Column(nullable = false)
    private Boolean mismatch = false;

    @Column(columnDefinition = "TEXT")
    private String note;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recorded_by", nullable = false)
    private HospitalStaff recordedBy;

    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt;

    protected ArrivalComparison() {
    }

    public ArrivalComparison(Dispatch dispatch, Hospital hospital, Integer actualKtasLevel,
                            String actualCondition, Boolean mismatch, String note,
                            HospitalStaff recordedBy) {
        this.dispatch = dispatch;
        this.hospital = hospital;
        this.actualKtasLevel = actualKtasLevel;
        this.actualCondition = actualCondition;
        this.mismatch = mismatch;
        this.note = note;
        this.recordedBy = recordedBy;
        this.recordedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Dispatch getDispatch() {
        return dispatch;
    }

    public Hospital getHospital() {
        return hospital;
    }

    public Integer getActualKtasLevel() {
        return actualKtasLevel;
    }

    public String getActualCondition() {
        return actualCondition;
    }

    public Boolean isMismatch() {
        return mismatch;
    }

    public String getNote() {
        return note;
    }

    public HospitalStaff getRecordedBy() {
        return recordedBy;
    }

    public LocalDateTime getRecordedAt() {
        return recordedAt;
    }

    public void update(Integer actualKtasLevel, String actualCondition, Boolean mismatch, String note) {
        this.actualKtasLevel = actualKtasLevel;
        this.actualCondition = actualCondition;
        this.mismatch = mismatch;
        this.note = note;
    }
}
