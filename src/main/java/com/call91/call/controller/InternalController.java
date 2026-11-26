package com.call91.call.controller;

import com.call91.ai.dto.CallResultCallback;
import com.call91.call.domain.CallEventReason;
import com.call91.call.domain.HospitalCall;
import com.call91.call.domain.HospitalCallStatus;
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

@RestController
@RequestMapping("/internal")
@Transactional
public class InternalController {

    private static final Logger log = LoggerFactory.getLogger(InternalController.class);

    private final HospitalCallRepository hospitalCallRepository;
    private final CallStateMachine callStateMachine;

    public InternalController(HospitalCallRepository hospitalCallRepository,
                             CallStateMachine callStateMachine) {
        this.hospitalCallRepository = hospitalCallRepository;
        this.callStateMachine = callStateMachine;
    }

    /**
     * AI → 서버 콜백: 병원 호출 결과 (응답 4종 분류)
     * POST /internal/ai/call-result
     *
     * result: ACCEPTED | REJECTED | DOCTOR_CHECKING | NO_ANSWER
     */
    @PostMapping("/ai/call-result")
    public void handleCallResult(@Valid @RequestBody CallResultCallback callback) {
        HospitalCall call = hospitalCallRepository.findById(callback.callId())
                .orElseThrow(() -> new BusinessException(ErrorCode.ENTITY_NOT_FOUND,
                        "호출을 찾을 수 없습니다."));

        // 결과 문자열을 상태로 변환
        HospitalCallStatus toStatus = HospitalCallStatus.valueOf(callback.result());

        // 상태 전이
        callStateMachine.transition(call, toStatus, CallEventReason.AI_RESULT);

        // 녹취 정보 저장
        call.updateCallResult(callback.transcript(), callback.recordingUrl());

        log.info("AI call result received: callId={}, result={}", callback.callId(), callback.result());
    }
}
