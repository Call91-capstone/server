package com.call91.call.controller;

import com.call91.call.dto.HospitalRequestResponse;
import com.call91.call.dto.HospitalScreenResponseRequest;
import com.call91.call.service.HospitalDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// 로그인 없음: 병원 화면이 설정값(EXPO_PUBLIC_HOSPITAL_ID)으로 병원을 정한다 (시연 범위)
@Tag(name = "Hospital Dashboard", description = "병원(응급실) 대시보드 API")
@RestController
@RequestMapping("/api/hospitals/{hospitalId}")
public class HospitalDashboardController {

    private final HospitalDashboardService hospitalDashboardService;

    public HospitalDashboardController(HospitalDashboardService hospitalDashboardService) {
        this.hospitalDashboardService = hospitalDashboardService;
    }

    @Operation(summary = "이 병원에 온 요청 목록",
            description = "위급한 순(KTAS → 요청 시각). active=true면 진행 중(발신·수락 확인·의사 확인·수락·선택)만. "
                    + "바뀌면 /topic/hospitals/{hospitalId}로 {callId, dispatchId, status}를 보내니 받으면 다시 읽는다")
    @GetMapping("/requests")
    public List<HospitalRequestResponse> getRequests(@PathVariable Long hospitalId,
                                                     @RequestParam(defaultValue = "true") boolean active) {
        return hospitalDashboardService.getRequests(hospitalId, active);
    }

    @Operation(summary = "병원 화면 응답", description = "ACCEPTED | DOCTOR_CHECKING | REJECTED. AI가 통화 중이면 그 통화는 끊는다")
    @PostMapping("/calls/{callId}/response")
    public void respond(@PathVariable Long hospitalId, @PathVariable Long callId,
                        @Valid @RequestBody HospitalScreenResponseRequest request) {
        hospitalDashboardService.respond(hospitalId, callId, request.result(), request.acceptor());
    }
}
