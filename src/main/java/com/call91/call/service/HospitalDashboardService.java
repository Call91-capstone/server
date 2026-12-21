package com.call91.call.service;

import com.call91.ai.AiClient;
import com.call91.call.domain.CallCaller;
import com.call91.call.domain.CallEvent;
import com.call91.call.domain.CallEventReason;
import com.call91.call.domain.HospitalCall;
import com.call91.call.domain.HospitalCallStatus;
import com.call91.call.dto.DoctorLinkResponse;
import com.call91.call.dto.HospitalRequestResponse;
import com.call91.call.repository.CallEventRepository;
import com.call91.call.repository.CallPolicyRepository;
import com.call91.call.repository.HospitalCallRepository;
import com.call91.dispatch.domain.Dispatch;
import com.call91.dispatch.domain.DispatchCallMode;
import com.call91.dispatch.domain.DispatchLocation;
import com.call91.dispatch.domain.DispatchStatus;
import com.call91.dispatch.repository.DispatchLocationRepository;
import com.call91.global.error.BusinessException;
import com.call91.global.error.ErrorCode;
import com.call91.hospital.repository.HospitalRepository;
import com.call91.patient.repository.PatientRecordRepository;
import com.call91.record.domain.ArrivalComparison;
import com.call91.record.repository.ArrivalComparisonRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.call91.call.domain.HospitalCallStatus.*;

/**
 * 병원(응급실) 대시보드: 이 병원에 온 요청 목록과 화면 응답 (TOSS 26절)
 */
@Service
@Transactional
public class HospitalDashboardService {

    private static final Logger log = LoggerFactory.getLogger(HospitalDashboardService.class);

    // 진행 중 요청: 병원에 연락이 간 뒤 아직 끝나지 않은 것 (수락·선택 포함)
    private static final Set<HospitalCallStatus> ACTIVE = EnumSet.of(DIALING, CONFIRMING, DOCTOR_CHECKING, ACCEPTED, SELECTED);
    // 전체 기록: 병원이 모르는 대기(QUEUED)만 뺀다
    private static final Set<HospitalCallStatus> CONTACTED = EnumSet.complementOf(EnumSet.of(QUEUED));
    // 이 환자를 동시에 기다리는 병원
    private static final Set<HospitalCallStatus> WAITING = EnumSet.of(DIALING, CONFIRMING, DOCTOR_CHECKING, ACCEPTED);
    private static final Set<HospitalCallStatus> SCREEN_RESULTS = EnumSet.of(ACCEPTED, DOCTOR_CHECKING, REJECTED);
    // 화면에서 답할 수 있는 상태: 연락이 갔고 아직 결론이 나지 않음
    private static final Set<HospitalCallStatus> ANSWERABLE = EnumSet.of(DIALING, CONFIRMING, DOCTOR_CHECKING);
    // 수용 여부가 정해진 상태 (링크 결정 409 기준)
    private static final Set<HospitalCallStatus> DECIDED = EnumSet.of(ACCEPTED, SELECTED, REJECTED);

    private static final Set<DispatchStatus> ENDED_DISPATCH = EnumSet.of(DispatchStatus.CLOSED, DispatchStatus.CANCELLED);

