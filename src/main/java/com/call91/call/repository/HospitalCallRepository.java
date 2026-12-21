package com.call91.call.repository;

import com.call91.call.domain.HospitalCall;
import com.call91.call.domain.HospitalCallStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HospitalCallRepository extends JpaRepository<HospitalCall, Long> {
    // 조회 API가 트랜잭션 밖에서 병원 이름을 읽으므로 함께 가져온다
    @EntityGraph(attributePaths = {"hospital", "dispatch"})
    List<HospitalCall> findByDispatchId(Long dispatchId);

    Optional<HospitalCall> findByDispatchIdAndHospitalId(Long dispatchId, Long hospitalId);

    List<HospitalCall> findByDispatchIdAndStatusIn(Long dispatchId, List<HospitalCallStatus> statuses);

    List<HospitalCall> findByDispatchIdOrderBySequenceNoAsc(Long dispatchId);

    List<HospitalCall> findByStatus(HospitalCallStatus status);

    // 병원 대시보드: 트랜잭션 안에서 읽지만 줄마다 출동·팀·대원을 따로 부르지 않게 함께 가져온다
    @EntityGraph(attributePaths = {"hospital", "dispatch", "dispatch.team", "dispatch.paramedic"})
    List<HospitalCall> findByHospitalIdAndStatusIn(Long hospitalId, java.util.Collection<HospitalCallStatus> statuses);

    @EntityGraph(attributePaths = {"hospital", "dispatch", "dispatch.team", "dispatch.paramedic"})
    Optional<HospitalCall> findByDecisionToken(String decisionToken);

    long countByDispatchIdAndStatusIn(Long dispatchId, java.util.Collection<HospitalCallStatus> statuses);
}
