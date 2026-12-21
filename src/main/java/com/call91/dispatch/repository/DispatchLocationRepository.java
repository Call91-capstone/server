package com.call91.dispatch.repository;

import com.call91.dispatch.domain.DispatchLocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DispatchLocationRepository extends JpaRepository<DispatchLocation, Long> {
    List<DispatchLocation> findByDispatchIdOrderByRecordedAtDesc(Long dispatchId);

    Optional<DispatchLocation> findTopByDispatchIdOrderByRecordedAtDesc(Long dispatchId);
}
