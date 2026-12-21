package com.call91.hospital.repository;

import com.call91.hospital.domain.HospitalFacility;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HospitalFacilityRepository extends JpaRepository<HospitalFacility, Long> {
    List<HospitalFacility> findByHospitalId(Long hospitalId);

    List<HospitalFacility> findByHospitalIdIn(List<Long> hospitalIds);
}