    // 위급한 순: KTAS 낮은 순 → 먼저 온 요청
    private static final Comparator<HospitalCall> URGENT_FIRST = Comparator
            .comparing((HospitalCall c) -> c.getDispatch().getKtasLevel(), Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(HospitalCall::getCalledAt, Comparator.nullsLast(Comparator.naturalOrder()));

    private final HospitalRepository hospitalRepository;
    private final HospitalCallRepository hospitalCallRepository;
    private final PatientRecordRepository patientRecordRepository;
    private final CallPolicyRepository callPolicyRepository;
    private final CallStateMachine callStateMachine;
    private final AiClient aiClient;
    private final DispatchLocationRepository dispatchLocationRepository;
    private final ArrivalComparisonRepository arrivalComparisonRepository;
    private final CallEventRepository callEventRepository;
    private final DoctorLinks doctorLinks;

    public HospitalDashboardService(HospitalRepository hospitalRepository,
                                    HospitalCallRepository hospitalCallRepository,
                                    PatientRecordRepository patientRecordRepository,
                                    CallPolicyRepository callPolicyRepository,
                                    CallStateMachine callStateMachine,
                                    AiClient aiClient,
                                    DispatchLocationRepository dispatchLocationRepository,
                                    ArrivalComparisonRepository arrivalComparisonRepository,
                                    CallEventRepository callEventRepository,
                                    DoctorLinks doctorLinks) {
        this.hospitalRepository = hospitalRepository;
        this.hospitalCallRepository = hospitalCallRepository;
        this.patientRecordRepository = patientRecordRepository;
        this.callPolicyRepository = callPolicyRepository;
        this.callStateMachine = callStateMachine;
        this.aiClient = aiClient;
        this.dispatchLocationRepository = dispatchLocationRepository;
        this.arrivalComparisonRepository = arrivalComparisonRepository;
        this.callEventRepository = callEventRepository;
        this.doctorLinks = doctorLinks;
    }

    @Transactional(readOnly = true)
    public List<HospitalRequestResponse> getRequests(Long hospitalId, boolean active) {
        if (!hospitalRepository.existsById(hospitalId)) {
            throw new BusinessException(ErrorCode.HOSPITAL_NOT_FOUND);
        }
        return hospitalCallRepository.findByHospitalIdAndStatusIn(hospitalId, active ? ACTIVE : CONTACTED).stream()
                // 출동이 끝나도 선택된 호출은 SELECTED로 남는다. 진행 중 목록에서는 끝난·취소된 출동을 뺀다
                .filter(c -> !active || !ENDED_DISPATCH.contains(c.getDispatch().getStatus()))
                .sorted(URGENT_FIRST)
                .map(this::toResponse)
                .toList();
    }

    /**
     * 병원이 화면에서 수락·의사 확인 중·거절을 누름. AI 콜백과 같은 상태 전이를 탄다.
     * AI가 이 병원과 통화 중이면 화면 응답으로 확정하고 AI 통화는 끊는다 (이중 확정 방지)
     */
    public void respond(Long hospitalId, Long callId, String result, String acceptor) {
        HospitalCall call = hospitalCallRepository.findById(callId)
                .filter(c -> c.getHospital().getId().equals(hospitalId)) // 다른 병원 호출은 없는 것으로 본다
                .orElseThrow(() -> new BusinessException(ErrorCode.HOSPITAL_CALL_NOT_FOUND));

        HospitalCallStatus toStatus = HospitalCallStatus.valueOf(result);
        if (!SCREEN_RESULTS.contains(toStatus)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE,
                    "병원 응답은 ACCEPTED, DOCTOR_CHECKING, REJECTED만 허용됩니다: " + toStatus);
        }

        // 이미 수락한 병원이 다시 누른 경우 (두 번 눌러도 오류 없이). 수락자는 비어 있을 때만 채운다 (담당의 링크로 정한 이름을 덮지 않게)
        if (toStatus == ACCEPTED && (call.getStatus() == ACCEPTED || call.getStatus() == SELECTED)) {
            if (call.getAcceptor() == null) {
                call.updateCallResult(null, null, acceptor, null);
            }
            return;
        }
        if (!ANSWERABLE.contains(call.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_CALL_STATUS_TRANSITION,
                    "이미 끝났거나 아직 요청하지 않은 호출입니다: " + call.getStatus());
        }

        decide(call, toStatus, acceptor, CallEventReason.HOSPITAL_SCREEN);
        log.info("Hospital screen response: hospitalId={}, callId={}, result={}", hospitalId, callId, toStatus);
    }

    /**
     * 병원 문자·담당의 링크로 요청 보기 (TOSS 30-1). 없는 토큰, 결정 없이 끝났거나 회신 제한이 지난 요청은 404
     */
    @Transactional(readOnly = true)
    public DoctorLinkResponse getLink(String token) {
        HospitalCall call = findLink(token);
        List<CallEvent> events = callEventRepository.findByHospitalCallIdOrderByOccurredAtAsc(call.getId());
        DoctorLinkResponse.Decided decided = decidedOf(call, events);
        if (decided == null) {
            requireOpen(call);
        }
        LocalDateTime requestedAt = events.stream()
                .filter(e -> e.getToStatus() == DOCTOR_CHECKING)
                .map(CallEvent::getOccurredAt)
                .reduce((first, last) -> last).orElse(null);
        return new DoctorLinkResponse(toResponse(call),
                decided == null ? call.getAcceptor() : null, // 결정 뒤 acceptor 칸은 결정한 사람 이름이다
                requestedAt, call.getWaitUntil(), decided);
    }

