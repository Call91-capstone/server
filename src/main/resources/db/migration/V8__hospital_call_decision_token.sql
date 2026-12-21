-- 병원·담당의 결정 링크 토큰 (TOSS 30절). 추측할 수 없는 UUID. 기존 행과 SQL로 넣는 시연 데이터도 DEFAULT로 각자 다른 값을 받는다
ALTER TABLE hospital_call ADD COLUMN decision_token TEXT NOT NULL DEFAULT gen_random_uuid()::text;
CREATE UNIQUE INDEX uk_hospital_call_decision_token ON hospital_call (decision_token);
