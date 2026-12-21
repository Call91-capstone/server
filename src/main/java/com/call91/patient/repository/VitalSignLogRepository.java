package com.call91.patient.repository;

import com.call91.patient.domain.VitalSignLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VitalSignLogRepository extends JpaRepository<VitalSignLog, Long> {
    List<VitalSignLog> findByDispatchIdOrderByRecordedAtAsc(Long dispatchId);
}
