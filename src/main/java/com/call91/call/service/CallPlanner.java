package com.call91.call.service;

import com.call91.call.domain.CallPolicy;
import com.call91.call.domain.HospitalCall;
import com.call91.call.repository.CallPolicyRepository;
import com.call91.call.repository.HospitalCallRepository;
import com.call91.dispatch.domain.Dispatch;
import com.call91.dispatch.domain.EmergencyCategory;
import com.call91.global.error.BusinessException;
import com.call91.global.error.ErrorCode;
import com.call91.hospital.domain.FacilityType;
import com.call91.hospital.dto.HospitalCandidate;
import com.call91.hospital.service.HospitalCandidateService;
import com.call91.patient.domain.PatientRecord;
import com.call91.patient.repository.PatientRecordRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * 병원 호출 계획 서비스
 * - KTAS 정책 기반 병원 선택
 * - 필요 시설 매핑 및 후보 조회
 * - HospitalCall 엔티티 생성
 */
@Service
@Transactional(readOnly = true)
public class CallPlanner {

    private static final Logger log = LoggerFactory.getLogger(CallPlanner.class);

    private final CallPolicyRepository callPolicyRepository;
    private final HospitalCallRepository hospitalCallRepository;
    private final HospitalCandidateService hospitalCandidateService;
    private final PatientRecordRepository patientRecordRepository;
    private final ObjectMapper objectMapper;

    public CallPlanner(CallPolicyRepository callPolicyRepository,
                      HospitalCallRepository hospitalCallRepository,
                      HospitalCandidateService hospitalCandidateService,
                      PatientRecordRepository patientRecordRepository,
                      ObjectMapper objectMapper) {
        this.callPolicyRepository = callPolicyRepository;
        this.hospitalCallRepository = hospitalCallRepository;
        this.hospitalCandidateService = hospitalCandidateService;
        this.patientRecordRepository = patientRecordRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * 초기 호출 생성 (KTAS 정책에 따라 initialBatchSize만큼)
     *
     * @param dispatch 출동
     * @return 생성된 HospitalCall 리스트
     */
    @Transactional
    public List<HospitalCall> createInitialCalls(Dispatch dispatch) {
        Integer ktasLevel = dispatch.getKtasLevel();
        if (ktasLevel == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE,
                    "KTAS 레벨이 설정되지 않았습니다.");
        }

        // KTAS 정책 조회
        CallPolicy policy = callPolicyRepository.findByKtasLevel(ktasLevel)
                .orElseThrow(() -> new BusinessException(ErrorCode.CALL_POLICY_NOT_FOUND,
                        "KTAS " + ktasLevel + "단계 호출 정책을 찾을 수 없습니다."));

        // 필요 시설 매핑
        Set<FacilityType> requiredFacilities = mapRequiredFacilities(dispatch.getEmergencyCategory());

        // 병원 후보 조회 (거리순 정렬)
        List<HospitalCandidate> candidates = hospitalCandidateService.findCandidates(
                dispatch.getOriginLat(),
                dispatch.getOriginLng(),
                requiredFacilities
        );

        if (candidates.isEmpty()) {
            throw new BusinessException(ErrorCode.NO_AVAILABLE_HOSPITAL,
                    "호출 가능한 병원이 없습니다.");
        }

        // 초기 묶음 선택
        int batchSize = Math.min(policy.getInitialBatchSize(), candidates.size());
        List<HospitalCandidate> selectedCandidates = candidates.subList(0, batchSize);

        // 환자 정보 스냅샷
        PatientRecord patientRecord = patientRecordRepository.findByDispatchId(dispatch.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.ENTITY_NOT_FOUND,
                        "환자 정보가 없습니다."));

        String conveyedInfo = createConveyedInfo(patientRecord);

        // HospitalCall 생성
        List<HospitalCall> hospitalCalls = new ArrayList<>();
        for (int i = 0; i < selectedCandidates.size(); i++) {
            HospitalCandidate candidate = selectedCandidates.get(i);
            HospitalCall call = new HospitalCall(
                    dispatch,
                    candidate.getHospital(),
                    i + 1, // sequenceNo (1부터 시작)
                    candidate.getDistanceKm(),
                    candidate.getEtaMin(),
                    conveyedInfo
            );
            hospitalCalls.add(call);
        }

        hospitalCallRepository.saveAll(hospitalCalls);

        log.info("Initial calls created: dispatchId={}, ktasLevel={}, count={}",
                dispatch.getId(), ktasLevel, hospitalCalls.size());

