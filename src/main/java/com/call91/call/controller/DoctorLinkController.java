package com.call91.call.controller;

import com.call91.call.dto.DoctorDecisionRequest;
import com.call91.call.dto.DoctorLinkResponse;
import com.call91.call.service.HospitalDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

// 로그인 없음: 추측할 수 없는 토큰이 곧 권한이다 (시연 범위)
@Tag(name = "Doctor Link", description = "병원 문자·담당의 결정 링크 API")
@RestController
@RequestMapping("/api/links/{token}")
public class DoctorLinkController {

    private final HospitalDashboardService hospitalDashboardService;

    public DoctorLinkController(HospitalDashboardService hospitalDashboardService) {
        this.hospitalDashboardService = hospitalDashboardService;
    }

    @Operation(summary = "링크로 요청 보기", description = "없거나 만료된(결정 없이 끝난) 토큰은 404. 이미 결정됐으면 decided가 채워진다")
    @GetMapping
    public DoctorLinkResponse get(@PathVariable String token) {
        return hospitalDashboardService.getLink(token);
    }

    @Operation(summary = "링크로 수용 가능·불가 결정", description = "ACCEPTED | REJECTED. 이미 결정된 요청은 409")
    @PostMapping("/decision")
    public void decide(@PathVariable String token, @Valid @RequestBody DoctorDecisionRequest request) {
        hospitalDashboardService.decideByLink(token, request.decision(), request.name());
    }
}
