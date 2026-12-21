package com.call91.global.error;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    // Common
    INVALID_INPUT_VALUE(HttpStatus.BAD_REQUEST, "C001", "입력값이 올바르지 않습니다."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "C002", "지원하지 않는 HTTP 메서드입니다."),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "C003", "서버 내부 오류가 발생했습니다."),
    INVALID_TYPE_VALUE(HttpStatus.BAD_REQUEST, "C004", "입력 타입이 올바르지 않습니다."),
    ENTITY_NOT_FOUND(HttpStatus.NOT_FOUND, "C005", "요청한 리소스를 찾을 수 없습니다."),
    CONCURRENT_UPDATE(HttpStatus.CONFLICT, "C006", "다른 요청이 먼저 상태를 바꿨습니다. 다시 시도해 주세요."),

    // Team & Paramedic
    TEAM_NOT_FOUND(HttpStatus.NOT_FOUND, "T001", "구급대를 찾을 수 없습니다."),
    PARAMEDIC_NOT_FOUND(HttpStatus.NOT_FOUND, "P001", "구급대원을 찾을 수 없습니다."),

    // Hospital
    HOSPITAL_NOT_FOUND(HttpStatus.NOT_FOUND, "H001", "병원을 찾을 수 없습니다."),
    HOSPITAL_NOT_ACTIVE(HttpStatus.BAD_REQUEST, "H002", "운영 중이지 않은 병원입니다."),
    NO_AVAILABLE_HOSPITAL(HttpStatus.NOT_FOUND, "H003", "호출 가능한 병원이 없습니다."),

    // Dispatch
    DISPATCH_NOT_FOUND(HttpStatus.NOT_FOUND, "D001", "출동을 찾을 수 없습니다."),
    DISPATCH_ALREADY_CLOSED(HttpStatus.BAD_REQUEST, "D002", "이미 종료된 출동입니다."),
    DISPATCH_STATUS_INVALID(HttpStatus.BAD_REQUEST, "D003", "출동 상태가 올바르지 않습니다."),
    PATIENT_NOT_CONFIRMED(HttpStatus.BAD_REQUEST, "D004", "환자 정보가 확정되지 않았습니다."),

    // Hospital Call
    HOSPITAL_CALL_NOT_FOUND(HttpStatus.NOT_FOUND, "HC001", "병원 호출을 찾을 수 없습니다."),
    HOSPITAL_CALL_ALREADY_EXISTS(HttpStatus.CONFLICT, "HC002", "이미 호출한 병원입니다."),
    INVALID_CALL_STATUS_TRANSITION(HttpStatus.BAD_REQUEST, "HC003", "허용되지 않은 호출 상태 전이입니다."),
    ONLY_ACCEPTED_CAN_BE_SELECTED(HttpStatus.BAD_REQUEST, "HC004", "수락 상태의 병원만 선택할 수 있습니다."),
    NO_HOSPITAL_SELECTED(HttpStatus.BAD_REQUEST, "HC005", "선택된 병원이 없습니다."),
    CALL_ALREADY_DECIDED(HttpStatus.CONFLICT, "HC006", "이미 결정된 요청이에요."),
    DECISION_LINK_NOT_FOUND(HttpStatus.NOT_FOUND, "HC007", "없거나 만료된 링크예요."),

    // Record
    ARRIVAL_ALREADY_RECORDED(HttpStatus.CONFLICT, "R001", "이미 도착 기록이 있습니다."),

    // Call Policy
    CALL_POLICY_NOT_FOUND(HttpStatus.NOT_FOUND, "CP001", "KTAS 호출 정책을 찾을 수 없습니다."),

    // AI
    AI_SERVER_ERROR(HttpStatus.SERVICE_UNAVAILABLE, "AI001", "AI 서버 오류가 발생했습니다."),
    AI_EXTRACTION_FAILED(HttpStatus.BAD_REQUEST, "AI002", "환자 정보 추출에 실패했습니다."),

    // WebSocket
    WEBSOCKET_CONNECTION_ERROR(HttpStatus.BAD_REQUEST, "WS001", "WebSocket 연결 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;

    ErrorCode(HttpStatus status, String code, String message) {
        this.status = status;
        this.code = code;
        this.message = message;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