        return hospitalCalls;
    }

    /**
     * 추가 호출 병원 선택 (다음 N개)
     *
     * @param dispatch 출동
     * @return 추가 선택된 HospitalCall 리스트
     */
    @Transactional
    public List<HospitalCall> selectNextBatch(Dispatch dispatch) {
        Integer ktasLevel = dispatch.getKtasLevel();
        if (ktasLevel == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE,
                    "KTAS 레벨이 설정되지 않았습니다.");
        }

        // KTAS 정책 조회
        CallPolicy policy = callPolicyRepository.findByKtasLevel(ktasLevel)
                .orElseThrow(() -> new BusinessException(ErrorCode.CALL_POLICY_NOT_FOUND));

        // 이미 호출한 병원 조회
        List<HospitalCall> existingCalls = hospitalCallRepository.findByDispatchIdOrderBySequenceNoAsc(
                dispatch.getId()
        );

        int currentCount = existingCalls.size();
        int nextSequenceNo = currentCount + 1;

        // 필요 시설 매핑
        Set<FacilityType> requiredFacilities = mapRequiredFacilities(dispatch.getEmergencyCategory());

        // 전체 병원 후보 조회
        List<HospitalCandidate> allCandidates = hospitalCandidateService.findCandidates(
                dispatch.getOriginLat(),
                dispatch.getOriginLng(),
                requiredFacilities
        );

        // 이미 호출한 병원 제외
        Set<Long> existingHospitalIds = new HashSet<>();
        for (HospitalCall call : existingCalls) {
            existingHospitalIds.add(call.getHospital().getId());
        }

        List<HospitalCandidate> newCandidates = new ArrayList<>();
        for (HospitalCandidate candidate : allCandidates) {
            if (!existingHospitalIds.contains(candidate.getHospitalId())) {
                newCandidates.add(candidate);
            }
        }

        if (newCandidates.isEmpty()) {
            log.warn("No more hospitals to call: dispatchId={}", dispatch.getId());
            return Collections.emptyList();
        }

        // 추가 호출 묶음 선택
        int addCount = Math.min(policy.getAddCount(), newCandidates.size());
        List<HospitalCandidate> selectedCandidates = newCandidates.subList(0, addCount);

        // 환자 정보 스냅샷
        PatientRecord patientRecord = patientRecordRepository.findByDispatchId(dispatch.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.ENTITY_NOT_FOUND));

        String conveyedInfo = createConveyedInfo(patientRecord);

        // HospitalCall 생성
        List<HospitalCall> hospitalCalls = new ArrayList<>();
        for (int i = 0; i < selectedCandidates.size(); i++) {
            HospitalCandidate candidate = selectedCandidates.get(i);
            HospitalCall call = new HospitalCall(
                    dispatch,
                    candidate.getHospital(),
                    nextSequenceNo + i,
                    candidate.getDistanceKm(),
                    candidate.getEtaMin(),
                    conveyedInfo
            );
            hospitalCalls.add(call);
        }

        hospitalCallRepository.saveAll(hospitalCalls);

        log.info("Next batch calls created: dispatchId={}, addCount={}",
                dispatch.getId(), hospitalCalls.size());

        return hospitalCalls;
    }

    /**
     * 응급 카테고리 → 필요 시설 매핑
     *
     * @param category 응급 카테고리
     * @return 필요 시설 Set
     */
    private Set<FacilityType> mapRequiredFacilities(EmergencyCategory category) {
        if (category == null) {
            return Collections.emptySet();
        }

        return switch (category) {
            case CARDIAC_ARREST -> Set.of(FacilityType.ICU);
            case SEVERE_TRAUMA -> Set.of(FacilityType.ICU);
            case MI -> Set.of(FacilityType.ICU, FacilityType.CEREBROVASCULAR);
            case STROKE -> Set.of(FacilityType.CEREBROVASCULAR);
            case OTHER -> Collections.emptySet(); // 필터링 없음
        };
    }

    /**
     * 병원 전달 정보 JSON 생성 (환자 정보 스냅샷)
     *
     * @param patient 환자 정보
     * @return JSON 문자열
     */
    private String createConveyedInfo(PatientRecord patient) {
        try {
            ObjectNode conveyedInfo = objectMapper.createObjectNode();
            conveyedInfo.put("age", patient.getAge());
            conveyedInfo.put("sex", patient.getSex());
            conveyedInfo.put("chiefComplaint", patient.getChiefComplaint());
            conveyedInfo.put("consciousness", patient.getConsciousness());
            conveyedInfo.put("vitalSigns", patient.getVitalSigns());
            conveyedInfo.put("cprInProgress", patient.getCprInProgress());
            conveyedInfo.put("medications", patient.getMedications());
            conveyedInfo.put("surgeryHistory", patient.getSurgeryHistory());

            return objectMapper.writeValueAsString(conveyedInfo);
        } catch (JsonProcessingException e) {
            log.error("Failed to create conveyed info JSON", e);
            return "{}";
        }
    }
}
