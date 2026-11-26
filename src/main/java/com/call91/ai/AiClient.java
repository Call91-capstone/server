package com.call91.ai;

import com.call91.ai.dto.CallRequest;
import com.call91.ai.dto.ExtractRequest;
import com.call91.ai.dto.ExtractResponse;
import com.call91.global.error.BusinessException;
import com.call91.global.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;

/**
 * AI 서버 연동 클라이언트
 * - 음성 → 항목 추출
 * - 병원 발신
 * - 발신 중단
 */
@Service
public class AiClient {

    private static final Logger log = LoggerFactory.getLogger(AiClient.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    private final WebClient aiWebClient;

    public AiClient(@Qualifier("aiWebClient") WebClient aiWebClient) {
        this.aiWebClient = aiWebClient;
    }

    /**
     * 음성 텍스트에서 환자 정보 추출
     *
     * @param transcript 음성 텍스트
     * @return AI 추출 결과
     */
    public Mono<ExtractResponse> extractPatientInfo(String transcript) {
        ExtractRequest request = new ExtractRequest(transcript);

        return aiWebClient.post()
                .uri("/extract")
                .bodyValue(request)
                .retrieve()
                .bodyToMono(ExtractResponse.class)
                .timeout(TIMEOUT)
                .doOnSuccess(response -> log.info("AI extraction successful: ktasLevel={}, category={}",
                        response.getKtasLevel(), response.getCategory()))
                .doOnError(error -> log.error("AI extraction failed: {}", error.getMessage()))
                .onErrorMap(e -> new BusinessException(ErrorCode.AI_EXTRACTION_FAILED,
                        "환자 정보 추출에 실패했습니다: " + e.getMessage()));
    }

    /**
     * 병원 발신 요청
     *
     * @param request 발신 요청 (callId, hospitalPhone, script)
     * @return Void
     */
    public Mono<Void> makeCall(CallRequest request) {
        return aiWebClient.post()
                .uri("/call")
                .bodyValue(request)
                .retrieve()
                .bodyToMono(Void.class)
                .timeout(TIMEOUT)
                .doOnSuccess(v -> log.info("AI call initiated: callId={}, phone={}",
                        request.getCallId(), request.getHospitalPhone()))
                .doOnError(error -> log.error("AI call failed: callId={}, error={}",
                        request.getCallId(), error.getMessage()))
                .onErrorMap(e -> new BusinessException(ErrorCode.AI_SERVER_ERROR,
                        "병원 발신 요청에 실패했습니다: " + e.getMessage()));
    }

    /**
     * 발신 중단 요청 (직접 전화 / 다른 병원 선택 / 전체 취소)
     *
     * @param callId 호출 ID
     * @return Void
     */
    public Mono<Void> cancelCall(Long callId) {
        return aiWebClient.post()
                .uri("/call/{callId}/cancel", callId)
                .retrieve()
                .bodyToMono(Void.class)
                .timeout(TIMEOUT)
                .doOnSuccess(v -> log.info("AI call cancelled: callId={}", callId))
                .doOnError(error -> log.error("AI call cancellation failed: callId={}, error={}",
                        callId, error.getMessage()))
                .onErrorMap(e -> new BusinessException(ErrorCode.AI_SERVER_ERROR,
                        "발신 중단 요청에 실패했습니다: " + e.getMessage()));
    }
}
