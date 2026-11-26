package com.call91.call.controller;

import com.call91.call.dto.HospitalCallResponse;
import com.call91.call.dto.RecordCallResultRequest;
import com.call91.call.dto.SelectHospitalRequest;
import com.call91.global.web.CurrentParamedic;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class CallController {

    // TODO: CallService, CallPlanner, DirectCallService 주입 필요 (Service 레이어 완성 후)
    // private final CallService callService;

    /**
     * KTAS 정책대로 병원 호출 시작
     * POST /api/dispatches/{dispatchId}/calls/start
     */
    @PostMapping("/api/dispatches/{dispatchId}/calls/start")
    public void startCalls(
            @PathVariable Long dispatchId,
            @CurrentParamedic Long paramedicId
    ) {
        // TODO: Service 레이어 연결
        // callService.startCalls(dispatchId, paramedicId);
        throw new UnsupportedOperationException("Service layer not implemented yet");
    }

    /**
     * 병원별 호출 상태 조회 (수락 병원 우선 정렬)
     * GET /api/dispatches/{dispatchId}/calls
     */
    @GetMapping("/api/dispatches/{dispatchId}/calls")
    public List<HospitalCallResponse> getCalls(
            @PathVariable Long dispatchId,
            @CurrentParamedic Long paramedicId
    ) {
        // TODO: Service 레이어 연결
        // return callService.getCalls(dispatchId, paramedicId);
        throw new UnsupportedOperationException("Service layer not implemented yet");
    }

    /**
     * 직접 전화 (해당 병원 AI 발신 중단)
     * POST /api/calls/{callId}/direct
     */
    @PostMapping("/api/calls/{callId}/direct")
    public void directCall(
            @PathVariable Long callId,
            @CurrentParamedic Long paramedicId
    ) {
        // TODO: Service 레이어 연결
        // directCallService.startDirectCall(callId, paramedicId);
        throw new UnsupportedOperationException("Service layer not implemented yet");
    }

    /**
     * 직접 통화 결과 기록 (탭 한 번으로 기록)
     * POST /api/calls/{callId}/result
     */
    @PostMapping("/api/calls/{callId}/result")
    public void recordCallResult(
            @PathVariable Long callId,
            @CurrentParamedic Long paramedicId,
            @Valid @RequestBody RecordCallResultRequest request
    ) {
        // TODO: Service 레이어 연결
        // callService.recordCallResult(callId, paramedicId, request);
        throw new UnsupportedOperationException("Service layer not implemented yet");
    }

    /**
     * 전체 호출 취소
     * DELETE /api/dispatches/{dispatchId}/calls
     */
    @DeleteMapping("/api/dispatches/{dispatchId}/calls")
    public void cancelAllCalls(
            @PathVariable Long dispatchId,
            @CurrentParamedic Long paramedicId
    ) {
        // TODO: Service 레이어 연결
        // callService.cancelAllCalls(dispatchId, paramedicId);
        throw new UnsupportedOperationException("Service layer not implemented yet");
    }

    /**
     * 병원 선택 (ACCEPTED 호출만 가능, 나머지 자동 취소)
     * POST /api/dispatches/{dispatchId}/select
     */
    @PostMapping("/api/dispatches/{dispatchId}/select")
    public void selectHospital(
            @PathVariable Long dispatchId,
            @CurrentParamedic Long paramedicId,
            @Valid @RequestBody SelectHospitalRequest request
    ) {
        // TODO: Service 레이어 연결
        // callService.selectHospital(dispatchId, paramedicId, request);
        throw new UnsupportedOperationException("Service layer not implemented yet");
    }
}
