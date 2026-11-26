package com.call91.ai;

import com.call91.ai.dto.CallRequest;
import com.call91.ai.dto.ExtractRequest;
import com.call91.ai.dto.ExtractResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;

@Component
public class AiClient {

    private static final Logger logger = LoggerFactory.getLogger(AiClient.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    private final WebClient aiWebClient;

    public AiClient(WebClient aiWebClient) {
        this.aiWebClient = aiWebClient;
    }

    /**
     * AI 서버에 음성 텍스트를 보내 환자 정보를 추출합니다.
     */
    public Mono<ExtractResponse> extractPatientInfo(String transcript) {
        logger.info("AI 서버로 환자 정보 추출 요청: transcript length={}", transcript.length());

        return aiWebClient.post()
                .uri("/extract")
                .bodyValue(new ExtractRequest(transcript))
                .retrieve()
                .bodyToMono(ExtractResponse.class)
                .timeout(TIMEOUT)
                .doOnSuccess(response -> logger.info("AI 환자 정보 추출 성공: ktasLevel={}", response.ktasLevel()))
                .doOnError(error -> logger.error("AI 환자 정보 추출 실패", error));
    }

    /**
     * AI 서버에 병원 발신 요청을 보냅니다.
     */
    public Mono<Void> callHospital(CallRequest request) {
        logger.info("AI 서버로 병원 발신 요청: callId={}, phone={}", request.callId(), request.hospitalPhone());

        return aiWebClient.post()
                .uri("/call")
                .bodyValue(request)
                .retrieve()
                .bodyToMono(Void.class)
                .timeout(TIMEOUT)
                .doOnSuccess(v -> logger.info("AI 병원 발신 요청 성공: callId={}", request.callId()))
                .doOnError(error -> logger.error("AI 병원 발신 요청 실패: callId={}", request.callId(), error));
    }

    /**
     * AI 서버에 병원 발신 중단 요청을 보냅니다.
     */
    public Mono<Void> cancelCall(Long callId) {
        logger.info("AI 서버로 병원 발신 중단 요청: callId={}", callId);

        return aiWebClient.post()
                .uri("/call/{callId}/cancel", callId)
                .retrieve()
                .bodyToMono(Void.class)
                .timeout(TIMEOUT)
                .doOnSuccess(v -> logger.info("AI 병원 발신 중단 성공: callId={}", callId))
                .doOnError(error -> logger.error("AI 병원 발신 중단 실패: callId={}", callId, error));
    }
}
