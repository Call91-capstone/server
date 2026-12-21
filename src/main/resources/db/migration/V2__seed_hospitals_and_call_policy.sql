-- Call Policy (KTAS별 호출 정책)
INSERT INTO call_policy (ktas_level, mode, initial_batch_size, interval_sec, add_count) VALUES
(1, 'PARALLEL', 3, 30, 2),  -- KTAS 1 소생: 병렬, 처음 3곳, 30초마다 +2곳
(2, 'PARALLEL', 2, 60, 2),  -- KTAS 2 긴급: 병렬, 처음 2곳, 60초마다 +2곳
(3, 'PARALLEL', 2, 60, 2),  -- KTAS 3 응급: 임시로 2단계와 동일 (미정)
(4, 'SEQUENTIAL', 1, 60, 1), -- KTAS 4 준응급: 순차, 1곳씩, 응답 후 다음
(5, 'SEQUENTIAL', 1, 60, 1); -- KTAS 5 비응급: 순차, 1곳씩, 응답 후 다음

-- 울산 병원 데이터 (시연용)
INSERT INTO hospital (name, address, lat, lng, phone, active) VALUES
('울산대학교병원', '울산광역시 동구 방어진순환도로 877', 35.5399, 129.3568, '052-250-7000', true),
('동강병원', '울산광역시 중구 태화로 239', 35.5538, 129.3194, '052-241-1004', true),
('서울병원', '울산광역시 남구 돋질로 233', 35.5346, 129.3277, '052-228-7000', true),
('현대병원', '울산광역시 동구 봉수로 100', 35.5103, 129.4190, '052-209-0001', true),
('울산병원', '울산광역시 북구 연암로 170', 35.5859, 129.3515, '052-287-9000', true),
('좋은삼정병원', '울산광역시 중구 북부순환도로 755', 35.5649, 129.3362, '052-704-0070', true);

-- 병원 시설 (시연용)
-- 울산대학교병원 (종합병원, 모든 시설 보유)
INSERT INTO hospital_facility (hospital_id, facility_type) VALUES
(1, 'ICU'),
(1, 'CEREBROVASCULAR'),
(1, 'CARDIAC'),
(1, 'TRAUMA'),
(1, 'POISON'),
(1, 'BURN'),
(1, 'NEONATAL'),
(1, 'PSYCHIATRIC'),
(1, 'EMERGENCY_ROOM');

-- 동강병원
INSERT INTO hospital_facility (hospital_id, facility_type) VALUES
(2, 'ICU'),
(2, 'CEREBROVASCULAR'),
(2, 'CARDIAC'),
(2, 'EMERGENCY_ROOM');

-- 서울병원
INSERT INTO hospital_facility (hospital_id, facility_type) VALUES
(3, 'ICU'),
(3, 'TRAUMA'),
(3, 'EMERGENCY_ROOM');

-- 현대병원
INSERT INTO hospital_facility (hospital_id, facility_type) VALUES
(4, 'ICU'),
(4, 'CARDIAC'),
(4, 'EMERGENCY_ROOM');

-- 울산병원
INSERT INTO hospital_facility (hospital_id, facility_type) VALUES
(5, 'ICU'),
(5, 'CEREBROVASCULAR'),
(5, 'TRAUMA'),
(5, 'EMERGENCY_ROOM');

-- 좋은삼정병원
INSERT INTO hospital_facility (hospital_id, facility_type) VALUES
(6, 'ICU'),
(6, 'EMERGENCY_ROOM');

-- 병원 담당자 (시연용)
INSERT INTO hospital_staff (hospital_id, name) VALUES
(1, '김응급'),
(1, '이중환'),
(2, '박의사'),
(2, '최간호'),
(3, '정응급'),
(4, '강의사'),
(5, '윤중환'),
(6, '임간호');

-- 구급대 (시연용)
INSERT INTO team (name) VALUES
('울산 북부 119안전센터'),
('울산 중부 119안전센터'),
('울산 남부 119안전센터');

-- 구급대원 (시연용)
INSERT INTO paramedic (team_id, name) VALUES
(1, '김구급'),
(1, '이대원'),
(2, '박응급'),
(2, '최출동'),
(3, '정구조'),
(3, '강이송');
