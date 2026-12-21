package com.call91.call;

import com.call91.hospital.domain.Hospital;
import com.call91.IntegrationTestBase;
import com.call91.call.domain.CallCaller;
import com.call91.call.domain.HospitalCall;
import com.call91.call.domain.HospitalCallStatus;
import com.call91.call.service.CallScheduler;
import com.call91.call.service.CallStateMachine;
import com.call91.dispatch.domain.Dispatch;
import com.call91.dispatch.domain.DispatchCallMode;
import com.call91.fixture.MockAiServer;
import com.call91.fixture.TestFixtures;
import com.call91.hospital.repository.HospitalRepository;
import com.call91.patient.domain.PatientRecord;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.transaction.TestTransaction;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("병원 호출 상태 흐름 (AI 콜백·시간 초과·병원 선택)")
class CallLifecycleTest extends IntegrationTestBase {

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
        mockAiServer.shutdown();
    }

    @Autowired private ObjectMapper objectMapper;
    @Autowired private HospitalRepository hospitalRepository;
    @Autowired private CallScheduler callScheduler;
    @Autowired private CallStateMachine callStateMachine;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private com.call91.dispatch.repository.DispatchLocationRepository dispatchLocationRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private com.call91.call.service.CallService callService;
    @Autowired private com.call91.call.repository.CallEventRepository callEventRepository;

    private Dispatch callingDispatch() throws Exception {
        String body = mockMvc.perform(post("/api/dispatches")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(TestFixtures.createDispatchRequest())))
                .andReturn().getResponse().getContentAsString();
        Dispatch dispatch = dispatchRepository.findById(objectMapper.readTree(body).get("id").asLong()).get();
        dispatch.startCalling(DispatchCallMode.AI);
        return dispatchRepository.save(dispatch);
    }

    private HospitalCall aiDialingCall(Dispatch dispatch, long hospitalId) {
        HospitalCall call = new HospitalCall(dispatch, hospitalRepository.findById(hospitalId).get(), (int) hospitalId, 5.0, 15, null);
        call.startDialing(CallCaller.AI);
        return hospitalCallRepository.save(call);
    }

    private void callback(Long callId, String result) throws Exception {
        mockMvc.perform(post("/internal/ai/call-result")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("callId", callId, "result", result))))
                .andExpect(status().isOk());
    }

    // 커밋하는 테스트는 먼저 호출한다: @BeforeEach의 deleteAll이 같은 트랜잭션에 있어 함께 커밋되면 로컬 DB 전체가 지워진다
    private void rollbackCleanupAndStartNew() {
        TestTransaction.end();
        TestTransaction.start();
    }

    // 앞 테스트가 남긴 요청 기록을 비운다 (요청이 없음을 확인하는 테스트용)
    private void drainAiRequests() throws InterruptedException {
        while (mockAiServer.takeRequest(0) != null) { }
    }

    // 테스트 트랜잭션을 커밋한 뒤 남는 이 출동의 행만 지운다 (로컬 DB의 다른 데이터는 건드리지 않음)
    private void deleteCommittedDispatch(Long dispatchId) {
        String calls = "SELECT id FROM hospital_call WHERE dispatch_id = ?";
        jdbcTemplate.update("DELETE FROM call_event WHERE hospital_call_id IN (" + calls + ")", dispatchId);
        jdbcTemplate.update("DELETE FROM summary_message WHERE hospital_call_id IN (" + calls + ")", dispatchId);
        for (String table : java.util.List.of("hospital_call", "patient_record", "dispatch_location", "arrival_comparison", "vital_sign_log")) {
            jdbcTemplate.update("DELETE FROM " + table + " WHERE dispatch_id = ?", dispatchId);
        }
        jdbcTemplate.update("DELETE FROM dispatch WHERE id = ?", dispatchId);
    }

    @Test
    @DisplayName("AI가 걸고 있는 호출을 대원이 직접 전화로 넘겨받고, AI 취소는 커밋 뒤에 나간다")
    void directCall_takesOverAiDialing() throws Exception {
        rollbackCleanupAndStartNew();
        Dispatch dispatch = callingDispatch();
        HospitalCall call = aiDialingCall(dispatch, 1);
        drainAiRequests();
        mockAiServer.enqueueCancelSuccess();

        mockMvc.perform(post("/api/calls/" + call.getId() + "/direct").header(PARAMEDIC_HEADER, "1"))
                .andExpect(status().isOk());
        assertThat(mockAiServer.takeRequest(1)).as("커밋 전에는 AI 취소를 보내지 않는다").isNull();

        HospitalCall after = hospitalCallRepository.findById(call.getId()).get();
        assertThat(after.getStatus()).isEqualTo(HospitalCallStatus.DIALING);
        assertThat(after.getCaller()).isEqualTo(CallCaller.PARAMEDIC);

        // 두 번 눌러도 오류 없음
        mockMvc.perform(post("/api/calls/" + call.getId() + "/direct").header(PARAMEDIC_HEADER, "1"))
                .andExpect(status().isOk());

        // 넘겨받은 뒤 도착한 AI 콜백은 무시한다
        callback(call.getId(), "NO_ANSWER");
        assertThat(hospitalCallRepository.findById(call.getId()).get().getStatus()).isEqualTo(HospitalCallStatus.DIALING);

        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            RecordedRequest cancel = mockAiServer.takeRequest(5);
            assertThat(cancel).isNotNull();
            assertThat(cancel.getPath()).isEqualTo("/call/" + call.getId() + "/cancel");
            assertThat(mockAiServer.takeRequest(1)).as("취소는 한 번만").isNull();
        } finally {
            deleteCommittedDispatch(dispatch.getId());
        }
    }

    @Test
    @DisplayName("끝난 호출은 직접 전화가 거부되고 AI 취소도 나가지 않는다")
    void directCall_rejectedOnFinishedCall() throws Exception {
        Dispatch dispatch = callingDispatch();
        HospitalCall call = aiDialingCall(dispatch, 1);
        call.reject();
        hospitalCallRepository.save(call);
        drainAiRequests();

        mockMvc.perform(post("/api/calls/" + call.getId() + "/direct").header(PARAMEDIC_HEADER, "1"))
                .andExpect(status().isBadRequest());
        assertThat(mockAiServer.takeRequest(1)).isNull();
    }

    @Test
    @DisplayName("조회 API는 트랜잭션 밖(실제 요청과 같은 조건)에서도 500 없이 응답한다")
    void readApis_workOutsideTransaction() throws Exception {
        rollbackCleanupAndStartNew();
        Dispatch dispatch = callingDispatch();
        HospitalCall call = aiDialingCall(dispatch, 1);
        patientRecordRepository.save(new PatientRecord(dispatch));
        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            mockMvc.perform(get("/api/dispatches/" + dispatch.getId() + "/calls").header(PARAMEDIC_HEADER, "1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].id").value(call.getId()))
                    .andExpect(jsonPath("$[0].dispatchId").value(dispatch.getId()))
                    .andExpect(jsonPath("$[0].hospitalName").isNotEmpty())
                    .andExpect(jsonPath("$[0].hospitalPhone").value("sim:1"));
            mockMvc.perform(get("/api/dispatches/" + dispatch.getId() + "/patient").header(PARAMEDIC_HEADER, "1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dispatch").doesNotExist());
        } finally {
            deleteCommittedDispatch(dispatch.getId());
        }
    }

    @Test
    @DisplayName("걸어 둔 곳이 전부 거절·무응답이면 간격을 기다리지 않고 남은 병원을 최대 5곳까지 한 번에 부른다")
    void allFailed_expandsRemainingAtOnce() throws Exception {
        Dispatch dispatch = callingDispatch();
        // KTAS 3: 90초마다 1곳 추가 (V5). 전부 실패 규칙(최대 5곳)과 구분된다
        dispatch.confirmPatientInfo(3, com.call91.dispatch.domain.EmergencyCategory.CARDIAC_ARREST);
        patientRecordRepository.save(new PatientRecord(dispatch));
        HospitalCall a = aiDialingCall(dispatch, 1);
        HospitalCall b = aiDialingCall(dispatch, 2);

        // 하나라도 진행 중이면 간격 전에는 늘리지 않는다
        a.noAnswer();
        hospitalCallRepository.save(a);
        callScheduler.checkAndExpandCalls();
        assertThat(hospitalCallRepository.findByDispatchId(dispatch.getId())).hasSize(2);

        // 수락 확인 중(CONFIRMING)도 진행 중이다: 간격이 지나면 정책대로 1곳만
        b.confirming(LocalDateTime.now().plusSeconds(60));
        hospitalCallRepository.save(b);
        entityManager.flush();
        jdbcTemplate.update("UPDATE hospital_call SET called_at = ? WHERE dispatch_id = ?",
                LocalDateTime.now().minusSeconds(91), dispatch.getId());
        entityManager.clear();
        callScheduler.checkAndExpandCalls();
        assertThat(hospitalCallRepository.findByDispatchId(dispatch.getId())).hasSize(3);

        // 전부 거절·무응답이면 간격을 기다리지 않고 남은 병원 모두 (활성 5곳 → 남은 2곳)
        entityManager.flush();
        jdbcTemplate.update("UPDATE hospital_call SET status = 'REJECTED' WHERE dispatch_id = ?", dispatch.getId());
        entityManager.clear();
        callScheduler.checkAndExpandCalls();
        assertThat(hospitalCallRepository.findByDispatchId(dispatch.getId()))
                .hasSize(5)
                .filteredOn(call -> call.getStatus() == HospitalCallStatus.DIALING)
                .hasSize(2);
    }

    @Test
    @DisplayName("병원 통화 대본에 AI 추출 항목이 함께 가고, 대원 확정 값이 덮어쓰며, 복용약은 목록·발생 시각은 onsetTime으로 간다")
    void callScript_includesAiItemsAndConfirmedFields() throws Exception {
        rollbackCleanupAndStartNew();
        Dispatch dispatch = callingDispatch();
        dispatch.confirmPatientInfo(1, com.call91.dispatch.domain.EmergencyCategory.CARDIAC_ARREST);
        PatientRecord record = new PatientRecord(dispatch);
        record.updateFromAiExtraction("가짜 녹취",
                "{\"age\":70,\"chiefComplaint\":\"심정지\",\"surgeryHistory\":[\"AI수술\"],\"cprMinutes\":5,\"extra\":{\"witnessed\":true},\"medications\":[\"AI약\"]}", "[]");
        record.updatePatientInfo(72, "M", "", "무반응",
                "{\"pulse\":40,\"respiratoryRate\":28,\"temperature\":38.5,\"oxygen\":true}", true, "와파린, 아스피린", " ",
                LocalDateTime.of(2026, 12, 14, 19, 39));
        patientRecordRepository.save(record);
        HospitalCall call = hospitalCallRepository.save(
                new HospitalCall(dispatch, hospitalRepository.findById(1L).get(), 1, 5.0, 15, null));
        // 구급차가 움직여 앱이 보낸 최신 GPS: 병원 1(35.1763, 128.0958)에서 북쪽 약 5.6km
        Hospital h1 = hospitalRepository.findById(1L).get();
        dispatchLocationRepository.save(new com.call91.dispatch.domain.DispatchLocation(dispatch, h1.getLat() + 0.05, h1.getLng(), null, null));
        drainAiRequests();
        mockAiServer.enqueueCallSuccess();

        callService.startAiCalls(java.util.List.of(call), record);
        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            RecordedRequest request = mockAiServer.takeRequest(5);
            assertThat(request).isNotNull();
            var body = objectMapper.readTree(request.getBody().readUtf8());
            var script = body.get("script");
            assertThat(body.get("etaMin").asInt()).as("계획 때 값(15분)이 아니라 최신 GPS 위치에서 다시 계산 (약 5.6km, 60km/h)").isEqualTo(6);
            assertThat(body.get("decisionUrl").asText()).as("병원 결정 링크 (KAT_SMS=1이면 AI가 문자로 보냄)").contains("/doctor?t=");
            assertThat(script.get("age").asInt()).as("대원 확정 값이 AI 값을 덮어씀").isEqualTo(72);
            assertThat(script.get("cprMinutes").asInt()).isEqualTo(5);
            assertThat(script.get("extra").get("witnessed").asBoolean()).isTrue();
            assertThat(script.get("medications").isArray()).isTrue();
            assertThat(script.get("medications")).extracting(com.fasterxml.jackson.databind.JsonNode::asText)
                    .containsExactly("와파린", "아스피린");
            assertThat(script.get("onsetTime").asText()).startsWith("2026-12-14T19:39");
            assertThat(script.get("vitalSigns").get("pulse").asInt()).as("문자열이 아니라 객체").isEqualTo(40);
            assertThat(script.get("vitalSigns").get("respiratoryRate").asInt()).isEqualTo(28);
            assertThat(script.get("vitalSigns").get("temperature").asDouble()).isEqualTo(38.5);
            assertThat(script.get("vitalSigns").get("oxygen").asBoolean()).isTrue();
            assertThat(script.get("chiefComplaint").asText()).as("빈 값은 AI 값을 지우지 않음").isEqualTo("심정지");
            assertThat(script.get("surgeryHistory").get(0).asText()).isEqualTo("AI수술");
            assertThat(script.has("onsetAt")).isFalse();
            assertThat(script.get("ktasLevel").asInt()).isEqualTo(1);
        } finally {
            deleteCommittedDispatch(dispatch.getId());
        }
    }

    @Test
    @DisplayName("전체 호출 취소하면 호출 중이던 출동도 CANCELLED가 된다")
    void cancelAll_cancelsDispatch() throws Exception {
        Dispatch dispatch = callingDispatch();
        aiDialingCall(dispatch, 1);

        mockMvc.perform(delete("/api/dispatches/" + dispatch.getId() + "/calls").header(PARAMEDIC_HEADER, "1"))
                .andExpect(status().isOk());

        assertThat(dispatchRepository.findById(dispatch.getId()).get().getStatus())
                .isEqualTo(com.call91.dispatch.domain.DispatchStatus.CANCELLED);

        // 취소된 출동은 호출 시작으로 되살아나지 않는다
        mockMvc.perform(post("/api/dispatches/" + dispatch.getId() + "/calls/start").header(PARAMEDIC_HEADER, "1"))
                .andExpect(status().isBadRequest());
        assertThat(dispatchRepository.findById(dispatch.getId()).get().getStatus())
                .isEqualTo(com.call91.dispatch.domain.DispatchStatus.CANCELLED);
    }

    @Test
    @DisplayName("대원이 PUT /patient로 KTAS를 고치면 출동에 반영되고, 1~5 밖이면 400")
    void confirmPatient_updatesKtas() throws Exception {
        Dispatch dispatch = callingDispatch();
        // 호출 시작 전(VOICE) 상태로 되돌린다
        entityManager.flush(); // 먼저 내보내야 아래 UPDATE를 CALLING으로 다시 덮지 않는다
        jdbcTemplate.update("UPDATE dispatch SET status = 'VOICE' WHERE id = ?", dispatch.getId());
        entityManager.clear();
        dispatch = dispatchRepository.findById(dispatch.getId()).get();
        dispatch.confirmPatientInfo(1, com.call91.dispatch.domain.EmergencyCategory.CARDIAC_ARREST);
        patientRecordRepository.save(new PatientRecord(dispatch));
        String path = "/api/dispatches/" + dispatch.getId() + "/patient";

        mockMvc.perform(put(path).header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ktasLevel\": 4}"))
                .andExpect(status().isOk());
        Dispatch updated = dispatchRepository.findById(dispatch.getId()).get();
        assertThat(updated.getKtasLevel()).isEqualTo(4);
        assertThat(updated.getEmergencyCategory()).isEqualTo(com.call91.dispatch.domain.EmergencyCategory.CARDIAC_ARREST);

        mockMvc.perform(put(path).header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ktasLevel\": 6}"))
                .andExpect(status().isBadRequest());

        // 호출을 시작한 뒤에는 바꿀 수 없다 (같은 값은 그대로 통과)
        updated.startCalling(DispatchCallMode.AI);
        dispatchRepository.save(updated);
        mockMvc.perform(put(path).header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ktasLevel\": 2}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put(path).header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ktasLevel\": 4}"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("AI 콜백 DOCTOR_CHECKING이면 상태와 waitUntil이 바뀌고, 이어서 ACCEPTED가 반영된다")
    void doctorCheckingCallback_thenAccepted() throws Exception {
        Dispatch dispatch = callingDispatch();
        HospitalCall call = aiDialingCall(dispatch, 1);

        callback(call.getId(), "DOCTOR_CHECKING");

        mockMvc.perform(get("/api/dispatches/" + dispatch.getId() + "/calls").header(PARAMEDIC_HEADER, "1"))
                .andExpect(jsonPath("$[0].status").value("DOCTOR_CHECKING"))
                .andExpect(jsonPath("$[0].waitUntil").isNotEmpty());

        callback(call.getId(), "ACCEPTED");
        assertThat(hospitalCallRepository.findById(call.getId()).get().getStatus())
                .isEqualTo(HospitalCallStatus.ACCEPTED);
    }

    @Test
    @DisplayName("AI 콜백 CONFIRMING(수락 확인 중) → ACCEPTED, 의사 확인 중에서도 CONFIRMING, 20초 무응답이면 DOCTOR_CHECKING")
    void confirmingCallback() throws Exception {
        Dispatch dispatch = callingDispatch();
        HospitalCall call = aiDialingCall(dispatch, 1);

        callback(call.getId(), "CONFIRMING");
        mockMvc.perform(get("/api/dispatches/" + dispatch.getId() + "/calls").header(PARAMEDIC_HEADER, "1"))
                .andExpect(jsonPath("$[0].status").value("CONFIRMING"));
        callback(call.getId(), "ACCEPTED");
        assertThat(call.getStatus()).isEqualTo(HospitalCallStatus.ACCEPTED);

        HospitalCall other = aiDialingCall(dispatch, 2);
        callback(other.getId(), "DOCTOR_CHECKING");
        callback(other.getId(), "CONFIRMING");
        assertThat(other.getStatus()).isEqualTo(HospitalCallStatus.CONFIRMING);
        callback(other.getId(), "DOCTOR_CHECKING");
        assertThat(other.getStatus()).isEqualTo(HospitalCallStatus.DOCTOR_CHECKING);
        callback(other.getId(), "CONFIRMING");
        callback(other.getId(), "REJECTED");
        assertThat(other.getStatus()).isEqualTo(HospitalCallStatus.REJECTED);
    }

    private void acceptorCallback(Long callId, String acceptor) throws Exception {
        java.util.Map<String, Object> body = new java.util.HashMap<>();
        body.put("callId", callId);
        body.put("result", "ACCEPTED");
        body.put("transcript", "네, 가능합니다 / 네 / " + acceptor);
        body.put("acceptor", acceptor);
        body.put("spokenScript", null);
        mockMvc.perform(post("/internal/ai/call-result")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("수락 뒤 다시 온 ACCEPTED는 상태를 두고 수락자만 저장한다 (선택된 뒤에도), 대본은 콜백마다 남고 빈 값이 덮지 않는다")
    void acceptorCallback_savedEvenAfterSelect() throws Exception {
        Dispatch dispatch = callingDispatch();
        HospitalCall call = aiDialingCall(dispatch, 1);
        mockMvc.perform(post("/internal/ai/call-result")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("callId", call.getId(), "result", "ACCEPTED",
                                "transcript", "네, 가능합니다 / 네", "spokenScript", "119 구급대 응급환자 수용 문의입니다."))))
                .andExpect(status().isOk());

        acceptorCallback(call.getId(), "응급의학과 김가짜 간호사입니다");
        assertThat(call.getStatus()).isEqualTo(HospitalCallStatus.ACCEPTED);
        assertThat(call.getAcceptor()).isEqualTo("응급의학과 김가짜 간호사입니다");
        assertThat(call.getSpokenScript()).isEqualTo("119 구급대 응급환자 수용 문의입니다.");
        mockMvc.perform(get("/api/dispatches/" + dispatch.getId() + "/calls").header(PARAMEDIC_HEADER, "1"))
                .andExpect(jsonPath("$[0].acceptor").value("응급의학과 김가짜 간호사입니다"));

        // 수락자 없이 ACCEPTED가 또 와도(AI 재시도 등) 지워지지 않는다
        callback(call.getId(), "ACCEPTED");
        assertThat(call.getAcceptor()).isEqualTo("응급의학과 김가짜 간호사입니다");

        // 대원이 먼저 선택한 뒤에 수락자가 와도 남긴다
        HospitalCall selected = aiDialingCall(dispatch, 2);
        selected.accept();
        selected.select();
        acceptorCallback(selected.getId(), "외상센터 박가짜 수간호사");
        assertThat(selected.getStatus()).isEqualTo(HospitalCallStatus.SELECTED);
        assertThat(selected.getAcceptor()).isEqualTo("외상센터 박가짜 수간호사");

        // 취소된 호출에 온 ACCEPTED는 여전히 무시
        HospitalCall cancelled = aiDialingCall(dispatch, 3);
        cancelled.cancel();
        acceptorCallback(cancelled.getId(), "누군가");
        assertThat(cancelled.getAcceptor()).isNull();
    }

    @Test
    @DisplayName("CONFIRMING은 DIALING 시간 초과 대상이 아니고, 직접 전화로 넘겨받을 수 있으며, 병원 선택 시 취소된다")
    void confirming_isOpenButNotTimedOut() throws Exception {
        Dispatch dispatch = callingDispatch();
        HospitalCall confirming = aiDialingCall(dispatch, 1);
        confirming.confirming(LocalDateTime.now().plusSeconds(60));
        HospitalCall handover = aiDialingCall(dispatch, 2);
        handover.confirming(LocalDateTime.now().plusSeconds(60));
        HospitalCall accepted = aiDialingCall(dispatch, 3);
        accepted.accept();
        entityManager.flush();
        jdbcTemplate.update("UPDATE hospital_call SET called_at = ? WHERE dispatch_id = ?",
                LocalDateTime.now().minusSeconds(200), dispatch.getId());
        entityManager.clear();

        callScheduler.checkDialingTimeout();
        assertThat(hospitalCallRepository.findById(confirming.getId()).get().getStatus())
                .isEqualTo(HospitalCallStatus.CONFIRMING);

        mockMvc.perform(post("/api/calls/" + handover.getId() + "/direct").header(PARAMEDIC_HEADER, "1"))
                .andExpect(status().isOk());
        HospitalCall handedOver = hospitalCallRepository.findById(handover.getId()).get();
        assertThat(handedOver.getStatus()).isEqualTo(HospitalCallStatus.DIALING);
        assertThat(handedOver.getCaller()).isEqualTo(CallCaller.PARAMEDIC);

        mockMvc.perform(post("/api/dispatches/" + dispatch.getId() + "/select")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("hospitalCallId", accepted.getId()))))
                .andExpect(status().isOk());
        assertThat(hospitalCallRepository.findById(confirming.getId()).get().getStatus())
                .isEqualTo(HospitalCallStatus.CANCELLED);
    }

    @Test
    @DisplayName("CONFIRMING에 들어가면 이전 waitUntil 대신 확인 마감이 잡히고, 지나면 NO_ANSWER (AI 콜백이 끊긴 경우 안전장치)")
    void confirmingTimeout() throws Exception {
        HospitalCall call = aiDialingCall(callingDispatch(), 1);
        callback(call.getId(), "DOCTOR_CHECKING");
        LocalDateTime doctorWait = call.getWaitUntil();
        callback(call.getId(), "CONFIRMING");
        assertThat(call.getWaitUntil()).isBefore(doctorWait);

        callScheduler.checkDoctorCheckingTimeout();
        assertThat(call.getStatus()).isEqualTo(HospitalCallStatus.CONFIRMING);

        call.confirming(LocalDateTime.now().minusSeconds(1));
        callScheduler.checkDoctorCheckingTimeout();
        assertThat(call.getStatus()).isEqualTo(HospitalCallStatus.NO_ANSWER);
    }

    @Test
    @DisplayName("waitUntil이 지난 DOCTOR_CHECKING은 스케줄 검사에서 NO_ANSWER가 된다")
    void doctorCheckingTimeout() throws Exception {
        HospitalCall call = aiDialingCall(callingDispatch(), 1);
        call.doctorChecking(LocalDateTime.now().minusSeconds(1));

        callScheduler.checkDoctorCheckingTimeout();

        assertThat(call.getStatus()).isEqualTo(HospitalCallStatus.NO_ANSWER);
    }

    @Test
    @DisplayName("AI가 건 DIALING이 120초 넘게 콜백이 없으면 NO_ANSWER, 대원 직접 전화는 그대로")
    void dialingTimeout_onlyAiCalls() throws Exception {
        Dispatch dispatch = callingDispatch();
        HospitalCall aiCall = aiDialingCall(dispatch, 1);
        HospitalCall directCall = aiDialingCall(dispatch, 2);
        directCall.startDialing(CallCaller.PARAMEDIC);
        entityManager.flush();
        jdbcTemplate.update("UPDATE hospital_call SET called_at = ? WHERE dispatch_id = ?",
                LocalDateTime.now().minusSeconds(121), dispatch.getId());
        entityManager.clear();

        callScheduler.checkDialingTimeout();
        entityManager.flush();
        entityManager.clear();

        assertThat(hospitalCallRepository.findById(aiCall.getId()).get().getStatus()).isEqualTo(HospitalCallStatus.NO_ANSWER);
        assertThat(hospitalCallRepository.findById(directCall.getId()).get().getStatus()).isEqualTo(HospitalCallStatus.DIALING);
    }

    @Test
    @DisplayName("AI 발신 요청이 실패한 호출은 DIALING에 남지 않고 NO_ANSWER가 된다")
    void failedAiCall_becomesNoAnswer() throws Exception {
        HospitalCall call = aiDialingCall(callingDispatch(), 1);

        callStateMachine.failAiDialing(call.getId());

        assertThat(call.getStatus()).isEqualTo(HospitalCallStatus.NO_ANSWER);
    }

    @Test
    @DisplayName("병원 선택 시 선택한 호출은 SELECTED, 나머지는 CANCELLED, AI에 cancel 요청이 간다")
    void selectHospital_cancelsOthers() throws Exception {
        rollbackCleanupAndStartNew();
        Dispatch dispatch = callingDispatch();
        HospitalCall accepted = aiDialingCall(dispatch, 1);
        accepted.accept();
        HospitalCall otherAccepted = aiDialingCall(dispatch, 2);
        otherAccepted.accept();
        HospitalCall dialing = aiDialingCall(dispatch, 3);
        HospitalCall rejected = aiDialingCall(dispatch, 4);
        rejected.reject();
        mockAiServer.enqueueCancelSuccess();
        mockAiServer.enqueueCancelSuccess();

        mockMvc.perform(post("/api/dispatches/" + dispatch.getId() + "/select")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("hospitalCallId", accepted.getId()))))
                .andExpect(status().isOk());

        assertThat(accepted.getStatus()).isEqualTo(HospitalCallStatus.SELECTED);
        assertThat(otherAccepted.getStatus()).isEqualTo(HospitalCallStatus.CANCELLED);
        assertThat(dialing.getStatus()).isEqualTo(HospitalCallStatus.CANCELLED);
        assertThat(rejected.getStatus()).isEqualTo(HospitalCallStatus.REJECTED);

        // AI cancel은 커밋 뒤에 나가므로 테스트 트랜잭션을 커밋한다 (끝나면 이 출동 데이터만 지움)
        TestTransaction.flagForCommit();
        TestTransaction.end();

        try {
            RecordedRequest first = mockAiServer.takeRequest(5);
            RecordedRequest second = mockAiServer.takeRequest(5);
            assertThat(first).isNotNull();
            assertThat(second).isNotNull();
            assertThat(java.util.List.of(first.getPath(), second.getPath())).containsExactlyInAnyOrder(
                    "/call/" + otherAccepted.getId() + "/cancel", "/call/" + dialing.getId() + "/cancel");
        } finally {
            deleteCommittedDispatch(dispatch.getId());
        }
    }

    @Test
    @DisplayName("수락하지 않은 병원은 선택할 수 없다")
    void selectHospital_rejectsNonAccepted() throws Exception {
        Dispatch dispatch = callingDispatch();
        HospitalCall dialing = aiDialingCall(dispatch, 1);

        mockMvc.perform(post("/api/dispatches/" + dispatch.getId() + "/select")
                        .header(PARAMEDIC_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("hospitalCallId", dialing.getId()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("끝난 호출(취소·시간 초과)에 늦게 온 콜백은 200으로 무시하고, AI가 보낼 수 없는 결과는 400")
    void lateCallbackIgnored_andInvalidResultRejected() throws Exception {
        HospitalCall call = aiDialingCall(callingDispatch(), 1);
        call.cancel();

        callback(call.getId(), "ACCEPTED");
        assertThat(call.getStatus()).isEqualTo(HospitalCallStatus.CANCELLED);

        HospitalCall timedOut = aiDialingCall(call.getDispatch(), 3);
        timedOut.noAnswer();
        callback(timedOut.getId(), "ACCEPTED");
        assertThat(timedOut.getStatus()).isEqualTo(HospitalCallStatus.NO_ANSWER);

        HospitalCall other = aiDialingCall(call.getDispatch(), 2);
        mockMvc.perform(post("/internal/ai/call-result")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("callId", other.getId(), "result", "CANCELLED"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("다른 쪽이 먼저 바꾼 호출을 옛 상태로 덮어쓰면 낙관적 잠금으로 실패한다")
    void staleUpdate_isRejected() throws Exception {
        HospitalCall call = aiDialingCall(callingDispatch(), 1);
        entityManager.flush();
        // 다른 트랜잭션(예: AI 콜백)이 먼저 이 호출을 바꾼 상황
        jdbcTemplate.update("UPDATE hospital_call SET version = version + 1 WHERE id = ?", call.getId());

        callStateMachine.transition(call, HospitalCallStatus.NO_ANSWER, com.call91.call.domain.CallEventReason.TIMEOUT);

        assertThatThrownBy(entityManager::flush).isInstanceOf(jakarta.persistence.OptimisticLockException.class);
    }

    private void hospitalRespond(long hospitalId, Long callId, String result, String acceptor, int expectedStatus) throws Exception {
        java.util.Map<String, Object> body = new java.util.HashMap<>(Map.of("result", result));
        if (acceptor != null) body.put("acceptor", acceptor);
        mockMvc.perform(post("/api/hospitals/" + hospitalId + "/calls/" + callId + "/response")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().is(expectedStatus));
    }

    @Test
    @DisplayName("병원 요청 목록: 위급한 순(KTAS → 요청 시각), 동시 요청 수·정책·대본, 대기(QUEUED)는 안 보임")
    void hospitalRequests_urgentFirst() throws Exception {
        Dispatch ktas3 = callingDispatch();
        ktas3.confirmPatientInfo(3, com.call91.dispatch.domain.EmergencyCategory.OTHER);
        HospitalCall older = aiDialingCall(ktas3, 1);
        older.updateCallResult(null, null, null, "119 구급대 응급환자 수용 문의입니다.");
        aiDialingCall(ktas3, 2);

        Dispatch ktas1 = callingDispatch();
        ktas1.confirmPatientInfo(1, com.call91.dispatch.domain.EmergencyCategory.CARDIAC_ARREST);
        HospitalCall urgent = aiDialingCall(ktas1, 1);

        Dispatch queuedOnly = callingDispatch();
        hospitalCallRepository.save(new HospitalCall(queuedOnly, hospitalRepository.findById(1L).get(), 1, 5.0, 15, null));
        entityManager.flush();

        mockMvc.perform(get("/api/hospitals/1/requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].callId").value(urgent.getId()))
                .andExpect(jsonPath("$[0].ktasLevel").value(1))
                .andExpect(jsonPath("$[1].callId").value(older.getId()))
                .andExpect(jsonPath("$[1].parallelCount").value(2))
                .andExpect(jsonPath("$[1].policy.initial").value(2))
                .andExpect(jsonPath("$[1].policy.intervalSec").value(90))
                .andExpect(jsonPath("$[1].spokenScript").value("119 구급대 응급환자 수용 문의입니다."))
                .andExpect(jsonPath("$[1].teamName").isNotEmpty());

        mockMvc.perform(get("/api/hospitals/999999/requests")).andExpect(status().isNotFound());

        // 출동이 끝나면 선택됐던 호출(SELECTED)도 진행 중 목록에서 빠지고, 전체 기록에는 남는다
        urgent.accept();
        urgent.select();
        ktas1.close();
        entityManager.flush();
        mockMvc.perform(get("/api/hospitals/1/requests"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].callId").value(older.getId()));
        mockMvc.perform(get("/api/hospitals/1/requests?active=false"))
                .andExpect(jsonPath("$[?(@.callId == " + urgent.getId() + ")].status").value("SELECTED"));
    }

    @Test
    @DisplayName("병원 화면 수락: 상태·수락자·기록(HOSPITAL_SCREEN), AI 늦은 콜백은 무시, AI 통화는 커밋 뒤 취소")
    void hospitalScreenAccept_cancelsAiAfterCommit() throws Exception {
        rollbackCleanupAndStartNew();
        Dispatch dispatch = callingDispatch();
        HospitalCall call = aiDialingCall(dispatch, 1);
        drainAiRequests();
        mockAiServer.enqueueCancelSuccess();

        hospitalRespond(1, call.getId(), "ACCEPTED", "응급실 김철수 간호사", 200);
        assertThat(mockAiServer.takeRequest(1)).as("커밋 전에는 AI 취소를 보내지 않는다").isNull();

        HospitalCall after = hospitalCallRepository.findById(call.getId()).get();
        assertThat(after.getStatus()).isEqualTo(HospitalCallStatus.ACCEPTED);
        assertThat(after.getAcceptor()).isEqualTo("응급실 김철수 간호사");
        assertThat(callEventRepository.findByHospitalCallIdOrderByOccurredAtAsc(call.getId()))
                .extracting(com.call91.call.domain.CallEvent::getReason)
                .contains(com.call91.call.domain.CallEventReason.HOSPITAL_SCREEN);

        // 두 번 눌러도 오류 없음, AI가 끊기며 보낸 늦은 콜백은 수락을 뒤집지 않는다
        hospitalRespond(1, call.getId(), "ACCEPTED", null, 200);
        callback(call.getId(), "NO_ANSWER");
        assertThat(hospitalCallRepository.findById(call.getId()).get().getStatus()).isEqualTo(HospitalCallStatus.ACCEPTED);

        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            RecordedRequest cancel = mockAiServer.takeRequest(5);
            assertThat(cancel).isNotNull();
            assertThat(cancel.getPath()).isEqualTo("/call/" + call.getId() + "/cancel");
            assertThat(mockAiServer.takeRequest(1)).as("취소는 한 번만").isNull();
        } finally {
            deleteCommittedDispatch(dispatch.getId());
        }
    }

    @Test
    @DisplayName("병원 화면 응답 거부: 다른 병원 호출은 404, 허용 안 된 결과·끝난 호출·대기 호출은 400")
    void hospitalScreen_rejectsInvalid() throws Exception {
        Dispatch dispatch = callingDispatch();
        HospitalCall call = aiDialingCall(dispatch, 1);
        HospitalCall queued = hospitalCallRepository.save(
                new HospitalCall(dispatch, hospitalRepository.findById(2L).get(), 2, 5.0, 15, null));

        hospitalRespond(2, call.getId(), "ACCEPTED", null, 404);
        hospitalRespond(1, call.getId(), "SELECTED", null, 400);
        hospitalRespond(2, queued.getId(), "ACCEPTED", null, 400);
        hospitalRespond(1, call.getId(), "ACCEPTED", null, 200);
        hospitalRespond(1, call.getId(), "REJECTED", null, 400);
        hospitalRespond(1, call.getId(), "FOO", null, 400);
    }

    @Test
    @DisplayName("병원 화면에서 의사 확인 중을 누른 뒤 AI가 끊기며 보낸 늦은 콜백은 무시하고, 화면 최종 응답은 받는다")
    void hospitalScreenDoctorChecking_ignoresLateAiCallback() throws Exception {
        Dispatch dispatch = callingDispatch();
        HospitalCall call = aiDialingCall(dispatch, 1);

        hospitalRespond(1, call.getId(), "DOCTOR_CHECKING", null, 200);
        assertThat(call.getStatus()).isEqualTo(HospitalCallStatus.DOCTOR_CHECKING);
        assertThat(call.getWaitUntil()).isNotNull();

        callback(call.getId(), "NO_ANSWER");
        assertThat(call.getStatus()).isEqualTo(HospitalCallStatus.DOCTOR_CHECKING);

        hospitalRespond(1, call.getId(), "REJECTED", null, 200);
        assertThat(call.getStatus()).isEqualTo(HospitalCallStatus.REJECTED);
        mockMvc.perform(get("/api/hospitals/1/requests")).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/hospitals/1/requests?active=false")).andExpect(jsonPath("$[0].status").value("REJECTED"));
    }

    @Test
    @DisplayName("수용 확정 뒤: 대시보드에 남은 거리·도착 예정·수락 시각, 도착 기록은 병원이 표시한 불일치를 반영하고 두 번째는 409")
    void selectedRequest_arrivalFields_andArrivalOnce() throws Exception {
        Dispatch dispatch = callingDispatch();
        dispatch.confirmPatientInfo(2, com.call91.dispatch.domain.EmergencyCategory.OTHER);
        HospitalCall call = aiDialingCall(dispatch, 1);
        call.accept();
        call.select();
        dispatch.selectHospital(call.getHospital());
        dispatchLocationRepository.save(new com.call91.dispatch.domain.DispatchLocation(dispatch, 35.18, 128.09, 3.2, 600));
        entityManager.flush();

        mockMvc.perform(get("/api/hospitals/1/requests"))
                .andExpect(jsonPath("$[0].callId").value(call.getId()))
                .andExpect(jsonPath("$[0].remainingKm").value(3.2))
                .andExpect(jsonPath("$[0].arrivalAt").isNotEmpty())
                .andExpect(jsonPath("$[0].respondedAt").isNotEmpty())
                .andExpect(jsonPath("$[0].arrivalRecorded").value(false));

        Long staffId = jdbcTemplate.queryForObject("SELECT id FROM hospital_staff WHERE hospital_id = 1 ORDER BY id LIMIT 1", Long.class);
        String arrival = objectMapper.writeValueAsString(Map.of(
                "actualKtasLevel", 2, "actualCondition", "{\"bloodPressure\":\"80/50\"}",
                "mismatch", true, "note", "혈압 90/60 → 80/50 (악화)"));
        mockMvc.perform(post("/api/dispatches/" + dispatch.getId() + "/arrival")
                        .header("X-Hospital-Staff-Id", staffId)
                        .contentType(MediaType.APPLICATION_JSON).content(arrival))
                .andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForObject("SELECT mismatch FROM arrival_comparison WHERE dispatch_id = ?",
                Boolean.class, dispatch.getId())).as("KTAS가 같아도 병원이 표시한 불일치는 남는다").isTrue();

        mockMvc.perform(get("/api/hospitals/1/requests"))
                .andExpect(jsonPath("$[0].arrivalRecorded").value(true));
        mockMvc.perform(post("/api/dispatches/" + dispatch.getId() + "/arrival")
                        .header("X-Hospital-Staff-Id", staffId)
                        .contentType(MediaType.APPLICATION_JSON).content(arrival))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("R001"));
    }

    private void linkDecision(String token, String decision, String name, int expectedStatus) throws Exception {
        mockMvc.perform(post("/api/links/" + token + "/decision")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("decision", decision, "name", name))))
                .andExpect(status().is(expectedStatus));
    }

    @Test
    @DisplayName("담당의 링크: 의사 확인 중 요청을 링크로 보고 수용 결정, 기록은 DOCTOR_LINK, 두 번째는 409, 늦은 AI 콜백 무시")
    void doctorLink_viewAndDecide() throws Exception {
        Dispatch dispatch = callingDispatch();
        HospitalCall call = aiDialingCall(dispatch, 1);
        String token = call.getDecisionToken();
        hospitalRespond(1, call.getId(), "DOCTOR_CHECKING", "응급실 최간호", 200);

        mockMvc.perform(get("/api/hospitals/1/requests"))
                .andExpect(jsonPath("$[0].doctorChecked").value(true))
                .andExpect(jsonPath("$[0].doctorLink").value(org.hamcrest.Matchers.endsWith("/doctor?t=" + token)))
                .andExpect(jsonPath("$[0].arrivalMismatch").doesNotExist());
        mockMvc.perform(get("/api/links/" + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.request.callId").value(call.getId()))
                .andExpect(jsonPath("$.requestedBy").value("응급실 최간호"))
                .andExpect(jsonPath("$.requestedAt").isNotEmpty())
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andExpect(jsonPath("$.decided").doesNotExist());

        linkDecision(token, "ACCEPTED", "", 400);
        linkDecision(token, "ACCEPTED", "심장내과 김교수", 200);
        assertThat(call.getStatus()).isEqualTo(HospitalCallStatus.ACCEPTED);
        assertThat(call.getAcceptor()).isEqualTo("심장내과 김교수");
        assertThat(callEventRepository.findByHospitalCallIdOrderByOccurredAtAsc(call.getId()))
                .extracting(com.call91.call.domain.CallEvent::getReason)
                .contains(com.call91.call.domain.CallEventReason.DOCTOR_LINK);

        callback(call.getId(), "NO_ANSWER");
        assertThat(call.getStatus()).isEqualTo(HospitalCallStatus.ACCEPTED);

        mockMvc.perform(get("/api/links/" + token))
                .andExpect(jsonPath("$.decided.decision").value("ACCEPTED"))
                .andExpect(jsonPath("$.decided.name").value("심장내과 김교수"))
                .andExpect(jsonPath("$.requestedBy").doesNotExist());
        mockMvc.perform(get("/api/links/없는-토큰")).andExpect(status().isNotFound());

        // 병원 화면이 다시 수락을 눌러도 담당의 이름은 남는다
        hospitalRespond(1, call.getId(), "ACCEPTED", "응급실 최간호", 200);
        assertThat(call.getAcceptor()).isEqualTo("심장내과 김교수");

        // 출동이 끝나면 링크는 닫힌다
        dispatch.close();
        entityManager.flush();
        mockMvc.perform(get("/api/links/" + token)).andExpect(status().isNotFound());
        dispatch.startCalling(DispatchCallMode.AI);
        entityManager.flush();

        linkDecision(token, "REJECTED", "심장내과 김교수", 409);
    }

    @Test
    @DisplayName("담당의 링크: 결정 없이 끝난(무응답) 요청은 만료로 404")
    void doctorLink_expiredIs404() throws Exception {
        Dispatch dispatch = callingDispatch();
        HospitalCall call = aiDialingCall(dispatch, 1);
        callback(call.getId(), "NO_ANSWER");

        mockMvc.perform(get("/api/links/" + call.getDecisionToken())).andExpect(status().isNotFound());
        linkDecision(call.getDecisionToken(), "ACCEPTED", "심장내과 김교수", 404);
    }
}
