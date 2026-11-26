package com.call91.record.controller;

import com.call91.global.web.CurrentHospitalStaff;
import com.call91.record.dto.CreateArrivalRecordRequest;
import com.call91.record.service.RecordService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dispatches/{dispatchId}")
public class RecordController {

    private final RecordService recordService;

    public RecordController(RecordService recordService) {
        this.recordService = recordService;
    }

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
        recordService.recordArrival(
                dispatchId,
                hospitalStaffId,
                request.actualKtasLevel(),
                request.actualCondition(),
                request.mismatch(),
                request.note()
        );
    }
}
