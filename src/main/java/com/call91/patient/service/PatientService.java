package com.call91.patient.service;

import com.call91.ai.AiClient;
import com.call91.ai.dto.ExtractResponse;
import com.call91.dispatch.domain.Dispatch;
import com.call91.dispatch.domain.DispatchStatus;
import com.call91.dispatch.domain.EmergencyCategory;
import com.call91.dispatch.repository.DispatchRepository;
import com.call91.global.error.BusinessException;
import com.call91.global.error.ErrorCode;
import com.call91.patient.domain.PatientRecord;
import com.call91.patient.domain.VitalSignLog;
import com.call91.patient.dto.UpdatePatientRequest;
import com.call91.patient.dto.VitalSignResponse;
import com.call91.patient.dto.VoiceUploadResponse;
import com.call91.patient.repository.PatientRecordRepository;
import com.call91.patient.repository.VitalSignLogRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 환자 정보 처리 서비스
 * - 음성 → AI 추출 → PatientRecord 생성/업데이트
 * - 대원 확인/수정 반영
 */
@Service
@Transactional
public class PatientService {

    private static final Logger log = LoggerFactory.getLogger(PatientService.class);

    private final DispatchRepository dispatchRepository;
    private final PatientRecordRepository patientRecordRepository;
    private final AiClient aiClient;
    private final ObjectMapper objectMapper;
    private final VitalSignLogRepository vitalSignLogRepository;

    // AI items 중 활력징후 키 (이송 중 다시 말한 값만 시간순으로 남긴다)
    private static final List<String> VITAL_KEYS = List.of(
            "bloodPressure", "pulse", "spo2", "respiratoryRate", "temperature", "oxygen", "consciousness", "gcs");

    public PatientService(DispatchRepository dispatchRepository,
                         PatientRecordRepository patientRecordRepository,
                         AiClient aiClient,
                         ObjectMapper objectMapper,
                         VitalSignLogRepository vitalSignLogRepository) {
        this.dispatchRepository = dispatchRepository;
        this.patientRecordRepository = patientRecordRepository;
        this.aiClient = aiClient;
        this.objectMapper = objectMapper;
        this.vitalSignLogRepository = vitalSignLogRepository;
    }

    /**
     * 이송 중 다시 말한 활력징후 녹음 → AI 추출 → 활력징후만 한 줄 추가
     * - 녹음은 저장하지 않고 AI로만 넘긴다. 환자 정보(PatientRecord)·KTAS는 바꾸지 않는다
     */
    public VitalSignResponse recordVitalsFromAudio(Long dispatchId, byte[] audio) {
        Dispatch dispatch = dispatchRepository.findById(dispatchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISPATCH_NOT_FOUND));

