package com.call91.dispatch.repository;

import com.call91.dispatch.domain.Dispatch;
import com.call91.dispatch.domain.DispatchStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DispatchRepository extends JpaRepository<Dispatch, Long> {
    List<Dispatch> findByTeamId(Long teamId);

    List<Dispatch> findByParamedicId(Long paramedicId);

    List<Dispatch> findByStatus(DispatchStatus status);
}
