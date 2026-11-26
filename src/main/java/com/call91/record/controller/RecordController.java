package com.call91.record.controller;

import com.call91.global.web.CurrentHospitalStaff;
import com.call91.record.dto.CreateArrivalRecordRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dispatches/{dispatchId}")
public class RecordController {

    // TODO: RecordService 주입 필요 (Service 레이어 완성 후)
    // private final RecordService recordService;

    /**
     * 도착 후 실제 상태 기록 (병원 담당자용)
     * POST /api/dispatches/{dispatchId}/arrival
     */
    @PostMapping("/arrival")
    public void createArrivalRecord(
            @PathVariable Long dispatchId,
            @CurrentHospitalStaff Long hospitalStaffId,
            @Valid @RequestBody CreateArrivalRecordRequest request
    ) {
        // TODO: Service 레이어 연결
        // recordService.createArrivalRecord(dispatchId, hospitalStaffId, request);
        throw new UnsupportedOperationException("Service layer not implemented yet");
    }
}
