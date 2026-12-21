package com.call91.notification.service;

import com.call91.call.domain.HospitalCall;
import com.call91.call.repository.HospitalCallRepository;
import com.call91.global.error.BusinessException;
import com.call91.global.error.ErrorCode;
import com.call91.notification.RealtimePublisher;
import com.call91.notification.domain.SummaryMessage;
import com.call91.notification.repository.SummaryMessageRepository;
import com.call91.patient.domain.PatientRecord;
import com.call91.patient.repository.PatientRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 환자 요약 문자 서비스
 * - 통화 후 환자 정보 요약 생성
 * - 시연: 병원 앱 푸시로 대체
 */
@Service
@Transactional
public class SummaryMessageService {

    private static final Logger log = LoggerFactory.getLogger(SummaryMessageService.class);

    private final HospitalCallRepository hospitalCallRepository;
    private final PatientRecordRepository patientRecordRepository;
    private final SummaryMessageRepository summaryMessageRepository;
    private final RealtimePublisher realtimePublisher;

    public SummaryMessageService(HospitalCallRepository hospitalCallRepository,
                                PatientRecordRepository patientRecordRepository,
                                SummaryMessageRepository summaryMessageRepository,
                                RealtimePublisher realtimePublisher) {
        this.hospitalCallRepository = hospitalCallRepository;
        this.patientRecordRepository = patientRecordRepository;
        this.summaryMessageRepository = summaryMessageRepository;
        this.realtimePublisher = realtimePublisher;
    }

    /**
     * 환자 요약 문자 전송
     * - 시연: 병원 앱 푸시로 대체
     *
     * @param hospitalCallId 병원 호출 ID
     */
    public void sendSummary(Long hospitalCallId) {
        // HospitalCall 조회
        HospitalCall hospitalCall = hospitalCallRepository.findById(hospitalCallId)
                .orElseThrow(() -> new BusinessException(ErrorCode.HOSPITAL_CALL_NOT_FOUND));

        // PatientRecord 조회
        PatientRecord patientRecord = patientRecordRepository.findByDispatchId(
                hospitalCall.getDispatch().getId()
        ).orElseThrow(() -> new BusinessException(ErrorCode.ENTITY_NOT_FOUND,
                "환자 정보가 없습니다."));

        // 요약 메시지 생성
        String summaryBody = createSummaryBody(patientRecord, hospitalCall);

        // SummaryMessage 엔티티 생성
        SummaryMessage summaryMessage = new SummaryMessage(hospitalCall, summaryBody);
        summaryMessage = summaryMessageRepository.save(summaryMessage);

        // 시연: 병원 앱 푸시로 전송
        try {
            String destination = "/topic/hospitals/" + hospitalCall.getHospital().getId();
            realtimePublisher.publish(destination, summaryMessage);

            log.info("Summary message sent: hospitalCallId={}, hospitalId={}",
                    hospitalCallId, hospitalCall.getHospital().getId());
        } catch (Exception e) {
            log.error("Failed to send summary message: hospitalCallId={}, error={}",
                    hospitalCallId, e.getMessage());
            summaryMessage.markAsFailed();
        }
    }

    /**
     * 환자 요약 메시지 본문 생성
     *
     * @param patient 환자 정보
     * @param hospitalCall 병원 호출
     * @return 요약 메시지
     */
    private String createSummaryBody(PatientRecord patient, HospitalCall hospitalCall) {
        StringBuilder summary = new StringBuilder();

        summary.append("[응급 환자 요약]\n\n");

        summary.append("KTAS: ").append(hospitalCall.getDispatch().getKtasLevel()).append("단계\n");
        summary.append("응급 분류: ").append(hospitalCall.getDispatch().getEmergencyCategory()).append("\n\n");

        summary.append("나이/성별: ").append(patient.getAge()).append("세 / ")
                .append(patient.getSex()).append("\n");

        summary.append("주 호소: ").append(patient.getChiefComplaint()).append("\n");

        if (patient.getConsciousness() != null) {
            summary.append("의식 상태: ").append(patient.getConsciousness()).append("\n");
        }

        if (patient.getVitalSigns() != null) {
            summary.append("활력 징후: ").append(patient.getVitalSigns()).append("\n");
        }

        if (patient.getCprInProgress() != null && patient.getCprInProgress()) {
            summary.append("⚠️ CPR 진행 중\n");
        }

        if (patient.getMedications() != null && !patient.getMedications().isBlank()) {
            summary.append("복용약: ").append(patient.getMedications()).append("\n");
        }

        if (patient.getSurgeryHistory() != null && !patient.getSurgeryHistory().isBlank()) {
            summary.append("수술력: ").append(patient.getSurgeryHistory()).append("\n");
        }

        summary.append("\n예상 도착: 약 ").append(hospitalCall.getEtaMin()).append("분 후\n");
        summary.append("거리: 약 ").append(String.format("%.1f", hospitalCall.getDistanceKm()))
                .append("km");

        return summary.toString();
    }
}
