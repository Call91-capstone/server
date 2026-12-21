package com.call91.patient.domain;

import com.call91.dispatch.domain.Dispatch;
import com.call91.global.common.BaseTimeEntity;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "patient_record")
public class PatientRecord extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore // GET /patient가 엔티티를 그대로 내보내므로, 트랜잭션 밖에서 지연 프록시를 읽어 500 나는 것 방지
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dispatch_id", nullable = false, unique = true)
    private Dispatch dispatch;

    private Integer age;

    @Column(length = 10)
    private String sex;

    @Column(name = "chief_complaint", length = 500)
    private String chiefComplaint;

    @Column(length = 100)
    private String consciousness;

    @JdbcTypeCode(SqlTypes.JSON) // String을 jsonb 컬럼에 넣으려면 필요 (없으면 varchar로 보내 PostgreSQL이 거부)
    @Column(name = "vital_signs", columnDefinition = "jsonb")
    private String vitalSigns;

    @Column(name = "cpr_in_progress")
    private Boolean cprInProgress;

    @Column(length = 500)
    private String medications;

    @Column(name = "surgery_history", length = 500)
    private String surgeryHistory;

    @Column(name = "onset_at")
    private LocalDateTime onsetAt;

    @Column(name = "raw_transcript", columnDefinition = "TEXT")
    private String rawTranscript;

    @JdbcTypeCode(SqlTypes.JSON) // String을 jsonb 컬럼에 넣으려면 필요 (없으면 varchar로 보내 PostgreSQL이 거부)
    @Column(name = "ai_extracted", columnDefinition = "jsonb")
    private String aiExtracted;

    @JdbcTypeCode(SqlTypes.JSON) // String을 jsonb 컬럼에 넣으려면 필요 (없으면 varchar로 보내 PostgreSQL이 거부)
    @Column(name = "missing_items", columnDefinition = "jsonb")
    private String missingItems;

    @Column(nullable = false)
    private Boolean confirmed = false;

    protected PatientRecord() {
    }

    public PatientRecord(Dispatch dispatch) {
        this.dispatch = dispatch;
        this.confirmed = false;
    }

    public Long getId() {
        return id;
    }

    public Dispatch getDispatch() {
        return dispatch;
    }

    public Integer getAge() {
        return age;
    }

    public String getSex() {
        return sex;
    }

    public String getChiefComplaint() {
        return chiefComplaint;
    }

    public String getConsciousness() {
        return consciousness;
    }

    public String getVitalSigns() {
        return vitalSigns;
    }

    public Boolean getCprInProgress() {
        return cprInProgress;
    }

    public String getMedications() {
        return medications;
    }

    public String getSurgeryHistory() {
        return surgeryHistory;
    }

    public LocalDateTime getOnsetAt() {
        return onsetAt;
    }

    public String getRawTranscript() {
        return rawTranscript;
    }

    public String getAiExtracted() {
        return aiExtracted;
    }

    public String getMissingItems() {
        return missingItems;
    }

    public Boolean isConfirmed() {
        return confirmed;
    }

    public void updateFromAiExtraction(String rawTranscript, String aiExtracted, String missingItems) {
        this.rawTranscript = rawTranscript;
        this.aiExtracted = aiExtracted;
        this.missingItems = missingItems;
    }

    public void updatePatientInfo(Integer age, String sex, String chiefComplaint, String consciousness,
                                   String vitalSigns, Boolean cprInProgress, String medications,
                                   String surgeryHistory, LocalDateTime onsetAt) {
        this.age = age;
        this.sex = sex;
        this.chiefComplaint = chiefComplaint;
        this.consciousness = consciousness;
        this.vitalSigns = vitalSigns;
        this.cprInProgress = cprInProgress;
        this.medications = medications;
        this.surgeryHistory = surgeryHistory;
        this.onsetAt = onsetAt;
    }

    public void confirm() {
        this.confirmed = true;
    }
}
