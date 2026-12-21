package com.call91.record.service;

import com.call91.dispatch.domain.Dispatch;
import com.call91.dispatch.repository.DispatchRepository;
import com.call91.global.error.BusinessException;
import com.call91.global.error.ErrorCode;
import com.call91.hospital.domain.Hospital;
import com.call91.hospital.domain.HospitalStaff;
import com.call91.hospital.repository.HospitalStaffRepository;
import com.call91.record.domain.ArrivalComparison;
import com.call91.record.repository.ArrivalComparisonRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 도착 기록 서비스
 * - 병원 도착 후 실제 상태 기록
 * - 전달 내용 vs 실제 상태 비교
 */
@Service
@Transactional
public class RecordService {

    private static final Logger log = LoggerFactory.getLogger(RecordService.class);

    private final DispatchRepository dispatchRepository;
    private final ArrivalComparisonRepository arrivalComparisonRepository;
    private final HospitalStaffRepository hospitalStaffRepository;

    public RecordService(DispatchRepository dispatchRepository,
                        ArrivalComparisonRepository arrivalComparisonRepository,
                        HospitalStaffRepository hospitalStaffRepository) {
        this.dispatchRepository = dispatchRepository;
        this.arrivalComparisonRepository = arrivalComparisonRepository;
        this.hospitalStaffRepository = hospitalStaffRepository;
    }

    /**
     * 도착 기록 생성
     *
     * @param dispatchId 출동 ID
     * @param staffId 병원 담당자 ID
     * @param actualKtasLevel 실제 KTAS 레벨
     * @param actualCondition 실제 상태
     * @param note 비고
     * @return ArrivalComparison
     */
    public ArrivalComparison recordArrival(Long dispatchId, Long staffId,
                                          Integer actualKtasLevel, String actualCondition,
                                          Boolean requestedMismatch, String note) {
        // Dispatch 조회
        Dispatch dispatch = dispatchRepository.findById(dispatchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DISPATCH_NOT_FOUND));

        // 선택된 병원 확인
        Hospital selectedHospital = dispatch.getSelectedHospital();
        if (selectedHospital == null) {
            throw new BusinessException(ErrorCode.NO_HOSPITAL_SELECTED,
                    "선택된 병원이 없습니다.");
        }

        // 병원 담당자 조회
        HospitalStaff staff = hospitalStaffRepository.findById(staffId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ENTITY_NOT_FOUND,
                        "병원 담당자를 찾을 수 없습니다."));

        // 담당자가 해당 병원 소속인지 검증
        if (!staff.getHospital().getId().equals(selectedHospital.getId())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE,
                    "담당자가 선택된 병원 소속이 아닙니다.");
        }

        // 출동당 한 번 (dispatch_id UNIQUE). 동시에 두 번 오는 경우는 UNIQUE가 막는다
        if (arrivalComparisonRepository.existsByDispatchId(dispatchId)) {
            throw new BusinessException(ErrorCode.ARRIVAL_ALREADY_RECORDED);
        }

        // 불일치: 병원이 직접 표시했거나(활력징후 악화 등) 전달된 KTAS와 실제 KTAS가 다를 때
        boolean mismatch = Boolean.TRUE.equals(requestedMismatch);
        Integer transmittedKtas = dispatch.getKtasLevel();
        if (transmittedKtas != null && actualKtasLevel != null) {
            mismatch = mismatch || !transmittedKtas.equals(actualKtasLevel);
        }

        // 도착 기록 생성
        ArrivalComparison arrivalComparison = new ArrivalComparison(
                dispatch,
                selectedHospital,
                actualKtasLevel,
                actualCondition,
                mismatch,
                note,
                staff
        );

        arrivalComparison = arrivalComparisonRepository.save(arrivalComparison);

        log.info("Arrival recorded: dispatchId={}, hospitalId={}, mismatch={}, staffId={}",
                dispatchId, selectedHospital.getId(), mismatch, staffId);

        return arrivalComparison;
    }

    /**
     * 도착 기록 조회
     *
     * @param dispatchId 출동 ID
     * @return ArrivalComparison
     */
    @Transactional(readOnly = true)
    public ArrivalComparison getArrivalRecord(Long dispatchId) {
        return arrivalComparisonRepository.findByDispatchId(dispatchId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ENTITY_NOT_FOUND,
                        "도착 기록이 없습니다."));
    }
}
