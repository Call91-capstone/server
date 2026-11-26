package com.call91;

import com.call91.dispatch.dto.CreateDispatchRequest;
import com.call91.dispatch.dto.UpdateLocationRequest;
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

@DisplayName("E2E 시나리오 테스트")
class E2ETest extends IntegrationTestBase {

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Autowired
    private jakarta.persistence.EntityManager entityManager;

    @Autowired
    private com.call91.hospital.repository.HospitalRepository hospitalRepository;

    @Test
    @DisplayName("시나리오 1: 출동 생성 → 조회")
    void scenario1_createAndGet() throws Exception {
        // given - 출동 생성
        CreateDispatchRequest request = TestFixtures.createDispatchRequest();
        String createResponse = mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        Long dispatchId = objectMapper.readTree(createResponse).get("id").asLong();

        // when & then - 조회
        mockMvc.perform(get("/api/dispatches/" + dispatchId))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(dispatchId))
                .andExpect(jsonPath("$.teamId").value(1))
                .andExpect(jsonPath("$.paramedicId").value(1));
    }

    @Test
    @DisplayName("시나리오 2: 출동 생성 → 위치 업데이트 → 조회")
    void scenario2_createUpdateLocationAndGet() throws Exception {
        // given - 출동 생성
        CreateDispatchRequest request = TestFixtures.createDispatchRequest();
        String createResponse = mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        Long dispatchId = objectMapper.readTree(createResponse).get("id").asLong();

        // when - 위치 업데이트
        UpdateLocationRequest locationReq = TestFixtures.updateLocationRequest();
        mockMvc.perform(put("/api/dispatches/" + dispatchId + "/location")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(locationReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lat").value(35.6))
                .andExpect(jsonPath("$.lng").value(129.4));

        // then - 조회
        mockMvc.perform(get("/api/dispatches/" + dispatchId))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(dispatchId));
    }

    @Test
    @DisplayName("시나리오 3: 출동 생성 → 종료 시도 (환자 정보 없음) → 400 에러")
    void scenario3_closeWithoutPatient_fails() throws Exception {
        // given - 출동 생성
        CreateDispatchRequest request = TestFixtures.createDispatchRequest();
        String createResponse = mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        Long dispatchId = objectMapper.readTree(createResponse).get("id").asLong();

        // when & then - 환자 정보 없이 종료 시도
        mockMvc.perform(post("/api/dispatches/" + dispatchId + "/close")
                        .header(PARAMEDIC_HEADER, "1"))
                .andDo(print())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("D004"));
    }

    @Test
    @DisplayName("시나리오 4: 출동 생성 → 환자 정보 생성 → 병원 선택 → 종료 성공")
    void scenario4_fullFlow_succeeds() throws Exception {
        // given - 출동 생성
        CreateDispatchRequest request = TestFixtures.createDispatchRequest();
        String createResponse = mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        Long dispatchId = objectMapper.readTree(createResponse).get("id").asLong();

        // given - 환자 정보 생성 (JSONB 우회)
        jdbcTemplate.execute(String.format(
                "INSERT INTO patient_record (dispatch_id, confirmed, ai_extracted, vital_signs, missing_items, created_at, updated_at) " +
                "VALUES (%d, true, '{}'::jsonb, '{}'::jsonb, '{}'::jsonb, NOW(), NOW())",
                dispatchId
        ));

        // given - Dispatch를 CALLING 상태로 변경 + KTAS 설정
        jdbcTemplate.execute(String.format(
                "UPDATE dispatch SET ktas_level = 2, emergency_category = 'CARDIAC_ARREST' WHERE id = %d",
                dispatchId
        ));
        entityManager.clear();

        // given - 병원 호출 생성 및 선택
        var dispatch = dispatchRepository.findById(dispatchId).get();
        dispatch.startCalling(com.call91.dispatch.domain.DispatchCallMode.DIRECT);
        dispatchRepository.save(dispatch);

        var hospital = hospitalRepository.findById(1L).get();
        var hospitalCall = new com.call91.call.domain.HospitalCall(
                dispatch, hospital, 1, 5.0, 15, null
        );
        hospitalCall.accept();
        hospitalCallRepository.save(hospitalCall);

        var selectReq = new com.call91.call.dto.SelectHospitalRequest(hospitalCall.getId());
        mockMvc.perform(post("/api/dispatches/" + dispatchId + "/select")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(selectReq)))
                .andExpect(status().isOk());

        // when & then - 출동 종료
        mockMvc.perform(post("/api/dispatches/" + dispatchId + "/close")
                        .header(PARAMEDIC_HEADER, "1"))
                .andDo(print())
                .andExpect(status().isOk());

        // 검증
        var closedDispatch = dispatchRepository.findById(dispatchId).get();
        assertThat(closedDispatch.getStatus()).isEqualTo(com.call91.dispatch.domain.DispatchStatus.CLOSED);
    }
}
