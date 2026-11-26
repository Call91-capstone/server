package com.call91.patient.controller;

import com.call91.IntegrationTestBase;
import com.call91.dispatch.dto.CreateDispatchRequest;
import com.call91.fixture.MockAiServer;
import com.call91.fixture.TestFixtures;
import com.call91.patient.dto.VoiceUploadRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Patient API 통합 테스트")
class PatientControllerTest extends IntegrationTestBase {

    @Autowired
    private ObjectMapper objectMapper;

    private static MockAiServer mockAiServer;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        try {
            mockAiServer = new MockAiServer();
            mockAiServer.start();
            registry.add("ai.server.base-url", () -> mockAiServer.url());
        } catch (Exception e) {
            throw new RuntimeException("Failed to start MockAiServer", e);
        }
    }

    @AfterAll
    static void tearDown() throws Exception {
        if (mockAiServer != null) {
            mockAiServer.shutdown();
        }
    }

    @Test
    @DisplayName("음성을 업로드하고 AI 추출 결과를 받는다")
    void shouldUploadVoice_successfully() throws Exception {
        // given - 출동 생성
        CreateDispatchRequest createReq = TestFixtures.createDispatchRequest();
        String createResponse = mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andReturn().getResponse().getContentAsString();

        Long dispatchId = objectMapper.readTree(createResponse).get("id").asLong();

        // given - AI 서버 응답 설정
        mockAiServer.enqueueExtractSuccess(2, "CARDIAC_ARREST");

        // when & then - 음성 업로드
        VoiceUploadRequest voiceReq = new VoiceUploadRequest(TestFixtures.voiceTranscript());
        mockMvc.perform(post("/api/dispatches/" + dispatchId + "/voice")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(voiceReq)))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ktasLevel").value(2))
                .andExpect(jsonPath("$.category").value("CARDIAC_ARREST"))
                .andExpect(jsonPath("$.missingItems").isArray());
    }

    @Test
    @DisplayName("AI 서버 에러 시 500 에러를 반환한다")
    void shouldReturn500_whenAiServerError() throws Exception {
        // given - 출동 생성
        CreateDispatchRequest createReq = TestFixtures.createDispatchRequest();
        String createResponse = mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andReturn().getResponse().getContentAsString();

        Long dispatchId = objectMapper.readTree(createResponse).get("id").asLong();

        // given - AI 서버 에러 설정
        mockAiServer.enqueueExtractError();

        // when & then - 음성 업로드 실패
        VoiceUploadRequest voiceReq = new VoiceUploadRequest(TestFixtures.voiceTranscript());
        mockMvc.perform(post("/api/dispatches/" + dispatchId + "/voice")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(voiceReq)))
                .andDo(print())
                .andExpect(status().is5xxServerError());
    }
}
