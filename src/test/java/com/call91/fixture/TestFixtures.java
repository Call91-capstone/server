package com.call91.fixture;

import com.call91.dispatch.dto.CreateDispatchRequest;
import com.call91.dispatch.dto.UpdateLocationRequest;
import com.call91.patient.dto.UpdatePatientRequest;

import java.util.Map;

/**
 * 테스트 데이터 Fixture
 * - 테스트에서 반복적으로 사용되는 DTO/요청 객체 생성
 */
public class TestFixtures {

    /**
     * 출동 생성 요청 - 기본값
     */
    public static CreateDispatchRequest createDispatchRequest() {
        return new CreateDispatchRequest(
                1L,          // teamId
                1L,          // paramedicId
                35.5,        // originLat (울산 북부)
                129.3        // originLng
        );
    }

    /**
     * 출동 생성 요청 - 커스텀
     */
    public static CreateDispatchRequest createDispatchRequest(
            Long teamId,
            Long paramedicId,
            Double lat,
            Double lng
    ) {
        return new CreateDispatchRequest(
                teamId,
                paramedicId,
                lat,
                lng
        );
    }

    /**
     * 위치 업데이트 요청 - 기본값
     */
    public static UpdateLocationRequest updateLocationRequest() {
        return new UpdateLocationRequest(35.6, 129.4);
    }

    /**
     * 환자 정보 업데이트 요청 - 기본값
     */
    public static UpdatePatientRequest updatePatientRequest() {
        return new UpdatePatientRequest(
                45,                         // age
                "M",                        // sex
                "흉통",                      // chiefComplaint
                "명료",                      // consciousness
                vitalSigns(),               // vitalSigns
                false,                      // cprInProgress
                "심근경색 의심",             // medications
                "없음",                      // surgeryHistory
                null,                       // onsetAt
                null                        // ktasLevel (AI 값 유지)
        );
    }

    /**
     * 생체징후 Map - 기본값
     */
    public static Map<String, Object> vitalSigns() {
        return Map.of(
                "bloodPressure", "120/80",
                "heartRate", 85,
                "respiratoryRate", 18,
                "temperature", 36.5,
                "oxygenSaturation", 98
        );
    }

    /**
     * 생체징후 Map - 중증 환자
     */
    public static Map<String, Object> criticalVitalSigns() {
        return Map.of(
                "bloodPressure", "180/110",
                "heartRate", 120,
                "respiratoryRate", 28,
                "temperature", 38.5,
                "oxygenSaturation", 88
        );
    }

    /**
     * 음성 텍스트 - 기본값
     */
    public static String voiceTranscript() {
        return "45세 남성 환자, 흉통 호소, 의식 명료, 혈압 120/80, 심박수 85";
    }

    /**
     * 음성 텍스트 - 중증
     */
    public static String criticalVoiceTranscript() {
        return "70세 남성 환자, 의식 저하, 호흡곤란, 혈압 180/110, 심박수 120, CPR 진행 중";
    }

    /**
     * AI 추출 응답 - 성공
     */
    public static Map<String, Object> aiExtractResponse(Integer ktasLevel, String category) {
        return Map.of(
                "ktasLevel", ktasLevel,
                "category", category,
                "items", Map.of(
                        "age", 45,
                        "sex", "M",
                        "chiefComplaint", "흉통",
                        "consciousness", "명료",
                        "bloodPressure", "120/80",
                        "heartRate", 85
                )
        );
    }
}
