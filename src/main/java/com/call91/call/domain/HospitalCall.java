package com.call91.call.domain;

import com.call91.dispatch.domain.Dispatch;
import com.call91.global.common.BaseTimeEntity;
import com.call91.hospital.domain.Hospital;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
    name = "hospital_call",
    uniqueConstraints = @UniqueConstraint(columnNames = {"dispatch_id", "hospital_id"})
)
public class HospitalCall extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dispatch_id", nullable = false)
    private Dispatch dispatch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hospital_id", nullable = false)
    private Hospital hospital;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private HospitalCallStatus status;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private CallCaller caller;

    @Column(name = "sequence_no", nullable = false)
    private Integer sequenceNo;

    @Column(name = "distance_km")
    private Double distanceKm;

    @Column(name = "eta_min")
    private Integer etaMin;

    @Column(name = "called_at")
    private LocalDateTime calledAt;

    @Column(name = "responded_at")
    private LocalDateTime respondedAt;

    @Column(name = "connected_at")
    private LocalDateTime connectedAt;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    @Column(name = "wait_until")
    private LocalDateTime waitUntil;

    @Column(columnDefinition = "TEXT")
    private String transcript;

    @Column(name = "recording_url", length = 500)
    private String recordingUrl;

    @Column(columnDefinition = "TEXT")
    private String acceptor;

    @Column(name = "spoken_script", columnDefinition = "TEXT")
    private String spokenScript;

    // 병원·담당의 결정 링크 토큰 (추측 불가). 호출을 만들 때 정해져 바뀌지 않는다
    @Column(name = "decision_token", nullable = false, updatable = false, columnDefinition = "TEXT")
    private String decisionToken = java.util.UUID.randomUUID().toString();

    @Column(name = "conveyed_info", columnDefinition = "TEXT")
    private String conveyedInfo;

    // 동시 갱신 감지 (콜백·선택·시간 초과가 겹치면 나중 쪽이 실패하고 다시 읽는다)
    // long(기본형)이어야 Spring Data가 새 엔티티를 id로 판단한다. Long이면 지연 프록시의 null 버전을 '새 것'으로 보고 delete를 건너뛴다
    @Version
    private long version;

    protected HospitalCall() {
    }

    public HospitalCall(Dispatch dispatch, Hospital hospital, Integer sequenceNo,
                       Double distanceKm, Integer etaMin, String conveyedInfo) {
        this.dispatch = dispatch;
        this.hospital = hospital;
        this.sequenceNo = sequenceNo;
        this.distanceKm = distanceKm;
        this.etaMin = etaMin;
        this.conveyedInfo = conveyedInfo;
        this.status = HospitalCallStatus.QUEUED;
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

    public HospitalCallStatus getStatus() {
        return status;
    }

    public CallCaller getCaller() {
        return caller;
    }

    public Integer getSequenceNo() {
        return sequenceNo;
    }

    public Double getDistanceKm() {
        return distanceKm;
    }

    public Integer getEtaMin() {
        return etaMin;
    }

    public LocalDateTime getCalledAt() {
        return calledAt;
    }

    public LocalDateTime getRespondedAt() {
        return respondedAt;
    }

    public LocalDateTime getConnectedAt() {
        return connectedAt;
    }

    public LocalDateTime getEndedAt() {
        return endedAt;
    }

    public LocalDateTime getWaitUntil() {
        return waitUntil;
    }

    public String getTranscript() {
        return transcript;
    }

    public String getRecordingUrl() {
        return recordingUrl;
    }

    public String getConveyedInfo() {
        return conveyedInfo;
    }

    public void startDialing(CallCaller caller) {
        this.status = HospitalCallStatus.DIALING;
        this.caller = caller;
        this.calledAt = LocalDateTime.now();
    }

    public void accept() {
        this.status = HospitalCallStatus.ACCEPTED;
        this.respondedAt = LocalDateTime.now();
    }

    public void reject() {
        this.status = HospitalCallStatus.REJECTED;
        this.respondedAt = LocalDateTime.now();
    }

    public void doctorChecking(LocalDateTime waitUntil) {
        this.status = HospitalCallStatus.DOCTOR_CHECKING;
        this.respondedAt = LocalDateTime.now();
        this.waitUntil = waitUntil;
    }

    // 수락 같은 말을 AI가 "네/아니요"로 다시 묻는 중. 아직 응답 전이므로 respondedAt은 두지 않는다
    public void confirming(LocalDateTime waitUntil) {
        this.status = HospitalCallStatus.CONFIRMING;
        this.waitUntil = waitUntil;
    }

    public void noAnswer() {
        this.status = HospitalCallStatus.NO_ANSWER;
        this.respondedAt = LocalDateTime.now();
    }

    public void cancel() {
        this.status = HospitalCallStatus.CANCELLED;
    }

    public void select() {
        this.status = HospitalCallStatus.SELECTED;
    }

    public void recordDirectCall() {
        this.connectedAt = LocalDateTime.now();
    }

    public void endDirectCall() {
        this.endedAt = LocalDateTime.now();
    }

    // 비어 있는 값은 이전 값을 둔다 (콜백이 여러 번 오므로)
    public void updateCallResult(String transcript, String recordingUrl, String acceptor, String spokenScript) {
        if (transcript != null) this.transcript = transcript;
        if (recordingUrl != null) this.recordingUrl = recordingUrl;
        if (acceptor != null) this.acceptor = acceptor;
        if (spokenScript != null) this.spokenScript = spokenScript;
    }

    public String getAcceptor() {
        return acceptor;
    }

    public String getDecisionToken() {
        return decisionToken;
    }

    public String getSpokenScript() {
        return spokenScript;
    }
}