    /**
     * 링크로 수용 가능·불가 결정 (TOSS 30-2). 병원 화면 응답과 같은 상태 전이, 결정한 사람은 acceptor에 남는다
     */
    public void decideByLink(String token, String decision, String name) {
        HospitalCall call = findLink(token);
        HospitalCallStatus toStatus = HospitalCallStatus.valueOf(decision);
        if (toStatus != ACCEPTED && toStatus != REJECTED) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "결정은 ACCEPTED, REJECTED만 허용됩니다: " + toStatus);
        }
        if (DECIDED.contains(call.getStatus())) {
            throw new BusinessException(ErrorCode.CALL_ALREADY_DECIDED);
        }
        requireOpen(call);
        decide(call, toStatus, name, CallEventReason.DOCTOR_LINK);
        log.info("Doctor link decision: callId={}, decision={}", call.getId(), toStatus);
    }

    private HospitalCall findLink(String token) {
        return hospitalCallRepository.findByDecisionToken(token)
                // 출동이 끝나면 환자 정보가 링크로 계속 보이지 않게 막는다
                .filter(c -> !ENDED_DISPATCH.contains(c.getDispatch().getStatus()))
                .orElseThrow(() -> new BusinessException(ErrorCode.DECISION_LINK_NOT_FOUND));
    }

    // 아직 답할 수 있는 요청인지: 결정 없이 끝났거나(무응답·취소) 회신 제한이 지났으면 만료로 본다
    private void requireOpen(HospitalCall call) {
        // 스케줄러가 NO_ANSWER로 바꾸기 전이라도 회신 제한(의사 확인·수락 확인)이 지났으면 만료
        boolean expired = call.getStatus() != DIALING && call.getWaitUntil() != null
                && LocalDateTime.now().isAfter(call.getWaitUntil());
        if (!ANSWERABLE.contains(call.getStatus()) || expired) {
            throw new BusinessException(ErrorCode.DECISION_LINK_NOT_FOUND);
        }
    }

    private static DoctorLinkResponse.Decided decidedOf(HospitalCall call, List<CallEvent> events) {
        if (!DECIDED.contains(call.getStatus())) {
            return null;
        }
        return events.stream()
                .filter(e -> e.getToStatus() == ACCEPTED || e.getToStatus() == REJECTED)
                .reduce((first, last) -> last)
                .map(e -> new DoctorLinkResponse.Decided(e.getToStatus(), call.getAcceptor(), e.getOccurredAt()))
                .orElse(new DoctorLinkResponse.Decided(call.getStatus() == REJECTED ? REJECTED : ACCEPTED,
                        call.getAcceptor(), call.getRespondedAt()));
    }

    // 화면·링크 공통: 상태 전이, 응답한 사람 기록, AI가 걸고 있던 통화는 끊는다 (이중 확정 방지)
    private void decide(HospitalCall call, HospitalCallStatus toStatus, String acceptor, CallEventReason reason) {
        callStateMachine.transition(call, toStatus, reason);
        call.updateCallResult(null, null, acceptor, null);

        // AI 통화 중단은 DB 커밋 뒤에만 보낸다 (롤백되면 AI만 끊기는 것 방지)
        if (call.getCaller() == CallCaller.AI) {
            Long callId = call.getId();
            CallService.runAfterCommit(() -> aiClient.cancelCall(callId)
                    .subscribe(null, e -> log.error("Failed to cancel AI call: callId={}", callId, e)));
        }
    }

    // shortcut: 줄마다 환자·동시 요청 수·정책·위치·도착 기록·의사 확인 이력을 따로 읽는다 (요청 N개면 최대 6N 쿼리). 시연 규모는 충분, 목록이 커지면 IN 쿼리로 묶기
    private HospitalRequestResponse toResponse(HospitalCall call) {
        Dispatch dispatch = call.getDispatch();
        HospitalRequestResponse.Policy policy = dispatch.getCallMode() == DispatchCallMode.AI && dispatch.getKtasLevel() != null
                ? callPolicyRepository.findByKtasLevel(dispatch.getKtasLevel()).map(HospitalRequestResponse.Policy::from).orElse(null)
                : null;
        // 남은 거리·시간은 선택된 병원 기준으로 계산돼 있으므로 이 병원이 선택됐을 때만 쓴다
        Optional<DispatchLocation> location = call.getStatus() == SELECTED
                ? dispatchLocationRepository.findTopByDispatchIdOrderByRecordedAtDesc(dispatch.getId())
                : Optional.empty();
        Optional<ArrivalComparison> arrival = arrivalComparisonRepository.findByDispatchId(dispatch.getId());
        return new HospitalRequestResponse(
                call.getId(),
                dispatch.getId(),
                call.getStatus(),
                call.getCaller(),
                dispatch.getKtasLevel(),
                dispatch.getEmergencyCategory(),
                call.getCalledAt(),
                call.getWaitUntil(),
                call.getEtaMin(),
                call.getDistanceKm(),
                dispatch.getTeam() != null ? dispatch.getTeam().getName() : null,
                dispatch.getParamedic() != null ? dispatch.getParamedic().getName() : null,
                patientRecordRepository.findByDispatchId(dispatch.getId()).orElse(null),
                call.getSpokenScript(),
                call.getAcceptor(),
                hospitalCallRepository.countByDispatchIdAndStatusIn(dispatch.getId(), WAITING),
                policy,
                call.getRespondedAt(),
                location.map(l -> l.getEtaSec() == null ? null : l.getRecordedAt().plusSeconds(l.getEtaSec())).orElse(null),
                location.map(DispatchLocation::getRemainingKm).orElse(null),
                arrival.isPresent(),
                callEventRepository.existsByHospitalCallIdAndToStatus(call.getId(), DOCTOR_CHECKING),
                arrival.map(ArrivalComparison::isMismatch).orElse(null),
                ANSWERABLE.contains(call.getStatus()) ? doctorLinks.url(call) : null);
    }
}
