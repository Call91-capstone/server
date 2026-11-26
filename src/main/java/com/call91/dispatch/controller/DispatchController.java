package com.call91.dispatch.controller;

import com.call91.dispatch.domain.Dispatch;
import com.call91.dispatch.domain.DispatchLocation;
import com.call91.dispatch.dto.CreateDispatchRequest;
import com.call91.dispatch.dto.DispatchResponse;
import com.call91.dispatch.dto.LocationResponse;
import com.call91.dispatch.dto.UpdateLocationRequest;
import com.call91.dispatch.service.DispatchService;
import com.call91.global.web.CurrentParamedic;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Dispatch", description = "출동 관리 API")
@RestController
@RequestMapping("/api/dispatches")
public class DispatchController {

    private final DispatchService dispatchService;

    public DispatchController(DispatchService dispatchService) {
        this.dispatchService = dispatchService;
    }

    @Operation(summary = "출동 조회", description = "출동 ID로 출동 상세 정보를 조회합니다")
    @GetMapping("/{id}")
    public DispatchResponse getDispatch(
            @Parameter(description = "출동 ID") @PathVariable Long id) {
        Dispatch dispatch = dispatchService.getDispatch(id);

        return new DispatchResponse(
                dispatch.getId(),
                dispatch.getTeam().getId(),
                dispatch.getParamedic().getId(),
                dispatch.getKtasLevel(),
                dispatch.getEmergencyCategory() != null ? dispatch.getEmergencyCategory().name() : null,
                dispatch.getStatus(),
                dispatch.getOriginLat(),
                dispatch.getOriginLng(),
                dispatch.getSelectedHospital() != null ? dispatch.getSelectedHospital().getId() : null,
                dispatch.getStartedAt()
        );
    }

    @Operation(summary = "출동 생성", description = "새로운 출동을 시작합니다")
    @PostMapping
    public DispatchResponse createDispatch(
            @Parameter(hidden = true) @CurrentParamedic Long paramedicId,
            @Valid @RequestBody CreateDispatchRequest request
    ) {
        Dispatch dispatch = dispatchService.createDispatch(
                request.teamId(),
                request.paramedicId(),
                request.originLat(),
                request.originLng()
        );

        return new DispatchResponse(
                dispatch.getId(),
                dispatch.getTeam().getId(),
                dispatch.getParamedic().getId(),
                dispatch.getKtasLevel(),
                dispatch.getEmergencyCategory() != null ? dispatch.getEmergencyCategory().name() : null,
                dispatch.getStatus(),
                dispatch.getOriginLat(),
                dispatch.getOriginLng(),
                dispatch.getSelectedHospital() != null ? dispatch.getSelectedHospital().getId() : null,
                dispatch.getStartedAt()
        );
    }

    @Operation(summary = "위치 업데이트", description = "구급차 GPS 위치를 갱신하고 선택 병원까지 남은 거리/시간을 반환합니다")
    @PutMapping("/{id}/location")
    public LocationResponse updateLocation(
            @Parameter(description = "출동 ID") @PathVariable Long id,
            @Parameter(hidden = true) @CurrentParamedic Long paramedicId,
            @Valid @RequestBody UpdateLocationRequest request
    ) {
        DispatchLocation location = dispatchService.updateLocation(
                id,
                request.lat(),
                request.lng()
        );

        return new LocationResponse(
                location.getLat(),
                location.getLng(),
                location.getRemainingKm(),
                location.getEtaSec()
        );
    }

    @Operation(summary = "출동 종료", description = "출동을 종료합니다 (환자 정보 확정 및 병원 선택 필요)")
    @PostMapping("/{id}/close")
    public void closeDispatch(
            @Parameter(description = "출동 ID") @PathVariable Long id,
            @Parameter(hidden = true) @CurrentParamedic Long paramedicId
    ) {
        dispatchService.closeDispatch(id);
    }
}
