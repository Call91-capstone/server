package com.call91.call.controller;

import com.call91.ai.dto.CallResultCallback;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal")
public class InternalController {

    // TODO: CallService 주입 필요 (Service 레이어 완성 후)
    // private final CallService callService;

    /**
     * AI → 서버 콜백: 병원 호출 결과 (응답 4종 분류)
     * POST /internal/ai/call-result
     *
     * result: ACCEPTED | REJECTED | DOCTOR_CHECKING | NO_ANSWER
     */
    @PostMapping("/ai/call-result")
    public void handleCallResult(@Valid @RequestBody CallResultCallback callback) {
        // TODO: Service 레이어 연결
        // callService.handleAiCallResult(callback);
        throw new UnsupportedOperationException("Service layer not implemented yet");
    }
}
