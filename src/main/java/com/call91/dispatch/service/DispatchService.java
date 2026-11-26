package com.call91.dispatch.service;

import com.call91.dispatch.domain.Dispatch;
import com.call91.dispatch.domain.DispatchLocation;
import com.call91.dispatch.domain.DispatchStatus;
import com.call91.dispatch.repository.DispatchLocationRepository;
import com.call91.dispatch.repository.DispatchRepository;
import com.call91.global.common.GeoUtil;
import com.call91.global.error.BusinessException;
import com.call91.global.error.ErrorCode;
import com.call91.hospital.domain.Hospital;
import com.call91.hospital.repository.HospitalRepository;
import com.call91.paramedic.domain.Paramedic;
import com.call91.paramedic.repository.ParamedicRepository;
import com.call91.patient.domain.PatientRecord;
import com.call91.patient.repository.PatientRecordRepository;
import com.call91.team.domain.Team;
import com.call91.team.repository.TeamRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 출동 관리 서비스
 * - 출동 생성
 * - 위치 갱신 및 남은 거리/시간 계산
 * - 병원 선택
 * - 출동 종료
 */
@Service
@Transactional
public class DispatchService {

    private static final Logger log = LoggerFactory.getLogger(DispatchService.class);

    private final DispatchRepository dispatchRepository;
    private final DispatchLocationRepository dispatchLocationRepository;
    private final TeamRepository teamRepository;
    private final ParamedicRepository paramedicRepository;
    private final HospitalRepository hospitalRepository;
    private final PatientRecordRepository patientRecordRepository;

    public DispatchService(DispatchRepository dispatchRepository,
                          DispatchLocationRepository dispatchLocationRepository,
                          TeamRepository teamRepository,
                          ParamedicRepository paramedicRepository,
                          HospitalRepository hospitalRepository,
                          PatientRecordRepository patientRecordRepository) {
        this.dispatchRepository = dispatchRepository;
        this.dispatchLocationRepository = dispatchLocationRepository;
        this.teamRepository = teamRepository;
        this.paramedicRepository = paramedicRepository;
        this.hospitalRepository = hospitalRepository;
        this.patientRecordRepository = patientRecordRepository;
    }

    /**
     * 출동 시작
     *
     * @param teamId 팀 ID
     * @param paramedicId 대원 ID
     * @param originLat 출발지 위도
     * @param originLng 출발지 경도
     * @return 생성된 출동
     */
    public Dispatch createDispatch(Long teamId, Long paramedicId, Double originLat, Double originLng) {
        Team team = teamRepository.findById(teamId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TEAM_NOT_FOUND));