        ExtractResponse aiResponse = aiClient.extractFromAudio(audio).block();
        Map<String, Object> vitals = new LinkedHashMap<>();
        if (aiResponse != null && aiResponse.items() != null) {
            for (String key : VITAL_KEYS) {
                Object value = aiResponse.items().get(key);
                if (value != null) {
                    vitals.put(key, value);
                }
            }
        }
        if (vitals.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "활력징후를 알아듣지 못했습니다. 다시 말해 주세요.");
        }

        try {
            VitalSignLog saved = vitalSignLogRepository.save(new VitalSignLog(
                    dispatch, objectMapper.writeValueAsString(vitals), aiResponse.transcript()));
            return new VitalSignResponse(saved.getId(), saved.getRecordedAt(), vitals, saved.getTranscript());
        } catch (JsonProcessingException e) {
            throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR, "활력징후 저장 실패");
        }
    }

    /**
     * 활력징후 기록 (오래된 것부터)
     */
    @Transactional(readOnly = true)
    public List<VitalSignResponse> getVitals(Long dispatchId) {
        if (!dispatchRepository.existsById(dispatchId)) {
            throw new BusinessException(ErrorCode.DISPATCH_NOT_FOUND);
        }
        return vitalSignLogRepository.findByDispatchIdOrderByRecordedAtAsc(dispatchId).stream()
                .map(log -> new VitalSignResponse(log.getId(), log.getRecordedAt(), parseVitals(log.getVitals()), log.getTranscript()))
                .toList();
    }

    private Map<String, Object> parseVitals(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() { });
        } catch (JsonProcessingException e) {
            throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR, "활력징후 기록을 읽지 못했습니다.");
        }
    }

    /**
     * 음성 텍스트 처리 → AI 항목 추출 → PatientRecord 생성/업데이트
     *
     * @param dispatchId 출동 ID
     * @param transcript 음성 텍스트
     * @return AI 추출 결과 (ktasLevel, category, missingItems, warnings)
     */
    public VoiceUploadResponse processVoice(Long dispatchId, String transcript) {
        Dispatch dispatch = dispatchRepository.findById(dispatchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISPATCH_NOT_FOUND));

        ExtractResponse aiResponse = aiClient.extractPatientInfo(transcript).block();
        return applyExtraction(dispatch, transcript, aiResponse);
    }

    /**
     * 녹음 파일 처리 → AI 음성 인식·항목 추출 → PatientRecord 생성/업데이트
     * - 녹음은 개인정보(목소리)라 저장하지 않고 AI로만 넘긴다
     *
     * @param dispatchId 출동 ID
     * @param audio WAV 녹음 바이트
     */
    public VoiceUploadResponse processVoiceAudio(Long dispatchId, byte[] audio) {
        Dispatch dispatch = dispatchRepository.findById(dispatchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISPATCH_NOT_FOUND));

        ExtractResponse aiResponse = aiClient.extractFromAudio(audio).block();
        return applyExtraction(dispatch, aiResponse == null ? null : aiResponse.transcript(), aiResponse);
    }

    private VoiceUploadResponse applyExtraction(Dispatch dispatch, String transcript, ExtractResponse aiResponse) {
        Long dispatchId = dispatch.getId();

        if (aiResponse == null) {
            throw new BusinessException(ErrorCode.AI_EXTRACTION_FAILED, "AI 응답이 없습니다.");
        }

        // PatientRecord 생성 또는 조회
        PatientRecord patientRecord = patientRecordRepository.findByDispatchId(dispatchId)
                .orElseGet(() -> {
                    PatientRecord newRecord = new PatientRecord(dispatch);
                    return patientRecordRepository.save(newRecord);
                });

        // AI 추출 결과 저장
        try {
            String aiExtractedJson = objectMapper.writeValueAsString(aiResponse.items());
            String missingItemsJson = objectMapper.writeValueAsString(aiResponse.missing());

            patientRecord.updateFromAiExtraction(transcript, aiExtractedJson, missingItemsJson);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize AI response", e);
            throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR, "AI 응답 저장 실패");
        }

        // Dispatch에 KTAS 레벨과 응급 카테고리 설정
        EmergencyCategory category = EmergencyCategory.valueOf(aiResponse.category());
        // AI는 대원이 KTAS를 직접 말했을 때만 숫자를 준다. null이면 대원이 고른 값을 지우지 않고,
        // 호출을 시작한 뒤에는 바꾸지 않는다 (PUT /patient와 같은 규칙, 스케줄러가 중간에 다른 정책을 쓰지 않게)
        Integer ktasLevel = aiResponse.ktasLevel() != null && dispatch.getStatus() == DispatchStatus.VOICE
                ? aiResponse.ktasLevel() : dispatch.getKtasLevel();
        dispatch.confirmPatientInfo(ktasLevel, category);

        log.info("Voice processed: dispatchId={}, ktasLevel={}, category={}",
                dispatchId, ktasLevel, category);

        return new VoiceUploadResponse(
                aiResponse.ktasLevel(),
                aiResponse.category(),
                aiResponse.items(),
                aiResponse.missing(),
                aiResponse.warnings(),
                aiResponse.questions(),
                transcript
        );
    }

    /**
     * 대원이 확인/수정한 환자 정보 반영
     *
     * @param dispatchId 출동 ID
     * @param request 수정된 환자 정보
     */
    public void confirmPatientInfo(Long dispatchId, UpdatePatientRequest request) {
        PatientRecord patientRecord = patientRecordRepository.findByDispatchId(dispatchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ENTITY_NOT_FOUND,
                        "환자 정보를 먼저 등록해주세요."));

        // VitalSigns Map을 JSON String으로 변환
        String vitalSignsJson = null;
        if (request.vitalSigns() != null) {
            try {
                vitalSignsJson = objectMapper.writeValueAsString(request.vitalSigns());
            } catch (JsonProcessingException e) {
                log.error("Failed to serialize vital signs", e);
                throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR, "Vital signs 저장 실패");
            }
        }

        // 환자 정보 업데이트
        patientRecord.updatePatientInfo(
                request.age(),
                request.sex(),
                request.chiefComplaint(),
                request.consciousness(),
                vitalSignsJson,
                request.cprInProgress(),
                request.medications(),
                request.surgeryHistory(),
                request.onsetAt()
        );

        // 대원이 고친 KTAS는 출동에 반영 (호출 정책을 이 값으로 고른다)
        if (request.ktasLevel() != null) {
            Dispatch dispatch = patientRecord.getDispatch();
            if (!request.ktasLevel().equals(dispatch.getKtasLevel())) {
                // 호출을 시작한 뒤에 바꾸면 스케줄러가 중간에 다른 정책을 쓰게 된다
                if (dispatch.getStatus() != DispatchStatus.VOICE) {
                    throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE,
                            "병원 호출을 시작한 뒤에는 KTAS를 바꿀 수 없습니다.");
                }
                dispatch.confirmPatientInfo(request.ktasLevel(), dispatch.getEmergencyCategory());
            }
        }

        // 확정 처리
        patientRecord.confirm();

        log.info("Patient info confirmed: dispatchId={}", dispatchId);
    }

    /**
     * 환자 정보 조회
     *
     * @param dispatchId 출동 ID
     * @return PatientRecord
     */
    @Transactional(readOnly = true)
    public PatientRecord getPatientInfo(Long dispatchId) {
        return patientRecordRepository.findByDispatchId(dispatchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ENTITY_NOT_FOUND,
                        "환자 정보가 없습니다."));
    }
}
