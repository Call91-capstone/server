-- 콜백·병원 선택·시간 초과가 같은 호출을 동시에 바꿀 때 나중 쓰기가 앞 상태를 덮어쓰지 않도록 낙관적 잠금 버전 추가
ALTER TABLE hospital_call ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
