package com.call91.patient.controller;

import com.call91.global.error.BusinessException;
import com.call91.global.error.ErrorCode;
import com.call91.global.web.CurrentParamedic;
import com.call91.patient.domain.PatientRecord;
import com.call91.patient.dto.UpdatePatientRequest;
import com.call91.patient.dto.VoiceUploadRequest;
import com.call91.patient.dto.VitalSignResponse;
import com.call91.patient.dto.VoiceUploadResponse;
import com.call91.patient.service.PatientService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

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
    @PostMapping(value = "/voice", consumes = MediaType.APPLICATION_JSON_VALUE)
    public VoiceUploadResponse uploadVoice(
            @PathVariable Long dispatchId,
            @CurrentParamedic Long paramedicId,
            @Valid @RequestBody VoiceUploadRequest request
    ) {
        return patientService.processVoice(dispatchId, request.transcript());
    }

    /**
     * 녹음 파일 업로드 → AI 음성 인식·항목 추출 (같은 경로, multipart면 이쪽)
     * POST /api/dispatches/{dispatchId}/voice  (form-data: audio=WAV 파일)
     */
    @PostMapping(value = "/voice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public VoiceUploadResponse uploadVoiceAudio(
            @PathVariable Long dispatchId,
            @CurrentParamedic Long paramedicId,
            @RequestPart("audio") MultipartFile audio
    ) throws IOException {
        if (audio.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "녹음 파일이 비어 있습니다.");
        }
        return patientService.processVoiceAudio(dispatchId, audio.getBytes());
    }

    /**
     * 이송 중 활력징후 다시 말하기 (녹음) → 활력징후만 한 줄 추가
     * POST /api/dispatches/{dispatchId}/vitals/voice  (form-data: audio)
     */
    @PostMapping(value = "/vitals/voice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public VitalSignResponse uploadVitalsVoice(
            @PathVariable Long dispatchId,
            @CurrentParamedic Long paramedicId,
            @RequestPart("audio") MultipartFile audio
    ) throws IOException {
        if (audio.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "녹음 파일이 비어 있습니다.");
        }
        return patientService.recordVitalsFromAudio(dispatchId, audio.getBytes());
    }

    /**
     * 활력징후 기록 (시간순, 그래프용)
     * GET /api/dispatches/{dispatchId}/vitals
     */
    @GetMapping("/vitals")
    public List<VitalSignResponse> getVitals(@PathVariable Long dispatchId) {
        return patientService.getVitals(dispatchId);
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