        Paramedic paramedic = paramedicRepository.findById(paramedicId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAMEDIC_NOT_FOUND));

        // 대원이 해당 팀 소속인지 검증
        if (!paramedic.getTeam().getId().equals(teamId)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "대원이 해당 팀 소속이 아닙니다.");
        }

        Dispatch dispatch = new Dispatch(team, paramedic, originLat, originLng);
        dispatch = dispatchRepository.save(dispatch);

        log.info("Dispatch created: id={}, teamId={}, paramedicId={}",
                dispatch.getId(), teamId, paramedicId);

        return dispatch;
    }

    /**
     * GPS 위치 갱신 및 남은 거리/시간 계산
     *
     * @param dispatchId 출동 ID
     * @param currentLat 현재 위도
     * @param currentLng 현재 경도
     * @return DispatchLocation (남은 거리, ETA 포함)
     */
    public DispatchLocation updateLocation(Long dispatchId, Double currentLat, Double currentLng) {
        Dispatch dispatch = dispatchRepository.findById(dispatchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISPATCH_NOT_FOUND));

        if (dispatch.getStatus() == DispatchStatus.CLOSED ||
            dispatch.getStatus() == DispatchStatus.CANCELLED) {
            throw new BusinessException(ErrorCode.DISPATCH_ALREADY_CLOSED);
        }

        // 선택된 병원이 있으면 남은 거리/시간 계산
        Double remainingKm = null;
        Integer etaSec = null;

        if (dispatch.getSelectedHospital() != null) {
            Hospital selectedHospital = dispatch.getSelectedHospital();
            remainingKm = GeoUtil.calculateDistance(
                    currentLat, currentLng,
                    selectedHospital.getLat(), selectedHospital.getLng()
            );
            etaSec = GeoUtil.calculateEta(remainingKm) * 60; // 분 → 초
        }

        DispatchLocation location = new DispatchLocation(
                dispatch, currentLat, currentLng, remainingKm, etaSec
        );
        location = dispatchLocationRepository.save(location);

        log.debug("Location updated: dispatchId={}, remainingKm={}, etaSec={}",
                dispatchId, remainingKm, etaSec);

        return location;
    }

    /**
     * 병원 선택 (ACCEPTED 상태의 병원만 가능)
     *
     * @param dispatchId 출동 ID
     * @param hospitalId 병원 ID
     */
    public void selectHospital(Long dispatchId, Long hospitalId) {
        Dispatch dispatch = dispatchRepository.findById(dispatchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISPATCH_NOT_FOUND));

        if (dispatch.getStatus() != DispatchStatus.CALLING) {
            throw new BusinessException(ErrorCode.DISPATCH_STATUS_INVALID,
                    "호출 중인 상태에서만 병원을 선택할 수 있습니다.");
        }

        Hospital hospital = hospitalRepository.findById(hospitalId)
                .orElseThrow(() -> new BusinessException(ErrorCode.HOSPITAL_NOT_FOUND));

        dispatch.selectHospital(hospital);

        log.info("Hospital selected: dispatchId={}, hospitalId={}, hospitalName={}",
                dispatchId, hospitalId, hospital.getName());
    }

    /**
     * 이송 시작 (병원 선택 후 이송 중 상태로 전환)
     *
     * @param dispatchId 출동 ID
     */
    public void startTransporting(Long dispatchId) {
        Dispatch dispatch = dispatchRepository.findById(dispatchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISPATCH_NOT_FOUND));

        if (dispatch.getStatus() != DispatchStatus.SELECTED) {
            throw new BusinessException(ErrorCode.DISPATCH_STATUS_INVALID,
                    "병원 선택 후에만 이송을 시작할 수 있습니다.");
        }

        dispatch.startTransporting();

        log.info("Transporting started: dispatchId={}", dispatchId);
    }

    /**
     * 출동 종료
     *
     * @param dispatchId 출동 ID
     */
    public void closeDispatch(Long dispatchId) {
        Dispatch dispatch = dispatchRepository.findById(dispatchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISPATCH_NOT_FOUND));

        // 환자 정보가 확정되지 않았으면 종료 불가
        PatientRecord patientRecord = patientRecordRepository.findByDispatchId(dispatchId)
                .orElse(null);

        if (patientRecord == null || !patientRecord.isConfirmed()) {
            throw new BusinessException(ErrorCode.PATIENT_NOT_CONFIRMED,
                    "환자 정보가 확정되지 않았습니다.");
        }

        // 병원이 선택되지 않았으면 종료 불가
        if (dispatch.getSelectedHospital() == null) {
            throw new BusinessException(ErrorCode.NO_HOSPITAL_SELECTED,
                    "병원을 먼저 선택해주세요.");
        }

        dispatch.close();

        log.info("Dispatch closed: dispatchId={}", dispatchId);
    }

    /**
     * 출동 취소
     *
     * @param dispatchId 출동 ID
     */
    public void cancelDispatch(Long dispatchId) {
        Dispatch dispatch = dispatchRepository.findById(dispatchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISPATCH_NOT_FOUND));

        dispatch.cancel();

        log.info("Dispatch cancelled: dispatchId={}", dispatchId);
    }

    /**
     * 출동 상세 조회
     *
     * @param dispatchId 출동 ID
     * @return Dispatch
     */
    @Transactional(readOnly = true)
    public Dispatch getDispatch(Long dispatchId) {
        return dispatchRepository.findById(dispatchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISPATCH_NOT_FOUND));
    }
}
