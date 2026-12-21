package com.call91.patient.repository;

import com.call91.patient.domain.PatientRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PatientRecordRepository extends JpaRepository<PatientRecord, Long> {
    Optional<PatientRecord> findByDispatchId(Long dispatchId);
}
