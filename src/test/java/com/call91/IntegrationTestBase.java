package com.call91;

import com.call91.call.repository.CallEventRepository;
import com.call91.call.repository.HospitalCallRepository;
import com.call91.dispatch.repository.DispatchRepository;
import com.call91.fixture.TestDataFactory;
import com.call91.notification.repository.SummaryMessageRepository;
import com.call91.patient.repository.PatientRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * 통합 테스트 베이스 클래스
 * - 로컬 PostgreSQL 사용 (Docker Compose)
 * - 모든 Spring Bean 로드
 * - MockMvc로 HTTP 요청 테스트
 * - @Transactional로 각 테스트 후 롤백
 * - @BeforeEach에서 테스트 데이터 정리
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Transactional
public abstract class IntegrationTestBase {

    @Autowired
    protected WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbcTemplateForCleanup;

    @Autowired(required = false)
    protected DispatchRepository dispatchRepository;

    @Autowired(required = false)
    protected PatientRecordRepository patientRecordRepository;

    @Autowired(required = false)
    protected HospitalCallRepository hospitalCallRepository;

    @Autowired(required = false)
    protected CallEventRepository callEventRepository;

    @Autowired(required = false)
    protected SummaryMessageRepository summaryMessageRepository;

    @Autowired(required = false)
    protected TestDataFactory testDataFactory;

    protected MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        // MockMvc 초기화
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .build();

        // 테스트 데이터 정리 (외래 키 순서 고려)
        cleanupTestData();

        // 테스트 기본 데이터 준비 (팀, 대원 등)
        if (testDataFactory != null) {
            testDataFactory.prepareTestData();
        }
    }

    /**
     * 테스트 데이터 정리
     * - 외래 키 제약조건을 고려하여 역순으로 삭제
     */
    protected void cleanupTestData() {
        if (callEventRepository != null) {
            callEventRepository.deleteAll();
        }
        if (summaryMessageRepository != null) {
            summaryMessageRepository.deleteAll();
        }
        if (hospitalCallRepository != null) {
            hospitalCallRepository.deleteAll();
        }
        if (patientRecordRepository != null) {
            patientRecordRepository.deleteAll();
        }
        // 출동을 참조하는 표 (활력징후·위치)를 먼저 지운다
        jdbcTemplateForCleanup.update("DELETE FROM arrival_comparison");
        jdbcTemplateForCleanup.update("DELETE FROM vital_sign_log");
        jdbcTemplateForCleanup.update("DELETE FROM dispatch_location");
        if (dispatchRepository != null) {
            dispatchRepository.deleteAll();
        }
    }

    /**
     * 테스트용 헤더 생성 헬퍼
     */
    protected static final String PARAMEDIC_HEADER = "X-Paramedic-Id";

    protected String paramedicHeader(Long paramedicId) {
        return String.valueOf(paramedicId);
    }
}
