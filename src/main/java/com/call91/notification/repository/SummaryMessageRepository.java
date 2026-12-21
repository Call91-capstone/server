package com.call91.notification.repository;

import com.call91.notification.domain.SummaryMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SummaryMessageRepository extends JpaRepository<SummaryMessage, Long> {
    List<SummaryMessage> findByHospitalCallId(Long hospitalCallId);
}
