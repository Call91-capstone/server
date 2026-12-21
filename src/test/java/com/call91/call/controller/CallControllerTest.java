package com.call91.call.controller;

import com.call91.IntegrationTestBase;
import com.call91.call.dto.SelectHospitalRequest;
import com.call91.dispatch.dto.CreateDispatchRequest;
import com.call91.fixture.TestFixtures;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Call API 통합 테스트")
class CallControllerTest extends IntegrationTestBase {

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private com.call91.hospital.repository.HospitalRepository hospitalRepository;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Autowired
    private jakarta.persistence.EntityManager entityManager;

    @Test
    @DisplayName("병원 호출 목록을 조회한다")
    void shouldGetCalls_successfully() throws Exception {
        // given - 출동 생성
        CreateDispatchRequest createReq = TestFixtures.createDispatchRequest();
        String createResponse = mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andReturn().getResponse().getContentAsString();

        Long dispatchId = objectMapper.readTree(createResponse).get("id").asLong();

        // when & then - 호출 목록 조회 (초기에는 빈 배열)
        mockMvc.perform(get("/api/dispatches/" + dispatchId + "/calls")
                        .header(PARAMEDIC_HEADER, "1"))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    @DisplayName("직접 전화를 시작한다")
    void shouldStartDirectCall_successfully() throws Exception {
        // given - 출동 생성
        CreateDispatchRequest createReq = TestFixtures.createDispatchRequest();
        String createResponse = mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andReturn().getResponse().getContentAsString();

        Long dispatchId = objectMapper.readTree(createResponse).get("id").asLong();

        // given - 병원 호출 생성
        var dispatch = dispatchRepository.findById(dispatchId).get();
        var hospital = hospitalRepository.findById(1L).get();
        var hospitalCall = new com.call91.call.domain.HospitalCall(
                dispatch, hospital, 1, 5.0, 15, null
        );
        hospitalCallRepository.save(hospitalCall);

        // when & then - 직접 전화
        mockMvc.perform(post("/api/calls/" + hospitalCall.getId() + "/direct")
                        .header(PARAMEDIC_HEADER, "1"))
                .andDo(print())
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("병원을 선택한다")
    void shouldSelectHospital_successfully() throws Exception {
        // given - 출동 생성
        CreateDispatchRequest createReq = TestFixtures.createDispatchRequest();
        String createResponse = mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andReturn().getResponse().getContentAsString();

        Long dispatchId = objectMapper.readTree(createResponse).get("id").asLong();

        // given - Dispatch를 CALLING 상태로 변경
        var dispatch = dispatchRepository.findById(dispatchId).get();
        dispatch.startCalling(com.call91.dispatch.domain.DispatchCallMode.AI);
        dispatchRepository.save(dispatch);

        // given - 병원 호출 생성 및 ACCEPTED 상태로 변경
        var hospital = hospitalRepository.findById(1L).get();
        var hospitalCall = new com.call91.call.domain.HospitalCall(
                dispatch, hospital, 1, 5.0, 15, null
        );
        hospitalCall.accept();
        hospitalCallRepository.save(hospitalCall);

        // when & then - 병원 선택
        var selectReq = new com.call91.call.dto.SelectHospitalRequest(hospitalCall.getId());
        mockMvc.perform(post("/api/dispatches/" + dispatchId + "/select")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(selectReq)))
                .andDo(print())
                .andExpect(status().isOk());

        // 검증
        var updatedDispatch = dispatchRepository.findById(dispatchId).get();
        assertThat(updatedDispatch.getSelectedHospital()).isNotNull();
        assertThat(updatedDispatch.getSelectedHospital().getId()).isEqualTo(1L);
    }

    // TODO: 병원 호출 시작은 AI 서버 필요 (MockWebServer 설정 후 추가)
    // CallService.startCalling → AI 모드에서 AI 서버 호출

    @Test
    @DisplayName("전체 호출을 취소한다")
    void shouldCancelAllCalls_successfully() throws Exception {
        // given - 출동 생성
        CreateDispatchRequest createReq = TestFixtures.createDispatchRequest();
        String createResponse = mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andReturn().getResponse().getContentAsString();

        Long dispatchId = objectMapper.readTree(createResponse).get("id").asLong();

        // when & then - 전체 호출 취소
        mockMvc.perform(delete("/api/dispatches/" + dispatchId + "/calls")
                        .header(PARAMEDIC_HEADER, "1"))
                .andDo(print())
                .andExpect(status().isOk());
    }
}
