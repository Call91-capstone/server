-- 시연·GPS가 진주 기준이라 시드 병원을 진주로 옮긴다 (팀 결정 2026-12-14)
-- hospital_call이 병원 id를 참조하므로 지우지 않고 UPDATE. phone은 건드리지 않는다 (시연 때 SQL로 바꿔 둔 번호를 덮지 않게)
UPDATE hospital SET name = '경상국립대학교병원', address = '경상남도 진주시', lat = 35.1763, lng = 128.0958 WHERE id = 1;
UPDATE hospital SET name = '진주고려병원',       address = '경상남도 진주시', lat = 35.1782, lng = 128.0921 WHERE id = 2;
UPDATE hospital SET name = '제일병원',           address = '경상남도 진주시', lat = 35.1846, lng = 128.0825 WHERE id = 3;
UPDATE hospital SET name = '한일병원',           address = '경상남도 진주시', lat = 35.1815, lng = 128.1189 WHERE id = 4;
UPDATE hospital SET name = '진주복음병원',       address = '경상남도 진주시', lat = 35.1972, lng = 128.0681 WHERE id = 5;
-- 진주 시연 병원은 5곳뿐
UPDATE hospital SET active = false WHERE id = 6;

-- KTAS 3 응급: 2와 4의 중간. 처음 2곳 동시, 90초마다 1곳 추가
UPDATE call_policy SET mode = 'PARALLEL', initial_batch_size = 2, interval_sec = 90, add_count = 1 WHERE ktas_level = 3;
