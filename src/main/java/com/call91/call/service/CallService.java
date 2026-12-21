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
import com.call91.dispatch.domain.DispatchStatus;
import com.call91.dispatch.repository.DispatchLocationRepository;
import com.call91.dispatch.repository.DispatchRepository;
import com.call91.dispatch.service.DispatchService;
import com.call91.global.common.GeoUtil;
import com.call91.global.error.BusinessException;
import com.call91.global.error.ErrorCode;
import com.call91.patient.domain.PatientRecord;
import com.call91.patient.repository.PatientRecordRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
    private final DispatchService dispatchService;
    private final DispatchLocationRepository dispatchLocationRepository;
    private final DoctorLinks doctorLinks;

    // 아직 끝나지 않은 호출 (취소 대상)
    private static final Set<HospitalCallStatus> OPEN_STATUSES = EnumSet.of(
            HospitalCallStatus.QUEUED, HospitalCallStatus.DIALING,
            HospitalCallStatus.DOCTOR_CHECKING, HospitalCallStatus.CONFIRMING, HospitalCallStatus.ACCEPTED);

    public CallService(DispatchRepository dispatchRepository,
                      HospitalCallRepository hospitalCallRepository,
                      PatientRecordRepository patientRecordRepository,
                      CallPlanner callPlanner,
                      CallStateMachine callStateMachine,
                      AiClient aiClient,
                      ObjectMapper objectMapper,
                      DispatchService dispatchService,
                      DispatchLocationRepository dispatchLocationRepository,
                      DoctorLinks doctorLinks) {
        this.dispatchRepository = dispatchRepository;
        this.hospitalCallRepository = hospitalCallRepository;
        this.patientRecordRepository = patientRecordRepository;
        this.callPlanner = callPlanner;
        this.callStateMachine = callStateMachine;
        this.aiClient = aiClient;
        this.objectMapper = objectMapper;
        this.dispatchService = dispatchService;
        this.dispatchLocationRepository = dispatchLocationRepository;
        this.doctorLinks = doctorLinks;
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

        // 취소·종료된 출동을 되살리거나, 이미 시작한 출동에 호출을 또 만들지 않는다
        if (dispatch.getStatus() == DispatchStatus.CANCELLED || dispatch.getStatus() == DispatchStatus.CLOSED) {
            throw new BusinessException(ErrorCode.DISPATCH_ALREADY_CLOSED);
        }
        if (dispatch.getStatus() != DispatchStatus.VOICE) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "이미 병원 호출을 시작한 출동입니다.");
        }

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
     * AI 발신 시작 (CallScheduler 추가 호출도 이 메서드를 쓴다)
     * - DIALING 전이는 지금, AI 요청은 커밋 후에 보낸다 (커밋 전 콜백·실패 처리가 DIALING을 못 보는 경쟁 방지)
     * - 요청 실패 시 NO_ANSWER로 끝내 DIALING에 남지 않게 한다
     *
     * @param hospitalCalls 호출 목록
     * @param patientRecord 환자 정보
     */
    public void startAiCalls(List<HospitalCall> hospitalCalls, PatientRecord patientRecord) {
        List<CallRequest> requests = hospitalCalls.stream()
                .map(call -> {
                    callStateMachine.startDialing(call, CallCaller.AI);
                    return createCallRequest(call, patientRecord);
                })
                .toList();

        runAfterCommit(() -> requests.forEach(request -> aiClient.makeCall(request)
                .onErrorResume(e -> Mono.fromRunnable(() -> callStateMachine.failAiDialing(request.callId()))
                        .subscribeOn(Schedulers.boundedElastic()) // JPA 작업을 네트워크 스레드에서 하지 않음
                        .then())
                // 실패 처리 중 콜백과 겹치면(낙관적 잠금) 콜백이 이긴 것이므로 경고만 남긴다
                .subscribe(null, e -> log.warn("AI call failure handling skipped: callId={}, error={}",
                        request.callId(), e.getMessage()))));
    }

    static void runAfterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    /**
     * AI 발신 요청 생성
     *
     * @param hospitalCall 병원 호출
     * @param patientRecord 환자 정보
     * @return CallRequest
     */
    private CallRequest createCallRequest(HospitalCall hospitalCall, PatientRecord patientRecord) {
        // AI가 뽑은 항목(cprMinutes, extra 등 PatientRecord에 칸이 없는 것 포함)을 바탕으로, 대원이 확정한 값으로 덮어쓴다
        ObjectNode scriptNode = parseAiExtracted(patientRecord.getAiExtracted());
        scriptNode.put("ktasLevel", hospitalCall.getDispatch().getKtasLevel());
        if (hospitalCall.getDispatch().getEmergencyCategory() != null) {
            scriptNode.put("category", hospitalCall.getDispatch().getEmergencyCategory().name());
        }
        putIfPresent(scriptNode, "age", patientRecord.getAge());
        putIfPresent(scriptNode, "sex", patientRecord.getSex());
        putIfPresent(scriptNode, "chiefComplaint", patientRecord.getChiefComplaint());
        putIfPresent(scriptNode, "consciousness", patientRecord.getConsciousness());
        putIfPresent(scriptNode, "vitalSigns", parseJsonOrText(patientRecord.getVitalSigns()));
        putIfPresent(scriptNode, "cprInProgress", patientRecord.getCprInProgress());
        // AI는 목록을 읽는다 (문자열이면 글자 하나씩 읽음)
        putListIfPresent(scriptNode, "medications", patientRecord.getMedications());
        putListIfPresent(scriptNode, "surgeryHistory", patientRecord.getSurgeryHistory());
        // AI 키 이름은 onsetTime
        if (patientRecord.getOnsetAt() != null) {
            scriptNode.put("onsetTime", patientRecord.getOnsetAt().toString());
        }

        // ObjectNode를 Map으로 변환
        @SuppressWarnings("unchecked")
        Map<String, Object> script = objectMapper.convertValue(scriptNode, Map.class);

        return new CallRequest(
                hospitalCall.getId(),
                hospitalCall.getHospital().getPhone(),
                script,
                etaAtCallTime(hospitalCall),
                doctorLinks.url(hospitalCall)
        );
    }

    // 이보다 오래된 GPS 위치는 지금 위치로 보지 않는다
    private static final java.time.Duration LOCATION_FRESH = java.time.Duration.ofMinutes(5);

    // 통화 시점의 도착 예상 시간: 앱이 최근 보낸 GPS 위치가 있으면 그 위치에서 다시 계산, 없으면 호출 계획 때(출발 위치) 값
    private Integer etaAtCallTime(HospitalCall hospitalCall) {
        return dispatchLocationRepository.findTopByDispatchIdOrderByRecordedAtDesc(hospitalCall.getDispatch().getId())
                .filter(loc -> loc.getRecordedAt().isAfter(java.time.LocalDateTime.now().minus(LOCATION_FRESH)))
                // 병원 바로 앞이어도 "약 0분"이라고 말하지 않게 최소 1분
                .map(loc -> Math.max(1, GeoUtil.calculateEta(GeoUtil.calculateDistance(loc.getLat(), loc.getLng(),
                        hospitalCall.getHospital().getLat(), hospitalCall.getHospital().getLng()))))
                .orElse(hospitalCall.getEtaMin());
    }

    private ObjectNode parseAiExtracted(String aiExtracted) {
        if (aiExtracted != null) {
            try {
                if (objectMapper.readTree(aiExtracted) instanceof ObjectNode node) {
                    return node;
                }
            } catch (JsonProcessingException e) {
                log.warn("aiExtracted is not valid JSON, using confirmed fields only: {}", e.getClass().getSimpleName());
            }
        }
        return objectMapper.createObjectNode();
    }

    // null·빈 문자열은 "대원이 안 정함"으로 보고 AI 값을 둔다
    private void putIfPresent(ObjectNode node, String key, Object value) {
        if (value == null || (value instanceof String text && text.isBlank())) {
            return;
        }
        node.set(key, value instanceof JsonNode json ? json : objectMapper.valueToTree(value));
    }

    // vitalSigns는 JSON 문자열로 저장돼 있다. 객체로 보내야 AI가 바로 읽는다
    private Object parseJsonOrText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(value);
        } catch (JsonProcessingException e) {
            return value;
        }
    }

    private void putListIfPresent(ObjectNode node, String key, String commaSeparated) {
        if (commaSeparated == null) {
            return;
        }
        // shortcut: 쉼표로만 나눈다 (약 이름 안의 쉼표는 둘로 나뉨), 앱이 목록으로 보내게 되면 그대로 쓰기
        List<String> items = Arrays.stream(commaSeparated.split("[,，、]"))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .toList();
        if (items.isEmpty()) {
            return;
        }
        ArrayNode list = node.putArray(key);
        items.forEach(list::add);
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
        cancelOpenCalls(dispatchId, CallEventReason.USER_CANCEL);
        // 앱은 전체 취소 뒤 새 출동을 만든다. 호출 중이던 출동은 끝내야 스케줄러가 계속 늘리지 않는다
        dispatchRepository.findById(dispatchId)
                .filter(dispatch -> dispatch.getStatus() == DispatchStatus.VOICE
                        || dispatch.getStatus() == DispatchStatus.CALLING)
                .ifPresent(Dispatch::cancel);
        log.info("All calls cancelled: dispatchId={}", dispatchId);
    }

    /**
     * 병원 선택 (ACCEPTED 호출만 가능, 나머지 자동 취소)
     *
     * @param dispatchId 출동 ID
     * @param callId 선택한 호출 ID
     */
    public void selectHospital(Long dispatchId, Long callId) {
        HospitalCall selected = getCall(callId);

        if (!selected.getDispatch().getId().equals(dispatchId)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "해당 출동의 호출이 아닙니다.");
        }
        if (selected.getStatus() != HospitalCallStatus.ACCEPTED) {
            throw new BusinessException(ErrorCode.INVALID_CALL_STATUS_TRANSITION,
                    "수락(ACCEPTED)한 병원만 선택할 수 있습니다: " + selected.getStatus());
        }

        dispatchService.selectHospital(dispatchId, selected.getHospital().getId());
        callStateMachine.transition(selected, HospitalCallStatus.SELECTED, CallEventReason.HOSPITAL_SELECTED);
        cancelOpenCalls(dispatchId, CallEventReason.SELECT_OTHER);
    }

    /**
     * 끝나지 않은 호출을 CANCELLED로 바꾸고, AI가 건 호출은 AI에 발신 중단을 보낸다
     */
    private void cancelOpenCalls(Long dispatchId, CallEventReason reason) {
        List<HospitalCall> openCalls = hospitalCallRepository.findByDispatchIdAndStatusIn(
                dispatchId, List.copyOf(OPEN_STATUSES));

        // AI 발신 중단 요청 (수락했던 병원에도 보내야 AI가 취소 안내를 한다)
        List<Mono<Void>> cancelRequests = openCalls.stream()
                .filter(call -> call.getCaller() == CallCaller.AI)
                .map(call -> aiClient.cancelCall(call.getId())
                        .doOnError(e -> log.error("AI cancel failed: callId={}", call.getId()))
                        .onErrorResume(e -> Mono.empty()))
                .toList();

        runAfterCommit(() -> Flux.merge(cancelRequests).subscribe()); // DB 취소가 확정된 뒤에만 AI에 알림

        for (HospitalCall call : openCalls) {
            callStateMachine.transition(call, HospitalCallStatus.CANCELLED, reason);
        }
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
