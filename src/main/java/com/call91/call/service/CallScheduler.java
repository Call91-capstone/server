package com.call91.call.service;

import com.call91.ai.AiClient;
import com.call91.ai.dto.CallRequest;
import com.call91.call.domain.*;
import com.call91.call.repository.CallPolicyRepository;
import com.call91.call.repository.HospitalCallRepository;
import com.call91.dispatch.domain.Dispatch;
import com.call91.dispatch.domain.DispatchStatus;
import com.call91.dispatch.repository.DispatchRepository;
import com.call91.patient.domain.PatientRecord;
import com.call91.patient.repository.PatientRecordRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 병원 호출 스케줄러
 * - 간격마다 추가 호출 (30초/60초)
 * - DOCTOR_CHECKING 타임아웃 체크
 * - 첫 ACCEPTED 발생 시 추가 호출 중단
 */
@Service
@Transactional
public class CallScheduler {

    private static final Logger log = LoggerFactory.getLogger(CallScheduler.class);

    private final DispatchRepository dispatchRepository;
    private final HospitalCallRepository hospitalCallRepository;
    private final CallPolicyRepository callPolicyRepository;
    private final PatientRecordRepository patientRecordRepository;
    private final CallPlanner callPlanner;
    private final CallStateMachine callStateMachine;
    private final AiClient aiClient;
    private final ObjectMapper objectMapper;

    public CallScheduler(DispatchRepository dispatchRepository,
                        HospitalCallRepository hospitalCallRepository,
                        CallPolicyRepository callPolicyRepository,
                        PatientRecordRepository patientRecordRepository,
                        CallPlanner callPlanner,
                        CallStateMachine callStateMachine,
                        AiClient aiClient,
                        ObjectMapper objectMapper) {
        this.dispatchRepository = dispatchRepository;
        this.hospitalCallRepository = hospitalCallRepository;
        this.callPolicyRepository = callPolicyRepository;
        this.patientRecordRepository = patientRecordRepository;
        this.callPlanner = callPlanner;
        this.callStateMachine = callStateMachine;
        this.aiClient = aiClient;
        this.objectMapper = objectMapper;
    }

    /**
     * 10초마다 실행: 추가 호출 체크 및 타임아웃 체크
     * initialDelay를 15초로 설정하여 Flyway 마이그레이션 완료 보장
     */
    @Scheduled(fixedDelay = 10000, initialDelay = 15000)
    public void scheduledCheck() {
        checkAndExpandCalls();
        checkDoctorCheckingTimeout();
    }

    /**
     * 간격마다 추가 호출
     * - CALLING 상태의 Dispatch 조회
     * - CallPolicy 기반 간격 체크
     * - 첫 ACCEPTED 발생 시 추가 호출 중단
     */
    public void checkAndExpandCalls() {
        List<Dispatch> callingDispatches = dispatchRepository.findByStatus(DispatchStatus.CALLING);

        for (Dispatch dispatch : callingDispatches) {
            try {
                processDispatchCalls(dispatch);
            } catch (Exception e) {
                log.error("Failed to process dispatch calls: dispatchId={}, error={}",
                        dispatch.getId(), e.getMessage(), e);
            }
        }
    }

