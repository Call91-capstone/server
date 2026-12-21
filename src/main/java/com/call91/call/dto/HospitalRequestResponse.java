package com.call91.call.dto;

import com.call91.call.domain.CallCaller;
import com.call91.call.domain.CallMode;
import com.call91.call.domain.CallPolicy;
import com.call91.call.domain.HospitalCallStatus;
import com.call91.dispatch.domain.EmergencyCategory;
import com.call91.patient.domain.PatientRecord;

import java.time.LocalDateTime;

// 병원 대시보드 요청 목록의 한 줄 (TOSS 26-1)
public record HospitalRequestResponse(
        Long callId,
        Long dispatchId,
        HospitalCallStatus status,
        CallCaller caller,
        Integer ktasLevel,
        EmergencyCategory category,
        LocalDateTime calledAt,
        LocalDateTime waitUntil,
        Integer etaMin,
        Double distanceKm,
        String teamName,
        String paramedicName,
        PatientRecord patient,      // GET /api/dispatches/{id}/patient 와 같은 모양. 음성 분석 전이면 null
        String spokenScript,
        String acceptor,
        long parallelCount,         // 이 환자를 지금 기다리는 병원 수 (발신·확인 중·의사 확인·수락)
        Policy policy,              // 대원 직접 전화 모드이거나 KTAS가 없으면 null
        LocalDateTime respondedAt,  // 이 병원이 응답(수락 등)한 시각
        LocalDateTime arrivalAt,    // SELECTED일 때만: 최근 GPS 기록 시각 + 남은 시간. 위치가 없으면 null
        Double remainingKm,         // SELECTED일 때만: 최근 GPS 기준 남은 거리
        boolean arrivalRecorded,    // 도착 기록을 이미 남겼는지 (출동당 한 번)
        boolean doctorChecked,      // 한 번이라도 의사 확인 중(DOCTOR_CHECKING)을 거쳤는지
        Boolean arrivalMismatch,    // 도착 기록의 불일치 여부. 기록이 없으면 null
        String doctorLink           // 담당의 링크. 아직 답할 수 있는 요청(발신·확인 중·의사 확인)만, 아니면 null
) {
    public record Policy(CallMode mode, Integer initial, Integer intervalSec, Integer step) {
        public static Policy from(CallPolicy p) {
            return new Policy(p.getMode(), p.getInitialBatchSize(), p.getIntervalSec(), p.getAddCount());
        }
    }
}
