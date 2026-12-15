package com.call91.call.service;

import com.call91.call.domain.*;
import com.call91.call.repository.CallPolicyRepository;
import com.call91.call.repository.HospitalCallRepository;
import com.call91.dispatch.domain.Dispatch;
import com.call91.dispatch.domain.DispatchStatus;
import com.call91.dispatch.repository.DispatchRepository;
import com.call91.patient.domain.PatientRecord;
import com.call91.patient.repository.PatientRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 병원 호출 스케줄러
 * - 간격마다 추가 호출 (30초/60초)
 * - DOCTOR_CHECKING 타임아웃 체크
 * - 첫 ACCEPTED 발생 시 추가 호출 중단
 * - 출동·호출 하나마다 트랜잭션을 따로 쓴다. 하나가 실패해도 나머지는 커밋되고, 실패한 것은 다음 주기에 다시 본다
 */
@Service
public class CallScheduler {

    private static final Logger log = LoggerFactory.getLogger(CallScheduler.class);

    private final DispatchRepository dispatchRepository;
    private final HospitalCallRepository hospitalCallRepository;
    private final CallPolicyRepository callPolicyRepository;
    private final PatientRecordRepository patientRecordRepository;
    private final CallPlanner callPlanner;
    private final CallStateMachine callStateMachine;
    private final CallService callService;
    private final TransactionTemplate transactionTemplate;

    // AI는 울림 ~30초 + 대본 ~16초 + 대본 뒤 40초(최대 ~86초)에 스스로 NO_ANSWER를 보낸다. 이건 AI 콜백이 사라졌을 때의 안전장치
    // CONFIRMING은 여기서 보지 않는다 (waitUntil로 따로 시간 초과, checkDoctorCheckingTimeout)
    static final Duration DIALING_TIMEOUT = Duration.ofSeconds(120);

    // 전부 거절·무응답일 때 한 번에 부르는 최대 병원 수 (팀 결정 2026-12-12)
    static final int ALL_FAILED_BATCH_SIZE = 5;

    public CallScheduler(DispatchRepository dispatchRepository,
                        HospitalCallRepository hospitalCallRepository,
                        CallPolicyRepository callPolicyRepository,
                        PatientRecordRepository patientRecordRepository,
                        CallPlanner callPlanner,
                        CallStateMachine callStateMachine,
                        CallService callService,
                        PlatformTransactionManager transactionManager) {
        this.dispatchRepository = dispatchRepository;
        this.hospitalCallRepository = hospitalCallRepository;
        this.callPolicyRepository = callPolicyRepository;
        this.patientRecordRepository = patientRecordRepository;
        this.callPlanner = callPlanner;
        this.callStateMachine = callStateMachine;
        this.callService = callService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    private void inOwnTransaction(String what, Runnable work) {
        try {
            transactionTemplate.executeWithoutResult(status -> work.run());
        } catch (RuntimeException e) {
            log.error("Scheduler step failed ({}): {}", what, e.getMessage(), e);
        }
    }

    /**
     * 10초마다 실행: 추가 호출 체크 및 타임아웃 체크
     * initialDelay를 15초로 설정하여 Flyway 마이그레이션 완료 보장
     */
    @Scheduled(fixedDelay = 10000, initialDelay = 15000)
    public void scheduledCheck() {
        checkAndExpandCalls();
        checkDoctorCheckingTimeout();
        checkDialingTimeout();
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
            Long dispatchId = dispatch.getId();
            inOwnTransaction("expand dispatchId=" + dispatchId,
                    () -> dispatchRepository.findById(dispatchId).ifPresent(this::processDispatchCalls));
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

        // 걸어 둔 곳이 전부 거절·무응답이면 간격을 기다리지 않고 남은 병원을 한 번에 더 많이 부른다
        boolean allFailed = calls.stream().allMatch(call -> call.getStatus() == HospitalCallStatus.REJECTED
                || call.getStatus() == HospitalCallStatus.NO_ANSWER);

        if (!allFailed) {
            LocalDateTime lastCalledAt = calls.stream()
                    .map(HospitalCall::getCalledAt)
                    .filter(java.util.Objects::nonNull)
                    .max(LocalDateTime::compareTo)
                    .orElse(null);

            if (lastCalledAt == null) {
                // 아직 발신 시작 안 함 (QUEUED 상태)
                return;
            }
            // 간격 체크 (정책의 intervalSec 미만이면 기다림)
            if (java.time.Duration.between(lastCalledAt, LocalDateTime.now()).getSeconds() < policy.getIntervalSec()) {
                return;
            }
        }

        // 추가 호출 생성
        List<HospitalCall> newCalls = callPlanner.selectNextBatch(dispatch,
                allFailed ? ALL_FAILED_BATCH_SIZE : policy.getAddCount());

        if (!newCalls.isEmpty()) {
            // 환자 정보 조회
            PatientRecord patientRecord = patientRecordRepository.findByDispatchId(dispatch.getId())
                    .orElse(null);

            if (patientRecord != null) {
                // AI 발신 시작
                callService.startAiCalls(newCalls, patientRecord);
            }

            log.info("Calls expanded: dispatchId={}, addCount={}",
                    dispatch.getId(), newCalls.size());
        }
    }

    /**
     * DOCTOR_CHECKING·CONFIRMING 타임아웃 체크
     * - waitUntil 시간 초과 시 NO_ANSWER로 전이
     */
    public void checkDoctorCheckingTimeout() {
        LocalDateTime now = LocalDateTime.now();

        for (HospitalCallStatus waiting : List.of(HospitalCallStatus.DOCTOR_CHECKING, HospitalCallStatus.CONFIRMING)) {
            for (HospitalCall call : hospitalCallRepository.findByStatus(waiting)) {
                if (call.getWaitUntil() != null && now.isAfter(call.getWaitUntil())) {
                    timeOut(call.getId(), waiting);
                }
            }
        }
    }

    /**
     * DIALING 안전장치: AI가 건 호출이 DIALING_TIMEOUT 넘게 콜백이 없으면 NO_ANSWER로 전이
     * - 대원 직접 전화(PARAMEDIC)는 대원이 결과를 기록하므로 제외
     */
    public void checkDialingTimeout() {
        LocalDateTime deadline = LocalDateTime.now().minus(DIALING_TIMEOUT);

        for (HospitalCall call : hospitalCallRepository.findByStatus(HospitalCallStatus.DIALING)) {
            if (call.getCaller() == CallCaller.AI && call.getCalledAt() != null
                    && call.getCalledAt().isBefore(deadline)) {
                timeOut(call.getId(), HospitalCallStatus.DIALING);
            }
        }
    }

    // 조회한 뒤 콜백이 먼저 상태를 바꿨을 수 있으므로, 새 트랜잭션에서 다시 읽고 상태가 그대로일 때만 바꾼다
    private void timeOut(Long callId, HospitalCallStatus expected) {
        inOwnTransaction("timeout callId=" + callId, () -> hospitalCallRepository.findById(callId)
                .filter(call -> call.getStatus() == expected)
                // 그사이 대원이 넘겨받은 DIALING은 AI 시간 초과 대상이 아니다
                .filter(call -> expected != HospitalCallStatus.DIALING || call.getCaller() == CallCaller.AI)
                .ifPresent(call -> {
                    callStateMachine.transition(call, HospitalCallStatus.NO_ANSWER, CallEventReason.TIMEOUT);
                    log.info("{} timeout: callId={}", expected, callId);
                }));
    }
}
