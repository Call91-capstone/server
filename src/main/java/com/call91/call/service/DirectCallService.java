package com.call91.call.service;

import com.call91.ai.AiClient;
import com.call91.call.domain.CallCaller;
import com.call91.call.domain.CallEventReason;
import com.call91.call.domain.HospitalCall;
import com.call91.call.domain.HospitalCallStatus;
import com.call91.call.repository.HospitalCallRepository;
import com.call91.global.error.BusinessException;
import com.call91.global.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 직접 전화 서비스
 * - AI 발신 중단
 * - 직접 통화 결과 기록
 */
@Service
@Transactional
public class DirectCallService {

    private static final Logger log = LoggerFactory.getLogger(DirectCallService.class);

    private final HospitalCallRepository hospitalCallRepository;
    private final CallStateMachine callStateMachine;
    private final AiClient aiClient;

    public DirectCallService(HospitalCallRepository hospitalCallRepository,
                            CallStateMachine callStateMachine,
                            AiClient aiClient) {
        this.hospitalCallRepository = hospitalCallRepository;
        this.callStateMachine = callStateMachine;
        this.aiClient = aiClient;
    }

    /**
     * 직접 전화 시작
     * - AI 발신 중단 요청
     * - caller = PARAMEDIC 설정
     * - connectedAt 기록
     *
     * @param callId 호출 ID
     */
    public void startDirectCall(Long callId) {
        HospitalCall hospitalCall = hospitalCallRepository.findById(callId)
                .orElseThrow(() -> new BusinessException(ErrorCode.HOSPITAL_CALL_NOT_FOUND));

        // QUEUED나 DIALING 상태에서만 직접 전화 가능
        if (hospitalCall.getStatus() != HospitalCallStatus.QUEUED &&
            hospitalCall.getStatus() != HospitalCallStatus.DIALING) {
            throw new BusinessException(ErrorCode.INVALID_CALL_STATUS_TRANSITION,
                    "직접 전화는 QUEUED 또는 DIALING 상태에서만 가능합니다.");
        }

        // AI 발신 중단 요청
        if (hospitalCall.getCaller() == CallCaller.AI) {
            aiClient.cancelCall(callId)
                    .doOnError(e -> log.error("Failed to cancel AI call: callId={}", callId))
                    .subscribe();
        }

        // DIALING 상태로 전이 (caller = PARAMEDIC)
        callStateMachine.startDialing(hospitalCall, CallCaller.PARAMEDIC);

        // 직접 통화 시작 시각 기록
        hospitalCall.recordDirectCall();

        log.info("Direct call started: callId={}, hospitalName={}",
                callId, hospitalCall.getHospital().getName());
    }

    /**
     * 직접 통화 결과 기록
     * - ACCEPTED, REJECTED, DOCTOR_CHECKING 중 하나
     *
     * @param callId 호출 ID
     * @param result 통화 결과 (ACCEPTED, REJECTED, DOCTOR_CHECKING)
     */
    public void recordCallResult(Long callId, String result) {
        HospitalCall hospitalCall = hospitalCallRepository.findById(callId)
                .orElseThrow(() -> new BusinessException(ErrorCode.HOSPITAL_CALL_NOT_FOUND));

        // 직접 통화 종료 시각 기록
        hospitalCall.endDirectCall();

        // 통화 결과에 따라 상태 전이
        HospitalCallStatus toStatus = HospitalCallStatus.valueOf(result);

        switch (toStatus) {
            case ACCEPTED:
                callStateMachine.transition(hospitalCall, HospitalCallStatus.ACCEPTED,
                        CallEventReason.PARAMEDIC_RESULT);
                break;

            case REJECTED:
                callStateMachine.transition(hospitalCall, HospitalCallStatus.REJECTED,
                        CallEventReason.PARAMEDIC_RESULT);
                break;

            case DOCTOR_CHECKING:
                // 의사 확인 대기 시간 설정 (5분)
                LocalDateTime waitUntil = LocalDateTime.now().plusMinutes(5);
                hospitalCall.doctorChecking(waitUntil);
                callStateMachine.startDoctorChecking(hospitalCall, CallEventReason.PARAMEDIC_RESULT);
                break;

            default:
                throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE,
                        "유효하지 않은 통화 결과입니다: " + result);
        }

        log.info("Direct call result recorded: callId={}, result={}", callId, result);
    }

    /**
     * 직접 통화 종료 (통화 중 상태에서 종료만)
     *
     * @param callId 호출 ID
     */
    public void endDirectCall(Long callId) {
        HospitalCall hospitalCall = hospitalCallRepository.findById(callId)
                .orElseThrow(() -> new BusinessException(ErrorCode.HOSPITAL_CALL_NOT_FOUND));

        hospitalCall.endDirectCall();

        log.info("Direct call ended: callId={}", callId);
    }
}
