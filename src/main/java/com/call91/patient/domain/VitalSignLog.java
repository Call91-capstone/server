package com.call91.patient.domain;

import com.call91.dispatch.domain.Dispatch;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * 이송 중 다시 말한 활력징후 한 번 (추가만, 수정 메서드 없음)
 */
@Entity
@Table(name = "vital_sign_log")
public class VitalSignLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dispatch_id", nullable = false)
    private Dispatch dispatch;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private String vitals;

    @Column(columnDefinition = "TEXT")
    private String transcript;

    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt;

    protected VitalSignLog() {
    }

    public VitalSignLog(Dispatch dispatch, String vitals, String transcript) {
        this.dispatch = dispatch;
        this.vitals = vitals;
        this.transcript = transcript;
        this.recordedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getVitals() {
        return vitals;
    }

    public String getTranscript() {
        return transcript;
    }

    public LocalDateTime getRecordedAt() {
        return recordedAt;
    }
}
