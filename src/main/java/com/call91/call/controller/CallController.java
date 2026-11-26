package com.call91.call.controller;

import com.call91.call.domain.HospitalCall;
import com.call91.call.dto.HospitalCallResponse;
import com.call91.call.dto.RecordCallResultRequest;
import com.call91.call.dto.SelectHospitalRequest;
import com.call91.call.service.CallService;
import com.call91.call.service.DirectCallService;
import com.call91.dispatch.domain.DispatchCallMode;
import com.call91.dispatch.service.DispatchService;
import com.call91.global.web.CurrentParamedic;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@Tag(name = "Call", description = "병원 호출 관리 API")
@RestController
public class CallController {

    private final CallService callService;
    private final DirectCallService directCallService;
    private final DispatchService dispatchService;

    public CallController(CallService callService,
                         DirectCallService directCallService,
                         DispatchService dispatchService) {
        this.callService = callService;
        this.directCallService = directCallService;
        this.dispatchService = dispatchService;
    }

    @Operation(summary = "병원 호출 시작", description = "KTAS 정책에 따라 병원 호출을 시작합니다")
    @PostMapping("/api/dispatches/{dispatchId}/calls/start")
    public void startCalls(
            @Parameter(description = "출동 ID") @PathVariable Long dispatchId,
            @Parameter(hidden = true) @CurrentParamedic Long paramedicId
    ) {
        callService.startCalling(dispatchId, DispatchCallMode.AI);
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
        List<HospitalCall> calls = callService.getCalls(dispatchId);

        return calls.stream()
                .map(call -> new HospitalCallResponse(
                        call.getId(),
                        call.getDispatch().getId(),
                        call.getHospital().getId(),
                        call.getHospital().getName(),
                        call.getStatus(),
                        call.getCaller(),
                        call.getSequenceNo(),
                        call.getDistanceKm(),
                        call.getEtaMin(),
                        call.getCalledAt(),
                        call.getRespondedAt(),
                        call.getWaitUntil()
                ))
                .collect(Collectors.toList());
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
        directCallService.startDirectCall(callId);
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
        directCallService.recordCallResult(callId, request.result());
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
        callService.cancelAllCalls(dispatchId);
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
        HospitalCall selectedCall = callService.getCall(request.hospitalCallId());
        dispatchService.selectHospital(dispatchId, selectedCall.getHospital().getId());
    }
}