    /**
     * 출동별 호출 처리
     */
    private void processDispatchCalls(Dispatch dispatch) {
        List<HospitalCall> calls = hospitalCallRepository.findByDispatchIdOrderBySequenceNoAsc(
                dispatch.getId()
        );

        if (calls.isEmpty()) {
            return;
        }

        // 첫 ACCEPTED 발생 여부 체크
        boolean hasAccepted = calls.stream()
                .anyMatch(call -> call.getStatus() == HospitalCallStatus.ACCEPTED);

        if (hasAccepted) {
            log.debug("First ACCEPTED found, skipping call expansion: dispatchId={}",
                    dispatch.getId());
            return;
        }

        // KTAS 정책 조회
        CallPolicy policy = callPolicyRepository.findByKtasLevel(dispatch.getKtasLevel())
                .orElse(null);

        if (policy == null) {
            return;
        }

        // 마지막 호출 시간 확인
        LocalDateTime lastCalledAt = calls.stream()
                .map(HospitalCall::getCalledAt)
                .filter(java.util.Objects::nonNull)
                .max(LocalDateTime::compareTo)
                .orElse(null);

        if (lastCalledAt == null) {
            // 아직 발신 시작 안 함 (QUEUED 상태)
            return;
        }

        // 간격 체크 (정책의 intervalSec 초과 여부)
        LocalDateTime now = LocalDateTime.now();
        long secondsSinceLastCall = java.time.Duration.between(lastCalledAt, now).getSeconds();

        if (secondsSinceLastCall >= policy.getIntervalSec()) {
            // 추가 호출 생성
            List<HospitalCall> newCalls = callPlanner.selectNextBatch(dispatch);

            if (!newCalls.isEmpty()) {
                // 환자 정보 조회
                PatientRecord patientRecord = patientRecordRepository.findByDispatchId(dispatch.getId())
                        .orElse(null);

                if (patientRecord != null) {
                    // AI 발신 시작
                    startAiCalls(newCalls, patientRecord);
                }

                log.info("Calls expanded: dispatchId={}, addCount={}",
                        dispatch.getId(), newCalls.size());
            }
        }
    }

    /**
     * DOCTOR_CHECKING 타임아웃 체크
     * - waitUntil 시간 초과 시 NO_ANSWER로 전이
     */
    public void checkDoctorCheckingTimeout() {
        List<HospitalCall> doctorCheckingCalls = hospitalCallRepository.findByDispatchIdAndStatusIn(
                null,
                List.of(HospitalCallStatus.DOCTOR_CHECKING)
        );

        LocalDateTime now = LocalDateTime.now();

        for (HospitalCall call : doctorCheckingCalls) {
            try {
                if (call.getWaitUntil() != null && now.isAfter(call.getWaitUntil())) {
                    callStateMachine.transition(call, HospitalCallStatus.NO_ANSWER,
                            CallEventReason.TIMEOUT);

                    log.info("DOCTOR_CHECKING timeout: callId={}, hospitalName={}",
                            call.getId(), call.getHospital().getName());
                }
            } catch (Exception e) {
                log.error("Failed to handle timeout: callId={}, error={}",
                        call.getId(), e.getMessage());
            }
        }
    }

    /**
     * AI 발신 시작
     */
    private void startAiCalls(List<HospitalCall> hospitalCalls, PatientRecord patientRecord) {
        List<Mono<Void>> aiCalls = hospitalCalls.stream()
                .map(call -> {
                    // DIALING 상태로 전이
                    callStateMachine.startDialing(call, CallCaller.AI);

                    // AI 발신 요청
                    CallRequest request = createCallRequest(call, patientRecord);
                    return aiClient.makeCall(request)
                            .doOnError(e -> log.error("AI call failed: callId={}, error={}",
                                    call.getId(), e.getMessage()))
                            .onErrorResume(e -> Mono.empty());
                })
                .toList();

        Flux.merge(aiCalls).subscribe();
    }

    /**
     * AI 발신 요청 생성
     */
    private CallRequest createCallRequest(HospitalCall hospitalCall, PatientRecord patientRecord) {
        ObjectNode scriptNode = objectMapper.createObjectNode();
        scriptNode.put("ktasLevel", hospitalCall.getDispatch().getKtasLevel());
        scriptNode.put("age", patientRecord.getAge());
        scriptNode.put("sex", patientRecord.getSex());
        scriptNode.put("chiefComplaint", patientRecord.getChiefComplaint());
        scriptNode.put("consciousness", patientRecord.getConsciousness());
        scriptNode.put("vitalSigns", patientRecord.getVitalSigns());
        scriptNode.put("cprInProgress", patientRecord.getCprInProgress());

        // ObjectNode를 Map으로 변환
        @SuppressWarnings("unchecked")
        Map<String, Object> script = objectMapper.convertValue(scriptNode, Map.class);

        return new CallRequest(
                hospitalCall.getId(),
                hospitalCall.getHospital().getPhone(),
                script
        );
    }
}
