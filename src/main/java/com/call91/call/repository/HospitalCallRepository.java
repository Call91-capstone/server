package com.call91.call.repository;

import com.call91.call.domain.HospitalCall;
import com.call91.call.domain.HospitalCallStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HospitalCallRepository extends JpaRepository<HospitalCall, Long> {
    List<HospitalCall> findByDispatchId(Long dispatchId);

    Optional<HospitalCall> findByDispatchIdAndHospitalId(Long dispatchId, Long hospitalId);

    List<HospitalCall> findByDispatchIdAndStatusIn(Long dispatchId, List<HospitalCallStatus> statuses);

    List<HospitalCall> findByDispatchIdOrderBySequenceNoAsc(Long dispatchId);

    List<HospitalCall> findByStatus(HospitalCallStatus status);
}
