package com.call91.call.service;

import com.call91.notification.RealtimePublisher;

import com.call91.call.domain.*;
import com.call91.call.repository.CallEventRepository;
import com.call91.call.repository.HospitalCallRepository;
import com.call91.global.error.BusinessException;
import com.call91.global.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 병원 호출 상태 전이 관리 및 이벤트 기록
 * - 허용된 상태 전이만 통과
 * - 상태 전이 시 CallEvent 자동 기록 (append-only)
 */
@Service
@Transactional
public class CallStateMachine {

    private static final Logger log = LoggerFactory.getLogger(CallStateMachine.class);

    // AI가 의사 확인 중 180초 뒤 NO_ANSWER를 보내므로 같은 값으로 맞춘다 (직접 전화 결과도 동일)
    public static final Duration DOCTOR_CHECKING_WAIT = Duration.ofSeconds(180);

    // AI는 수락 재확인 20초 뒤 DOCTOR_CHECKING을 보낸다. 그 콜백마저 안 오면(AI 재시작 등) 이 시간 뒤 NO_ANSWER
    public static final Duration CONFIRMING_WAIT = Duration.ofSeconds(60);

    private final HospitalCallRepository hospitalCallRepository;
    private final CallEventRepository callEventRepository;
    private final RealtimePublisher realtimePublisher;

    // 상태 전이 규칙 맵
    private static final Map<HospitalCallStatus, Set<HospitalCallStatus>> ALLOWED_TRANSITIONS = Map.of(
            HospitalCallStatus.QUEUED, EnumSet.of(
                    HospitalCallStatus.DIALING,
                    HospitalCallStatus.ACCEPTED,
                    HospitalCallStatus.REJECTED,
                    HospitalCallStatus.DOCTOR_CHECKING,
                    HospitalCallStatus.CANCELLED
            ),
            HospitalCallStatus.DIALING, EnumSet.of(
                    HospitalCallStatus.ACCEPTED,
                    HospitalCallStatus.REJECTED,
                    HospitalCallStatus.DOCTOR_CHECKING,
                    HospitalCallStatus.CONFIRMING,
                    HospitalCallStatus.NO_ANSWER,
                    HospitalCallStatus.CANCELLED
            ),
            HospitalCallStatus.DOCTOR_CHECKING, EnumSet.of(
                    HospitalCallStatus.ACCEPTED,
                    HospitalCallStatus.REJECTED,
                    HospitalCallStatus.CONFIRMING,
                    HospitalCallStatus.NO_ANSWER,
                    HospitalCallStatus.CANCELLED
            ),
            // 수락 재확인: "네" → ACCEPTED, "아니요" → REJECTED 등, 20초 대답 없음 → DOCTOR_CHECKING
            HospitalCallStatus.CONFIRMING, EnumSet.of(
                    HospitalCallStatus.ACCEPTED,
                    HospitalCallStatus.REJECTED,
                    HospitalCallStatus.DOCTOR_CHECKING,
                    HospitalCallStatus.NO_ANSWER,
                    HospitalCallStatus.CANCELLED
            ),
            HospitalCallStatus.ACCEPTED, EnumSet.of(
                    HospitalCallStatus.SELECTED,
                    HospitalCallStatus.CANCELLED
            ),
            HospitalCallStatus.REJECTED, EnumSet.noneOf(HospitalCallStatus.class),
            HospitalCallStatus.NO_ANSWER, EnumSet.noneOf(HospitalCallStatus.class),
            HospitalCallStatus.SELECTED, EnumSet.noneOf(HospitalCallStatus.class),
            HospitalCallStatus.CANCELLED, EnumSet.noneOf(HospitalCallStatus.class)
    );

    public CallStateMachine(HospitalCallRepository hospitalCallRepository,
                           CallEventRepository callEventRepository,
                           RealtimePublisher realtimePublisher) {
        this.hospitalCallRepository = hospitalCallRepository;
        this.callEventRepository = callEventRepository;
        this.realtimePublisher = realtimePublisher;
    }

    // 병원 대시보드에 "이 호출이 바뀌었다"만 알린다. 화면은 받으면 요청 목록을 다시 읽는다 (커밋된 값만 보이게 커밋 뒤에)
    private void notifyHospital(HospitalCall hospitalCall) {
        String destination = "/topic/hospitals/" + hospitalCall.getHospital().getId();
        Map<String, Object> payload = Map.of("callId", hospitalCall.getId(),
                "dispatchId", hospitalCall.getDispatch().getId(), "status", hospitalCall.getStatus());
        CallService.runAfterCommit(() -> realtimePublisher.publish(destination, payload));
    }

