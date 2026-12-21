package com.call91.paramedic.controller;

import com.call91.paramedic.dto.ParamedicInfoResponse;
import com.call91.paramedic.service.ParamedicService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ParamedicController {

    private final ParamedicService paramedicService;

    public ParamedicController(ParamedicService paramedicService) {
        this.paramedicService = paramedicService;
    }

    /**
     * 대원 정보 조회 (로그인 없음, 앱 설정값으로 조회)
     * GET /api/me?paramedicId={id}
     */
    @GetMapping("/me")
    public ParamedicInfoResponse getParamedicInfo(@RequestParam Long paramedicId) {
        return paramedicService.getParamedicInfo(paramedicId);
    }
}
