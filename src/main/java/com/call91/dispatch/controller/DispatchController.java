package com.call91.dispatch.controller;

import com.call91.dispatch.domain.Dispatch;
import com.call91.dispatch.domain.DispatchLocation;
import com.call91.dispatch.dto.CreateDispatchRequest;
import com.call91.dispatch.dto.DispatchResponse;
import com.call91.dispatch.dto.LocationResponse;
import com.call91.dispatch.dto.UpdateLocationRequest;
import com.call91.dispatch.service.DispatchService;
import com.call91.global.web.CurrentParamedic;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dispatches")
public class DispatchController {

    private final DispatchService dispatchService;

    public DispatchController(DispatchService dispatchService) {
        this.dispatchService = dispatchService;
    }

    /**
     * 출동 조회
     * GET /api/dispatches/{id}
     */
    @GetMapping("/{id}")
    public DispatchResponse getDispatch(@PathVariable Long id) {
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

    /**
     * 출동 시작
     * POST /api/dispatches
     */
    @PostMapping
    public DispatchResponse createDispatch(
            @CurrentParamedic Long paramedicId,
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

    /**
     * 구급차 GPS 위치 갱신 (선택 병원까지 남은 거리·시간 반환)
     * PUT /api/dispatches/{id}/location
     */
    @PutMapping("/{id}/location")
    public LocationResponse updateLocation(
            @PathVariable Long id,
            @CurrentParamedic Long paramedicId,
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

    /**
     * 출동 종료
     * POST /api/dispatches/{id}/close
     */
    @PostMapping("/{id}/close")
    public void closeDispatch(
            @PathVariable Long id,
            @CurrentParamedic Long paramedicId
    ) {
        dispatchService.closeDispatch(id);
    }
}
