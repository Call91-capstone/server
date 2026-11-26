package com.call91.dispatch.controller;

import com.call91.dispatch.dto.CreateDispatchRequest;
import com.call91.dispatch.dto.DispatchResponse;
import com.call91.dispatch.dto.LocationResponse;
import com.call91.dispatch.dto.UpdateLocationRequest;
import com.call91.global.web.CurrentParamedic;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dispatches")
public class DispatchController {

    // TODO: DispatchService 주입 필요 (Service 레이어 완성 후)
    // private final DispatchService dispatchService;

    /**
     * 출동 시작
     * POST /api/dispatches
     */
    @PostMapping
    public DispatchResponse createDispatch(
            @CurrentParamedic Long paramedicId,
            @Valid @RequestBody CreateDispatchRequest request
    ) {
        // TODO: Service 레이어 연결
        // return dispatchService.createDispatch(paramedicId, request);
        throw new UnsupportedOperationException("Service layer not implemented yet");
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
        // TODO: Service 레이어 연결
        // return dispatchService.updateLocation(id, paramedicId, request);
        throw new UnsupportedOperationException("Service layer not implemented yet");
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
        // TODO: Service 레이어 연결
        // dispatchService.closeDispatch(id, paramedicId);
        throw new UnsupportedOperationException("Service layer not implemented yet");
    }
}
