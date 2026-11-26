package com.call91.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * AI 서버 Mock 유틸리티
 * - MockWebServer로 AI 서버 HTTP 응답 모킹
 * - 환자 정보 추출, 발신 요청, 발신 중단 API 모킹
 */
public class MockAiServer {

    private final MockWebServer server;
    private final ObjectMapper objectMapper;

    public MockAiServer() throws IOException {
        this.server = new MockWebServer();
        this.objectMapper = new ObjectMapper();
        this.server.start();
    }

    public int getPort() {
        return server.getPort();
    }

    public String getBaseUrl() {
        return server.url("").toString();
    }

    public void shutdown() throws IOException {
        server.shutdown();
    }

    /**
     * /extract 엔드포인트 성공 응답 모킹
     */
    public void mockExtractSuccess(Integer ktasLevel, String category, Map<String, Object> items) {
        Map<String, Object> response = Map.of(
                "ktasLevel", ktasLevel,
                "category", category,
                "items", items,
                "missing", List.of(),
                "warnings", List.of()
        );

        enqueueJsonResponse(200, response);
    }

    /**
     * /extract 엔드포인트 성공 응답 모킹 (간편 버전)
     */
    public void mockExtractSuccess(Integer ktasLevel, String category) {
        Map<String, Object> items = Map.of(
                "age", 45,
                "sex", "M",
                "chiefComplaint", "흉통",
                "consciousness", "명료"
        );
        mockExtractSuccess(ktasLevel, category, items);
    }

    /**
     * /extract 엔드포인트 오류 응답 모킹
     */
    public void mockExtractError(int statusCode, String errorMessage) {
        Map<String, Object> response = Map.of(
                "error", errorMessage
        );
        enqueueJsonResponse(statusCode, response);
    }

    /**
     * /call 엔드포인트 성공 응답 모킹
     */
    public void mockCallSuccess() {
        enqueueJsonResponse(200, Map.of("status", "success"));
    }

    /**
     * /call 엔드포인트 오류 응답 모킹
     */
    public void mockCallError(int statusCode, String errorMessage) {
        Map<String, Object> response = Map.of(
                "error", errorMessage
        );
        enqueueJsonResponse(statusCode, response);
    }

    /**
     * /call/{callId}/cancel 엔드포인트 성공 응답 모킹
     */
    public void mockCancelSuccess() {
        enqueueJsonResponse(200, Map.of("status", "cancelled"));
    }

    /**
     * 타임아웃 응답 모킹
     */
    public void mockTimeout() {
        server.enqueue(new MockResponse()
                .setResponseCode(504)
                .setBody("{\"error\":\"Gateway Timeout\"}")
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE));
    }

    /**
     * JSON 응답 enqueue 헬퍼
     */
    private void enqueueJsonResponse(int statusCode, Object body) {
        try {
            String json = objectMapper.writeValueAsString(body);
            server.enqueue(new MockResponse()
                    .setResponseCode(statusCode)
                    .setBody(json)
                    .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE));
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize response", e);
        }
    }

    /**
     * 마지막 요청 가져오기
     */
    public RecordedRequest takeRequest() throws InterruptedException {
        return server.takeRequest();
    }

    /**
     * 요청 큐 초기화
     */
    public void reset() {
        // 큐에 남아있는 모든 요청 제거
        while (server.getRequestCount() > 0) {
            try {
                server.takeRequest();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }
}
