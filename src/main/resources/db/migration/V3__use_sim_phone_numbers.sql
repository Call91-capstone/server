-- 시드 병원 번호가 실제 응급실 번호라 시뮬레이션 번호(sim:<id>)로 바꾼다. AI는 sim: 외 번호를 400으로 막는다.
UPDATE hospital SET phone = 'sim:' || id;
