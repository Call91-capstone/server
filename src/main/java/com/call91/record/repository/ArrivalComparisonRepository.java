package com.call91.record.repository;

import com.call91.record.domain.ArrivalComparison;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ArrivalComparisonRepository extends JpaRepository<ArrivalComparison, Long> {
    Optional<ArrivalComparison> findByDispatchId(Long dispatchId);

    boolean existsByDispatchId(Long dispatchId);

    List<ArrivalComparison> findByHospitalId(Long hospitalId);

    List<ArrivalComparison> findByMismatchTrue();
}
