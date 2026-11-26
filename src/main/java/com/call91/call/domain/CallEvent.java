package com.call91.call.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "call_event")
public class CallEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hospital_call_id", nullable = false)
    private HospitalCall hospitalCall;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 30)
    private HospitalCallStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 30)
    private HospitalCallStatus toStatus;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private CallEventReason reason;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    protected CallEvent() {
    }

    public CallEvent(HospitalCall hospitalCall, HospitalCallStatus fromStatus,
                    HospitalCallStatus toStatus, CallEventReason reason) {
        this.hospitalCall = hospitalCall;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.reason = reason;
        this.occurredAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public HospitalCall getHospitalCall() {
        return hospitalCall;
    }

    public HospitalCallStatus getFromStatus() {
        return fromStatus;
    }

    public HospitalCallStatus getToStatus() {
        return toStatus;
    }

    public CallEventReason getReason() {
        return reason;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }
}
