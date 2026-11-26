package com.call91.patient.controller;

import com.call91.global.web.CurrentParamedic;
import com.call91.patient.dto.PatientInfoResponse;
import com.call91.patient.dto.UpdatePatientRequest;
import com.call91.patient.dto.VoiceUploadRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dispatches/{dispatchId}")
public class PatientController {

    // TODO: PatientService 주입 필요 (Service 레이어 완성 후)
    // private final PatientService patientService;

    /**
     * 음성 업로드 → AI 항목 추출, 빠진 항목 반환
     * POST /api/dispatches/{dispatchId}/voice
     */
    @PostMapping("/voice")
    public PatientInfoResponse uploadVoice(
            @PathVariable Long dispatchId,
            @CurrentParamedic Long paramedicId,
            @Valid @RequestBody VoiceUploadRequest request
    ) {
        // TODO: Service 레이어 연결
        // return patientService.extractPatientInfo(dispatchId, paramedicId, request);
        throw new UnsupportedOperationException("Service layer not implemented yet");
    }

    /**
     * 대원이 확인·수정 후 환자 정보 확정
     * PUT /api/dispatches/{dispatchId}/patient
     */
    @PutMapping("/patient")
    public PatientInfoResponse updatePatientInfo(
            @PathVariable Long dispatchId,
            @CurrentParamedic Long paramedicId,
            @Valid @RequestBody UpdatePatientRequest request
    ) {
        // TODO: Service 레이어 연결
        // return patientService.updatePatientInfo(dispatchId, paramedicId, request);
        throw new UnsupportedOperationException("Service layer not implemented yet");
    }
}
