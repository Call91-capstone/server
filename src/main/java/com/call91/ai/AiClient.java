package com.call91.ai;

import com.call91.ai.dto.CallRequest;
import com.call91.ai.dto.ExtractRequest;
import com.call91.ai.dto.ExtractResponse;
import com.call91.global.error.BusinessException;
import com.call91.global.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientResponseException;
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

    public AiClient(WebClient aiWebClient) {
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
                        response.ktasLevel(), response.category()))
                .doOnError(error -> log.error("AI extraction failed: {}", error.getMessage()))
                .onErrorMap(AiClient::extractionError);
    }

    // AI가 입력을 거부(4xx)하면 400, AI 서버 오류·무응답이면 503
    private static BusinessException extractionError(Throwable e) {
        if (e instanceof WebClientResponseException w && w.getStatusCode().is4xxClientError()) {
            return new BusinessException(ErrorCode.AI_EXTRACTION_FAILED,
                    "환자 정보 추출에 실패했습니다: " + e.getMessage());
        }
        return new BusinessException(ErrorCode.AI_SERVER_ERROR,
                "AI 서버 오류로 환자 정보를 추출하지 못했습니다: " + e.getMessage());
    }

    /**
     * 녹음 파일에서 환자 정보 추출 (AI가 음성 인식 후 /extract와 같은 결과 + transcript)
     *
     * @param audio WAV 녹음 바이트
     * @return AI 추출 결과
     */
    public Mono<ExtractResponse> extractFromAudio(byte[] audio) {
        return aiWebClient.post()
                .uri("/extract/audio")
                .contentType(MediaType.parseMediaType("audio/wav")) // 기본 헤더 application/json 덮어쓰기
                .bodyValue(audio)
                .retrieve()
                .bodyToMono(ExtractResponse.class)
                .timeout(TIMEOUT)
                .doOnSuccess(response -> log.info("AI audio extraction successful: ktasLevel={}, category={}",
                        response.ktasLevel(), response.category()))
                .doOnError(error -> log.error("AI audio extraction failed: {}", error.getMessage()))
                .onErrorMap(e -> e instanceof WebClientResponseException w
                                && w.getStatusCode().value() == HttpStatus.SERVICE_UNAVAILABLE.value()
                        ? new BusinessException(ErrorCode.AI_SERVER_ERROR,
                                "AI 음성 인식을 사용할 수 없습니다. 글자로 입력해 주세요.")
                        : extractionError(e));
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
                        request.callId(), request.hospitalPhone()))
                .doOnError(error -> log.error("AI call failed: callId={}, error={}",
                        request.callId(), error.getMessage()))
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
