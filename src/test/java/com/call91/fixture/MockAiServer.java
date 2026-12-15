package com.call91.fixture;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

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
                "warnings": [],
                "missing": [],
                "questions": ["복용 중인 약이 있나요?"]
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

    /**
     * AI 음성 추출(/extract/audio) 성공 응답 설정 - transcript, questions 포함
     */
    public void enqueueExtractAudioSuccess(Integer ktasLevel, String category, String transcript) {
        String response = String.format("""
            {
                "ktasLevel": %d,
                "category": "%s",
                "warnings": [],
                "items": {"age": 70, "sex": "M", "consciousness": "무반응"},
                "missing": ["medications"],
                "questions": ["복용 중인 약이 있나요?"],
                "transcript": "%s"
            }
            """, ktasLevel, category, transcript);

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody(response));
    }

    /**
     * AI 음성 추출(/extract/audio) 성공 응답 - items를 직접 정한다 (활력징후 기록 테스트용)
     */
    public void enqueueExtractAudioItems(String itemsJson, String transcript) {
        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody(String.format("""
                    {"ktasLevel": null, "category": "OTHER", "warnings": [], "items": %s,
                     "missing": [], "questions": null, "transcript": "%s"}
                    """, itemsJson, transcript)));
    }

    /**
     * 임의 상태 코드 응답 설정 (예: /extract/audio 503, /call 400)
     */
    public void enqueueError(int statusCode) {
        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(statusCode)
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody("{\"detail\":\"error\"}"));
    }

    /**
     * 발신 중단(/call/{callId}/cancel) 성공 응답 설정
     */
    public void enqueueCancelSuccess() {
        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody("{\"cancelled\": true}"));
    }

    /**
     * 들어온 요청 하나 꺼내기 (없으면 null)
     */
    public RecordedRequest takeRequest(long timeoutSec) throws InterruptedException {
        return mockWebServer.takeRequest(timeoutSec, TimeUnit.SECONDS);
    }
}
