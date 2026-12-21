package com.call91.paramedic.repository;

import com.call91.paramedic.domain.Paramedic;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ParamedicRepository extends JpaRepository<Paramedic, Long> {
    List<Paramedic> findByTeamId(Long teamId);

    Optional<Paramedic> findByTeamIdAndId(Long teamId, Long id);
}
