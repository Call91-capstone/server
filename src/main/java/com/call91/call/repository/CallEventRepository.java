package com.call91.call.repository;

import com.call91.call.domain.CallEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CallEventRepository extends JpaRepository<CallEvent, Long> {
    List<CallEvent> findByHospitalCallIdOrderByOccurredAtAsc(Long hospitalCallId);

    boolean existsByHospitalCallIdAndReason(Long hospitalCallId, com.call91.call.domain.CallEventReason reason);
}
