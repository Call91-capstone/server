package com.call91.notification.domain;

import com.call91.call.domain.HospitalCall;
import com.call91.global.common.BaseTimeEntity;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "summary_message")
public class SummaryMessage extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hospital_call_id", nullable = false)
    private HospitalCall hospitalCall;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(name = "send_status", nullable = false, length = 20)
    private SendStatus sendStatus;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    protected SummaryMessage() {
    }

    public SummaryMessage(HospitalCall hospitalCall, String body) {
        this.hospitalCall = hospitalCall;
        this.body = body;
        this.sendStatus = SendStatus.SENT;
        this.sentAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public HospitalCall getHospitalCall() {
        return hospitalCall;
    }

    public String getBody() {
        return body;
    }

    public SendStatus getSendStatus() {
        return sendStatus;
    }

    public LocalDateTime getSentAt() {
        return sentAt;
    }

    public void markAsFailed() {
        this.sendStatus = SendStatus.FAILED;
    }
}
