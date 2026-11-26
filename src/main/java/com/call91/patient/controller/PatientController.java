package com.call91.patient.controller;

import com.call91.global.web.CurrentParamedic;
import com.call91.patient.domain.PatientRecord;
import com.call91.patient.dto.UpdatePatientRequest;
import com.call91.patient.dto.VoiceUploadRequest;
import com.call91.patient.dto.VoiceUploadResponse;
import com.call91.patient.service.PatientService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Patient", description = "환자 정보 관리 API")
@RestController
@RequestMapping("/api/dispatches/{dispatchId}")
public class PatientController {

    private final PatientService patientService;

    public PatientController(PatientService patientService) {
        this.patientService = patientService;
    }

    /**
     * 환자 정보 조회
     * GET /api/dispatches/{dispatchId}/patient
     */
    @GetMapping("/patient")
    public PatientRecord getPatientInfo(@PathVariable Long dispatchId) {
        return patientService.getPatientInfo(dispatchId);
    }

    /**
     * 음성 업로드 → AI 항목 추출, 빠진 항목 반환
     * POST /api/dispatches/{dispatchId}/voice
     */
    @PostMapping("/voice")
    public VoiceUploadResponse uploadVoice(
            @PathVariable Long dispatchId,
            @CurrentParamedic Long paramedicId,
            @Valid @RequestBody VoiceUploadRequest request
    ) {
        return patientService.processVoice(dispatchId, request.transcript());
    }

    /**
     * 대원이 확인·수정 후 환자 정보 확정
     * PUT /api/dispatches/{dispatchId}/patient
     */
    @PutMapping("/patient")
    public void updatePatientInfo(
            @PathVariable Long dispatchId,
            @CurrentParamedic Long paramedicId,
            @Valid @RequestBody UpdatePatientRequest request
    ) {
        patientService.confirmPatientInfo(dispatchId, request);
    }
}
