package com.call91.call.controller;

import com.call91.ai.dto.CallResultCallback;
import com.call91.call.domain.CallCaller;
import com.call91.call.domain.CallEventReason;
import com.call91.call.domain.HospitalCall;
import com.call91.call.domain.HospitalCallStatus;
import com.call91.call.repository.CallEventRepository;
import com.call91.call.repository.HospitalCallRepository;
import com.call91.call.service.CallStateMachine;
import com.call91.global.error.BusinessException;
import com.call91.global.error.ErrorCode;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.EnumSet;
import java.util.Set;

@RestController
@RequestMapping("/internal")
@Transactional
public class InternalController {

    private static final Logger log = LoggerFactory.getLogger(InternalController.class);

    // AI가 콜백으로 보낼 수 있는 결과 (DIALING·CANCELLED·SELECTED는 Backend만 정한다)
    private static final Set<HospitalCallStatus> AI_RESULTS = EnumSet.of(
            HospitalCallStatus.ACCEPTED, HospitalCallStatus.REJECTED,
            HospitalCallStatus.DOCTOR_CHECKING, HospitalCallStatus.CONFIRMING, HospitalCallStatus.NO_ANSWER);

    private static final Set<HospitalCallStatus> FINISHED = EnumSet.of(
            HospitalCallStatus.REJECTED, HospitalCallStatus.NO_ANSWER,
            HospitalCallStatus.CANCELLED, HospitalCallStatus.SELECTED);

    private final HospitalCallRepository hospitalCallRepository;
    private final CallStateMachine callStateMachine;
    private final CallEventRepository callEventRepository;

    public InternalController(HospitalCallRepository hospitalCallRepository,
                             CallStateMachine callStateMachine,
                             CallEventRepository callEventRepository) {
        this.hospitalCallRepository = hospitalCallRepository;
        this.callStateMachine = callStateMachine;
        this.callEventRepository = callEventRepository;
    }

    /**
     * AI → 서버 콜백: 병원 호출 결과 (응답 4종 분류)
     * POST /internal/ai/call-result
     *
     * result: ACCEPTED | REJECTED | DOCTOR_CHECKING | CONFIRMING | NO_ANSWER
     */
    @PostMapping("/ai/call-result")
    public void handleCallResult(@Valid @RequestBody CallResultCallback callback) {
        HospitalCall call = hospitalCallRepository.findById(callback.callId())
                .orElseThrow(() -> new BusinessException(ErrorCode.ENTITY_NOT_FOUND,
                        "호출을 찾을 수 없습니다."));

        // 결과 문자열을 상태로 변환
        HospitalCallStatus toStatus = HospitalCallStatus.valueOf(callback.result());
        if (!AI_RESULTS.contains(toStatus)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE,
                    "AI 콜백 결과는 ACCEPTED, REJECTED, DOCTOR_CHECKING, CONFIRMING, NO_ANSWER만 허용됩니다: " + toStatus);
        }

        // 병원이 대시보드 화면이나 담당의 링크로 이미 답한 호출: AI 통화는 끊었으므로 그 뒤 콜백은 그 응답을 덮지 않는다
        if (callEventRepository.existsByHospitalCallIdAndReasonIn(call.getId(),
                EnumSet.of(CallEventReason.HOSPITAL_SCREEN, CallEventReason.DOCTOR_LINK))) {
            log.warn("AI callback ignored after hospital screen/link response: callId={}, status={}, result={}",
                    call.getId(), call.getStatus(), toStatus);
            return;
        }

        // 수락 확정 뒤 AI가 수락자 이름·직책을 받아 같은 ACCEPTED를 한 번 더 보낸다. 대원이 이미 선택했어도 수락자는 남긴다
        if (toStatus == HospitalCallStatus.ACCEPTED && call.getCaller() == CallCaller.AI
                && (call.getStatus() == HospitalCallStatus.ACCEPTED || call.getStatus() == HospitalCallStatus.SELECTED)) {
            call.updateCallResult(callback.transcript(), callback.recordingUrl(),
                    callback.acceptor(), callback.spokenScript());
            log.info("Acceptor received: callId={}, status={}", call.getId(), call.getStatus());
            return;
        }

        // 이미 끝난 호출(취소·선택·Backend 시간 초과 등)에 늦게 도착한 콜백은 정상 상황이다 (오류로 보지 않음)
        if (FINISHED.contains(call.getStatus())) {
            log.warn("Late AI callback ignored: callId={}, status={}, result={}",
                    call.getId(), call.getStatus(), toStatus);
            return;
        }

        // 대원이 직접 전화로 넘겨받은 호출이면, AI 취소 전에 보냈거나 취소로 생긴 콜백이므로 무시한다
        if (call.getCaller() == CallCaller.PARAMEDIC) {
            log.warn("AI callback ignored for paramedic call: callId={}, status={}, result={}",
                    call.getId(), call.getStatus(), toStatus);
            return;
        }

        // 상태 전이
        callStateMachine.transition(call, toStatus, CallEventReason.AI_RESULT);

        // 녹취 정보 저장
        call.updateCallResult(callback.transcript(), callback.recordingUrl(),
                callback.acceptor(), callback.spokenScript());

        log.info("AI call result received: callId={}, result={}", callback.callId(), callback.result());
    }
}
