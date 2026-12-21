package com.call91.hospital.repository;

import com.call91.hospital.domain.HospitalStaff;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HospitalStaffRepository extends JpaRepository<HospitalStaff, Long> {
    List<HospitalStaff> findByHospitalId(Long hospitalId);

    Optional<HospitalStaff> findByHospitalIdAndId(Long hospitalId, Long id);
}
