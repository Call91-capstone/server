package com.call91.hospital.service;

import com.call91.global.common.GeoUtil;
import com.call91.hospital.domain.FacilityType;
import com.call91.hospital.domain.Hospital;
import com.call91.hospital.domain.HospitalFacility;
import com.call91.hospital.dto.HospitalCandidate;
import com.call91.hospital.repository.HospitalFacilityRepository;
import com.call91.hospital.repository.HospitalRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 병원 후보 선정 서비스
 * - 필요 시설로 병원 필터링
 * - 출발 좌표 기준 가까운 순으로 정렬
 * - 거리(km) 및 ETA(분) 계산
 */
@Service
@Transactional(readOnly = true)
public class HospitalCandidateService {

    private final HospitalRepository hospitalRepository;
    private final HospitalFacilityRepository hospitalFacilityRepository;

    public HospitalCandidateService(HospitalRepository hospitalRepository,
                                   HospitalFacilityRepository hospitalFacilityRepository) {
        this.hospitalRepository = hospitalRepository;
        this.hospitalFacilityRepository = hospitalFacilityRepository;
    }

    /**
     * 필요한 시설을 가진 병원 후보를 가까운 순으로 반환
     *
     * @param originLat 출발지 위도
     * @param originLng 출발지 경도
     * @param requiredFacilities 필요한 시설 목록 (null이면 모든 활성화된 병원)
     * @return 거리순으로 정렬된 병원 후보 리스트
     */
    public List<HospitalCandidate> findCandidates(Double originLat, Double originLng,
                                                  Set<FacilityType> requiredFacilities) {
        // 1. 활성화된 모든 병원 조회
        List<Hospital> activeHospitals = hospitalRepository.findByActiveTrue();

        // 2. 필요한 시설이 있으면 필터링
        List<Hospital> filteredHospitals;
        if (requiredFacilities != null && !requiredFacilities.isEmpty()) {
            filteredHospitals = filterByFacilities(activeHospitals, requiredFacilities);
        } else {
            filteredHospitals = activeHospitals;
        }

        // 3. 각 병원별로 거리 및 ETA 계산 후 정렬
        return filteredHospitals.stream()
                .map(hospital -> {
                    double distance = GeoUtil.calculateDistance(
                            originLat, originLng,
                            hospital.getLat(), hospital.getLng()
                    );
                    int eta = GeoUtil.calculateEta(distance);
                    return new HospitalCandidate(hospital, distance, eta);
                })
                .sorted((c1, c2) -> Double.compare(c1.getDistanceKm(), c2.getDistanceKm()))
                .collect(Collectors.toList());
    }

    /**
     * 필요한 시설을 모두 가진 병원만 필터링
     *
     * @param hospitals 병원 리스트
     * @param requiredFacilities 필요한 시설 목록
     * @return 필터링된 병원 리스트
     */
    private List<Hospital> filterByFacilities(List<Hospital> hospitals, Set<FacilityType> requiredFacilities) {
        if (hospitals.isEmpty()) {
            return hospitals;
        }

        // 병원 ID 목록 추출
        List<Long> hospitalIds = hospitals.stream()
                .map(Hospital::getId)
                .collect(Collectors.toList());

        // 병원별 보유 시설 조회
        List<HospitalFacility> facilities = hospitalFacilityRepository.findByHospitalIdIn(hospitalIds);

        // 병원별 보유 시설을 Map으로 그룹핑
        Map<Long, Set<FacilityType>> hospitalFacilitiesMap = facilities.stream()
                .collect(Collectors.groupingBy(
                        hf -> hf.getHospital().getId(),
                        Collectors.mapping(HospitalFacility::getFacilityType, Collectors.toSet())
                ));

        // 필요한 시설을 모두 가진 병원만 반환
        return hospitals.stream()
                .filter(hospital -> {
                    Set<FacilityType> hospitalFacilities = hospitalFacilitiesMap.get(hospital.getId());
                    return hospitalFacilities != null && hospitalFacilities.containsAll(requiredFacilities);
                })
                .collect(Collectors.toList());
    }

    /**
     * 특정 병원까지의 거리와 ETA를 계산
     *
     * @param originLat 출발지 위도
     * @param originLng 출발지 경도
     * @param hospitalId 병원 ID
     * @return 병원 후보 정보
     */
    public HospitalCandidate calculateDistanceAndEta(Double originLat, Double originLng, Long hospitalId) {
        Hospital hospital = hospitalRepository.findById(hospitalId)
                .orElseThrow(() -> new IllegalArgumentException("병원을 찾을 수 없습니다: " + hospitalId));

        double distance = GeoUtil.calculateDistance(
                originLat, originLng,
                hospital.getLat(), hospital.getLng()
        );
        int eta = GeoUtil.calculateEta(distance);

        return new HospitalCandidate(hospital, distance, eta);
    }
}
