package com.call91.call.repository;

import com.call91.call.domain.CallPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CallPolicyRepository extends JpaRepository<CallPolicy, Long> {
    Optional<CallPolicy> findByKtasLevel(Integer ktasLevel);
}
