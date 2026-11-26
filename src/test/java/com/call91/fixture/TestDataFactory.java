package com.call91.fixture;

import com.call91.paramedic.domain.Paramedic;
import com.call91.paramedic.repository.ParamedicRepository;
import com.call91.team.domain.Team;
import com.call91.team.repository.TeamRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 테스트 데이터 Factory
 * - 테스트에 필요한 기본 엔티티 생성 및 관리
 * - Seed 데이터 의존성 제거
 */
@Component
@Transactional
public class TestDataFactory {

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private ParamedicRepository paramedicRepository;

    /**
     * 테스트용 팀 조회 또는 생성
     * - ID 1번 팀이 없으면 생성
     */
    public Team getOrCreateTestTeam() {
        return teamRepository.findById(1L)
                .orElseGet(() -> {
                    Team team = new Team("테스트 119안전센터");
                    return teamRepository.save(team);
                });
    }

    /**
     * 테스트용 대원 조회 또는 생성
     * - ID 1번 대원이 없으면 생성
     */
    public Paramedic getOrCreateTestParamedic() {
        Team team = getOrCreateTestTeam();

        return paramedicRepository.findById(1L)
                .orElseGet(() -> {
                    Paramedic paramedic = new Paramedic(team, "테스트 대원");
                    return paramedicRepository.save(paramedic);
                });
    }

    /**
     * 테스트용 팀 및 대원을 모두 준비
     * - 테스트 시작 전 호출
     */
    public void prepareTestData() {
        getOrCreateTestTeam();
        getOrCreateTestParamedic();
    }
}
