package com.call91.fixture;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.io.IOException;

/**
 * AI 서버 모킹용 MockWebServer 헬퍼
 */
public class MockAiServer {

    private final MockWebServer mockWebServer;

    public MockAiServer() {
        this.mockWebServer = new MockWebServer();
    }

    /**
     * MockWebServer 시작
     */
    public void start() throws IOException {
        mockWebServer.start();
    }

    /**
     * MockWebServer 종료
     */
    public void shutdown() throws IOException {
        mockWebServer.shutdown();
    }

    /**
     * MockWebServer URL 반환
     */
    public String url() {
        return mockWebServer.url("/").toString();
    }

    /**
     * AI 추출 성공 응답 설정
     */
    public void enqueueExtractSuccess(Integer ktasLevel, String category) {
        String response = String.format("""
            {
                "ktasLevel": %d,
                "category": "%s",
                "items": {
                    "age": 45,
                    "sex": "M",
                    "chiefComplaint": "흉통",
                    "consciousness": "명료",
                    "bloodPressure": "120/80",
                    "heartRate": 85
                },
                "missingItems": []
            }
            """, ktasLevel, category);

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody(response));
    }

    /**
     * AI 추출 실패 응답 설정 (500 에러)
     */
    public void enqueueExtractError() {
        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(500)
                .setBody("AI Server Error"));
    }

    /**
     * AI 발신 성공 응답 설정
     */
    public void enqueueCallSuccess() {
        String response = """
            {
                "callId": "test-call-123",
                "status": "INITIATED"
            }
            """;

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody(response));
    }
}