    /**
     * 상태 전이 가능 여부 검증
     *
     * @param fromStatus 현재 상태
     * @param toStatus 전이할 상태
     * @return 전이 가능 여부
     */
    public boolean canTransition(HospitalCallStatus fromStatus, HospitalCallStatus toStatus) {
        Set<HospitalCallStatus> allowedStatuses = ALLOWED_TRANSITIONS.get(fromStatus);
        return allowedStatuses != null && allowedStatuses.contains(toStatus);
    }

    /**
     * 상태 전이 실행 및 이벤트 기록
     *
     * @param hospitalCall 병원 호출
     * @param toStatus 전이할 상태
     * @param reason 전이 사유
     * @throws BusinessException 허용되지 않은 상태 전이 시
     */
    public void transition(HospitalCall hospitalCall, HospitalCallStatus toStatus, CallEventReason reason) {
        HospitalCallStatus fromStatus = hospitalCall.getStatus();

        // 같은 상태로의 전이는 무시
        if (fromStatus == toStatus) {
            log.debug("Same status transition ignored: {}", toStatus);
            return;
        }

        // 상태 전이 가능 여부 검증
        if (!canTransition(fromStatus, toStatus)) {
            log.error("Invalid state transition: {} -> {}", fromStatus, toStatus);
            throw new BusinessException(ErrorCode.INVALID_CALL_STATUS_TRANSITION,
                    String.format("허용되지 않은 상태 전이입니다: %s -> %s", fromStatus, toStatus));
        }

        // 상태 전이 수행 (HospitalCall 도메인 메서드 활용)
        performTransition(hospitalCall, toStatus);

        // CallEvent 기록 (append-only)
        CallEvent event = new CallEvent(hospitalCall, fromStatus, toStatus, reason);
        callEventRepository.save(event);
        notifyHospital(hospitalCall);

        log.info("Call status transitioned: callId={}, {} -> {}, reason={}",
                hospitalCall.getId(), fromStatus, toStatus, reason);
    }

    /**
     * 상태 전이 수행 (HospitalCall 도메인 메서드 활용)
     */
    private void performTransition(HospitalCall hospitalCall, HospitalCallStatus toStatus) {
        switch (toStatus) {
            case ACCEPTED:
                hospitalCall.accept();
                break;
            case REJECTED:
                hospitalCall.reject();
                break;
            case NO_ANSWER:
                hospitalCall.noAnswer();
                break;
            case CANCELLED:
                hospitalCall.cancel();
                break;
            case SELECTED:
                hospitalCall.select();
                break;
            case DOCTOR_CHECKING:
                hospitalCall.doctorChecking(LocalDateTime.now().plus(DOCTOR_CHECKING_WAIT));
                break;
            case CONFIRMING:
                hospitalCall.confirming(LocalDateTime.now().plus(CONFIRMING_WAIT));
                break;
            default:
                // DIALING은 startDialing에서 처리 (caller 필요)
                break;
        }
    }

    /**
     * DIALING 상태로 전이 (AI 호출 시작)
     *
     * @param hospitalCall 병원 호출
     * @param caller 호출자 (AI or PARAMEDIC)
     */
    public void startDialing(HospitalCall hospitalCall, CallCaller caller) {
        HospitalCallStatus fromStatus = hospitalCall.getStatus();

        // AI가 걸고 있는 호출(발신 중·수락 확인 중)을 대원이 넘겨받는 경우만 DIALING으로 허용
        boolean handover = (fromStatus == HospitalCallStatus.DIALING || fromStatus == HospitalCallStatus.CONFIRMING)
                && hospitalCall.getCaller() == CallCaller.AI && caller == CallCaller.PARAMEDIC;
        if (!handover && !canTransition(fromStatus, HospitalCallStatus.DIALING)) {
            throw new BusinessException(ErrorCode.INVALID_CALL_STATUS_TRANSITION,
                    String.format("DIALING으로 전이할 수 없습니다: %s", fromStatus));
        }

        hospitalCall.startDialing(caller);

        CallEvent event = new CallEvent(
                hospitalCall,
                fromStatus,
                HospitalCallStatus.DIALING,
                caller == CallCaller.AI ? CallEventReason.SCHEDULED : CallEventReason.DIRECT_CALL
        );
        callEventRepository.save(event);
        notifyHospital(hospitalCall);

        log.info("Call started dialing: callId={}, caller={}", hospitalCall.getId(), caller);
    }

    /**
     * AI 발신 요청이 실패한 호출을 NO_ANSWER로 끝낸다 (콜백이 오지 않아 DIALING에 남는 것 방지)
     * - 별도 스레드에서 불리므로 엔티티 대신 ID로 다시 조회한다
     */
    public void failAiDialing(Long callId) {
        hospitalCallRepository.findById(callId)
                .filter(call -> call.getStatus() == HospitalCallStatus.DIALING && call.getCaller() == CallCaller.AI)
                .ifPresent(call -> transition(call, HospitalCallStatus.NO_ANSWER, CallEventReason.AI_CALL_FAILED));
    }
}
