package com.call91.dispatch.controller;

import com.call91.IntegrationTestBase;
import com.call91.dispatch.domain.DispatchStatus;
import com.call91.dispatch.dto.CreateDispatchRequest;
import com.call91.dispatch.repository.DispatchRepository;
import com.call91.fixture.TestFixtures;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Dispatch API 통합 테스트
 * - 출동 생성, 조회, 종료 등 전체 플로우 테스트
 * - 실제 DB (TestContainers PostgreSQL) 사용
 */
@DisplayName("Dispatch API 통합 테스트")
class DispatchControllerTest extends IntegrationTestBase {

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DispatchRepository dispatchRepository;

    @Test
    @DisplayName("출동을 성공적으로 생성한다")
    void shouldCreateDispatch_successfully() throws Exception {
        // given
        CreateDispatchRequest request = TestFixtures.createDispatchRequest();

        // when & then
        mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.status").value(DispatchStatus.VOICE.name()))
                .andExpect(jsonPath("$.teamId").value(1))
                .andExpect(jsonPath("$.paramedicId").value(1))
                .andExpect(jsonPath("$.originLat").value(35.5))
                .andExpect(jsonPath("$.originLng").value(129.3))
                .andExpect(jsonPath("$.ktasLevel").doesNotExist())
                .andExpect(jsonPath("$.startedAt").exists());

        // DB 검증
        assertThat(dispatchRepository.count()).isEqualTo(1);
        var dispatch = dispatchRepository.findAll().get(0);
        assertThat(dispatch.getStatus()).isEqualTo(DispatchStatus.VOICE);
        assertThat(dispatch.getParamedic().getId()).isEqualTo(1L);
        assertThat(dispatch.getTeam().getId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("필수 필드 누락 시 400 에러를 반환한다")
    void shouldReturn400_whenRequiredFieldsMissing() throws Exception {
        // given - teamId가 null인 잘못된 요청
        CreateDispatchRequest invalidRequest = new CreateDispatchRequest(
                null,  // teamId 누락
                1L,
                35.5,
                129.3
        );

        // when & then
        mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andDo(print())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"))
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.errors[?(@.field == 'teamId')]").exists());
    }

    @Test
    @DisplayName("위도/경도 누락 시 400 에러를 반환한다")
    void shouldReturn400_whenLocationMissing() throws Exception {
        // given - 위도/경도가 null
        CreateDispatchRequest invalidRequest = new CreateDispatchRequest(
                1L,
                1L,
                null,  // originLat 누락
                null   // originLng 누락
        );

        // when & then
        mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andDo(print())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"))
                .andExpect(jsonPath("$.errors[?(@.field == 'originLat')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'originLng')]").exists());
    }

    @Test
    @DisplayName("X-Paramedic-Id 헤더 누락 시 400 에러를 반환한다")
    void shouldReturn400_whenParamedicHeaderMissing() throws Exception {
        // given
        CreateDispatchRequest request = TestFixtures.createDispatchRequest();

        // when & then - 헤더 없이 요청
        mockMvc.perform(post("/api/dispatches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andDo(print())
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("여러 출동을 연속으로 생성할 수 있다")
    void shouldCreateMultipleDispatches() throws Exception {
        // given
        CreateDispatchRequest request1 = TestFixtures.createDispatchRequest(1L, 1L, 35.5, 129.3);
        CreateDispatchRequest request2 = TestFixtures.createDispatchRequest(1L, 1L, 35.6, 129.4);

        // when - 첫 번째 출동 생성
        mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request1)))
                .andExpect(status().isOk());

        // when - 두 번째 출동 생성
        mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request2)))
                .andExpect(status().isOk());

        // then - DB에 2개의 출동이 생성됨
        assertThat(dispatchRepository.count()).isEqualTo(2);
    }

    @Test
    @DisplayName("존재하지 않는 teamId로 출동 생성 시 실패한다")
    void shouldReturn404_whenTeamNotFound() throws Exception {
        // given - 존재하지 않는 teamId
        CreateDispatchRequest request = TestFixtures.createDispatchRequest(999L, 1L, 35.5, 129.3);

        // when & then
        mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andDo(print())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("T001"));
    }

    @Test
    @DisplayName("존재하지 않는 paramedicId로 출동 생성 시 실패한다")
    void shouldReturn404_whenParamedicNotFound() throws Exception {
        // given - 존재하지 않는 paramedicId
        CreateDispatchRequest request = TestFixtures.createDispatchRequest(1L, 999L, 35.5, 129.3);

        // when & then
        mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andDo(print())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("P001"));
    }

    @Test
    @DisplayName("위도 범위를 벗어난 값으로 출동 생성 시 실패한다")
    void shouldReturn400_whenLatitudeOutOfRange() throws Exception {
        // given - lat > 90
        CreateDispatchRequest request = TestFixtures.createDispatchRequest(1L, 1L, 91.0, 129.3);

        // when & then
        mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andDo(print())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
    }

    @Test
    @DisplayName("경도 범위를 벗어난 값으로 출동 생성 시 실패한다")
    void shouldReturn400_whenLongitudeOutOfRange() throws Exception {
        // given - lng > 180
        CreateDispatchRequest request = TestFixtures.createDispatchRequest(1L, 1L, 35.5, 181.0);

        // when & then
        mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andDo(print())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
    }
}
