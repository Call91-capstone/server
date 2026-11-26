package com.call91.call.service;

import com.call91.ai.AiClient;
import com.call91.ai.dto.CallRequest;
import com.call91.call.domain.CallCaller;
import com.call91.call.domain.CallEventReason;
import com.call91.call.domain.HospitalCall;
import com.call91.call.domain.HospitalCallStatus;
import com.call91.call.repository.HospitalCallRepository;
import com.call91.dispatch.domain.Dispatch;
import com.call91.dispatch.domain.DispatchCallMode;
import com.call91.dispatch.repository.DispatchRepository;
import com.call91.global.error.BusinessException;
import com.call91.global.error.ErrorCode;
import com.call91.patient.domain.PatientRecord;
import com.call91.patient.repository.PatientRecordRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 병원 호출 서비스
 * - 호출 시작 (CallPlanner + AI 발신)
 * - 호출 목록 조회
 * - 전체 호출 취소
 */
@Service
@Transactional
public class CallService {

    private static final Logger log = LoggerFactory.getLogger(CallService.class);

    private final DispatchRepository dispatchRepository;
    private final HospitalCallRepository hospitalCallRepository;
    private final PatientRecordRepository patientRecordRepository;
    private final CallPlanner callPlanner;
    private final CallStateMachine callStateMachine;
    private final AiClient aiClient;
    private final ObjectMapper objectMapper;

    public CallService(DispatchRepository dispatchRepository,
                      HospitalCallRepository hospitalCallRepository,
                      PatientRecordRepository patientRecordRepository,
                      CallPlanner callPlanner,
                      CallStateMachine callStateMachine,
                      AiClient aiClient,
                      ObjectMapper objectMapper) {
        this.dispatchRepository = dispatchRepository;
        this.hospitalCallRepository = hospitalCallRepository;
        this.patientRecordRepository = patientRecordRepository;
        this.callPlanner = callPlanner;
        this.callStateMachine = callStateMachine;
        this.aiClient = aiClient;
        this.objectMapper = objectMapper;
    }

    /**
     * 병원 호출 시작
     *
     * @param dispatchId 출동 ID
     * @param callMode AI or DIRECT
     */
    public void startCalling(Long dispatchId, DispatchCallMode callMode) {
        Dispatch dispatch = dispatchRepository.findById(dispatchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISPATCH_NOT_FOUND));

        // 환자 정보 확정 여부 확인
        PatientRecord patientRecord = patientRecordRepository.findByDispatchId(dispatchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ENTITY_NOT_FOUND,
                        "환자 정보가 없습니다."));

        if (!patientRecord.isConfirmed()) {
            throw new BusinessException(ErrorCode.PATIENT_NOT_CONFIRMED);
        }

        // 출동 상태 변경
        dispatch.startCalling(callMode);

        // 초기 호출 생성
        List<HospitalCall> initialCalls = callPlanner.createInitialCalls(dispatch);

        log.info("Calling started: dispatchId={}, mode={}, initialCount={}",
                dispatchId, callMode, initialCalls.size());

        // AI 모드인 경우 병원 발신 시작
        if (callMode == DispatchCallMode.AI) {
            startAiCalls(initialCalls, patientRecord);
        }
    }

    /**
     * AI 발신 시작
     *
     * @param hospitalCalls 호출 목록
     * @param patientRecord 환자 정보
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
                            .onErrorResume(e -> Mono.empty()); // 실패해도 계속 진행
                })
                .toList();

        // 병렬로 모든 AI 발신 실행
        Flux.merge(aiCalls).subscribe();
    }

    /**
     * AI 발신 요청 생성
     *
     * @param hospitalCall 병원 호출
     * @param patientRecord 환자 정보
     * @return CallRequest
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

    /**
     * 호출 목록 조회 (ACCEPTED 우선 정렬)
     *
     * @param dispatchId 출동 ID
     * @return HospitalCall 리스트
     */
    @Transactional(readOnly = true)
    public List<HospitalCall> getCalls(Long dispatchId) {
        List<HospitalCall> calls = hospitalCallRepository.findByDispatchId(dispatchId);

        // ACCEPTED 상태를 우선 정렬, 나머지는 sequenceNo 순
        calls.sort(Comparator
                .comparing((HospitalCall c) -> c.getStatus() != HospitalCallStatus.ACCEPTED)
                .thenComparing(HospitalCall::getSequenceNo));

        return calls;
    }

    /**
     * 전체 호출 취소
     *
     * @param dispatchId 출동 ID
     */
    public void cancelAllCalls(Long dispatchId) {
        List<HospitalCall> calls = hospitalCallRepository.findByDispatchId(dispatchId);

        // AI 발신 중단 요청
        List<Mono<Void>> cancelRequests = calls.stream()
                .filter(call -> call.getCaller() == CallCaller.AI)
                .filter(call -> call.getStatus() == HospitalCallStatus.QUEUED ||
                               call.getStatus() == HospitalCallStatus.DIALING ||
                               call.getStatus() == HospitalCallStatus.DOCTOR_CHECKING)
                .map(call -> aiClient.cancelCall(call.getId())
                        .doOnError(e -> log.error("AI cancel failed: callId={}", call.getId()))
                        .onErrorResume(e -> Mono.empty()))
                .toList();

        Flux.merge(cancelRequests).subscribe();

        // 모든 호출을 CANCELLED 상태로 전이
        for (HospitalCall call : calls) {
            if (call.getStatus() != HospitalCallStatus.CANCELLED &&
                call.getStatus() != HospitalCallStatus.SELECTED &&
                call.getStatus() != HospitalCallStatus.REJECTED &&
                call.getStatus() != HospitalCallStatus.NO_ANSWER) {

                callStateMachine.transition(call, HospitalCallStatus.CANCELLED,
                        CallEventReason.USER_CANCEL);
            }
        }

        log.info("All calls cancelled: dispatchId={}", dispatchId);
    }

    /**
     * 특정 호출 조회
     *
     * @param callId 호출 ID
     * @return HospitalCall
     */
    @Transactional(readOnly = true)
    public HospitalCall getCall(Long callId) {
        return hospitalCallRepository.findById(callId)
                .orElseThrow(() -> new BusinessException(ErrorCode.HOSPITAL_CALL_NOT_FOUND));
    }
}
