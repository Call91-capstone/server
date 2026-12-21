package com.call91.call.service;

import com.call91.call.domain.HospitalCall;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// 병원 문자·담당의 링크 주소: 앱 웹의 /doctor 화면이 토큰으로 30-1·30-2 API를 부른다 (TOSS 30절)
@Component
public class DoctorLinks {

    private final String webBaseUrl;

    public DoctorLinks(@Value("${app.web-base-url:http://localhost:8081}") String webBaseUrl) {
        this.webBaseUrl = webBaseUrl;
    }

    public String url(HospitalCall call) {
        return webBaseUrl + "/doctor?t=" + call.getDecisionToken();
    }
}
