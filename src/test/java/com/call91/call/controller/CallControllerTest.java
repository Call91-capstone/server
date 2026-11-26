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

    // TODO: 병원 선택 테스트는 복잡한 비즈니스 로직 필요 (ACCEPTED 상태 검증 등)
}
