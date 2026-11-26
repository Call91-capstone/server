package com.call91.paramedic.controller;

import com.call91.paramedic.dto.ParamedicInfoResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ParamedicController {

    // TODO: ParamedicService 주입 필요 (Service 레이어 완성 후)
    // private final ParamedicService paramedicService;

    /**
     * 대원 정보 조회 (로그인 없음, 앱 설정값으로 조회)
     * GET /api/me?paramedicId={id}
     */
    @GetMapping("/me")
    public ParamedicInfoResponse getParamedicInfo(@RequestParam Long paramedicId) {
        // TODO: Service 레이어 연결
        // return paramedicService.getParamedicInfo(paramedicId);
        throw new UnsupportedOperationException("Service layer not implemented yet");
    }
}
