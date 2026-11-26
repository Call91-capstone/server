package com.call91;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Transactional
public abstract class IntegrationTestBase {

    @Autowired
    protected WebApplicationContext context;

    protected MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        // MockMvc 초기화
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .build();
    }

    /**
     * 테스트용 헤더 생성 헬퍼
     */
    protected static final String PARAMEDIC_HEADER = "X-Paramedic-Id";

    protected String paramedicHeader(Long paramedicId) {
        return String.valueOf(paramedicId);
    }
}
