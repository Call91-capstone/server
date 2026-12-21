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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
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
                .andExpect(jsonPath("$.missing").isArray());
    }

    @Test
    @DisplayName("AI가 KTAS를 안 주면(null) 응답도 null이고, 대원이 고른 KTAS는 음성을 다시 올려도 지워지지 않는다")
    void voiceWithoutKtas_keepsParamedicChoice() throws Exception {
        String createResponse = mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(TestFixtures.createDispatchRequest())))
                .andReturn().getResponse().getContentAsString();
        Long dispatchId = objectMapper.readTree(createResponse).get("id").asLong();
        String voice = objectMapper.writeValueAsString(new VoiceUploadRequest(TestFixtures.voiceTranscript()));

        mockAiServer.enqueueExtractSuccess(null, "CARDIAC_ARREST");
        mockMvc.perform(post("/api/dispatches/" + dispatchId + "/voice")
                        .header(PARAMEDIC_HEADER, "1").contentType(MediaType.APPLICATION_JSON).content(voice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ktasLevel").doesNotExist());

        mockMvc.perform(put("/api/dispatches/" + dispatchId + "/patient")
                        .header(PARAMEDIC_HEADER, "1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ktasLevel\": 3}"))
                .andExpect(status().isOk());

        mockAiServer.enqueueExtractSuccess(null, "CARDIAC_ARREST");
        mockMvc.perform(post("/api/dispatches/" + dispatchId + "/voice")
                        .header(PARAMEDIC_HEADER, "1").contentType(MediaType.APPLICATION_JSON).content(voice))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/dispatches/" + dispatchId).header(PARAMEDIC_HEADER, "1"))
                .andExpect(jsonPath("$.ktasLevel").value(3));
    }

    private Long newDispatch() throws Exception {
        String body = mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(TestFixtures.createDispatchRequest())))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }

    @Test
    @DisplayName("이송 중 다시 말한 활력징후는 활력징후만 시간순으로 쌓이고, 활력징후가 없으면 400")
    void vitalsVoice_appendsAndLists() throws Exception {
        Long dispatchId = newDispatch();
        MockMultipartFile wav = new MockMultipartFile("audio", "vitals.wav", "audio/wav", new byte[]{1, 2, 3});

        mockAiServer.enqueueExtractAudioItems("{\"age\": 70, \"pulse\": 110, \"spo2\": 92, \"respiratoryRate\": 24}", "맥박 110 산소포화도 92 호흡 24");
        mockMvc.perform(multipart("/api/dispatches/" + dispatchId + "/vitals/voice").file(wav).header(PARAMEDIC_HEADER, "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vitals.pulse").value(110))
                .andExpect(jsonPath("$.vitals.age").doesNotExist());

        mockAiServer.enqueueExtractAudioItems("{\"pulse\": 130, \"temperature\": 38.2, \"oxygen\": true}", "맥박 130 체온 38.2 산소 투여 중");
        mockMvc.perform(multipart("/api/dispatches/" + dispatchId + "/vitals/voice").file(wav).header(PARAMEDIC_HEADER, "1"))
                .andExpect(status().isOk());

        mockAiServer.enqueueExtractAudioItems("{\"age\": 70}", "칠십 세");
        mockMvc.perform(multipart("/api/dispatches/" + dispatchId + "/vitals/voice").file(wav).header(PARAMEDIC_HEADER, "1"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/dispatches/" + dispatchId + "/vitals").header(PARAMEDIC_HEADER, "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].vitals.pulse").value(110))
                .andExpect(jsonPath("$[1].vitals.pulse").value(130))
                .andExpect(jsonPath("$[1].vitals.temperature").value(38.2))
                .andExpect(jsonPath("$[1].vitals.oxygen").value(true))
                .andExpect(jsonPath("$[1].transcript").value("맥박 130 체온 38.2 산소 투여 중"));
    }

    @Test
    @DisplayName("PUT /patient의 vitalSigns에 호흡수·체온·산소 투여가 그대로 저장된다")
    void confirmPatient_storesNews2Vitals() throws Exception {
        Long dispatchId = newDispatch();
        mockAiServer.enqueueExtractSuccess(null, "CARDIAC_ARREST");
        mockMvc.perform(post("/api/dispatches/" + dispatchId + "/voice")
                        .header(PARAMEDIC_HEADER, "1").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VoiceUploadRequest(TestFixtures.voiceTranscript()))))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/dispatches/" + dispatchId + "/patient")
                        .header(PARAMEDIC_HEADER, "1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vitalSigns\": {\"pulse\": 100, \"respiratoryRate\": 22, \"temperature\": 37.8, \"oxygen\": false}}"))
                .andExpect(status().isOk());

        String vitals = patientRecordRepository.findByDispatchId(dispatchId).get().getVitalSigns();
        var node = objectMapper.readTree(vitals);
        assertThat(node.get("respiratoryRate").asInt()).isEqualTo(22);
        assertThat(node.get("temperature").asDouble()).isEqualTo(37.8);
        assertThat(node.get("oxygen").asBoolean()).isFalse();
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

    private Long createDispatch() throws Exception {
        String body = mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(TestFixtures.createDispatchRequest())))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }

    @Test
    @DisplayName("녹음 파일을 올리면 AI /extract/audio로 WAV 그대로 넘기고 인식 글자를 돌려준다")
    void shouldUploadVoiceAudio_successfully() throws Exception {
        Long dispatchId = createDispatch();
        mockAiServer.enqueueExtractAudioSuccess(1, "CARDIAC_ARREST", "70대 남자 의식 없음");
        byte[] wav = {'R', 'I', 'F', 'F', 0, 0, 0, 0};

        mockMvc.perform(multipart("/api/dispatches/" + dispatchId + "/voice")
                        .file(new MockMultipartFile("audio", "voice.wav", "audio/wav", wav))
                        .header(PARAMEDIC_HEADER, "1"))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ktasLevel").value(1))
                .andExpect(jsonPath("$.transcript").value("70대 남자 의식 없음"))
                .andExpect(jsonPath("$.questions[0]").value("복용 중인 약이 있나요?"));

        okhttp3.mockwebserver.RecordedRequest request;
        do {
            request = mockAiServer.takeRequest(5);
        } while (request != null && !"/extract/audio".equals(request.getPath()));
        assertThat(request).isNotNull();
        assertThat(request.getHeader("Content-Type")).isEqualTo("audio/wav");
        assertThat(request.getBody().readByteArray()).isEqualTo(wav);
        assertThat(patientRecordRepository.findByDispatchId(dispatchId).get().getRawTranscript())
                .isEqualTo("70대 남자 의식 없음");
    }

    @Test
    @DisplayName("AI 음성 인식이 꺼져 있으면(503) 글자 입력 안내와 함께 503을 반환한다")
    void shouldReturn503_whenAiSttDisabled() throws Exception {
        Long dispatchId = createDispatch();
        mockAiServer.enqueueError(503);

        mockMvc.perform(multipart("/api/dispatches/" + dispatchId + "/voice")
                        .file(new MockMultipartFile("audio", "voice.wav", "audio/wav", new byte[]{1}))
                        .header(PARAMEDIC_HEADER, "1"))
                .andExpect(status().isServiceUnavailable());
    }
}
