-- 수락한 사람이 말한 이름·직책(들은 그대로)과 AI가 그 병원에 실제로 읽어 준 대본 (판단 기록용, TOSS 20-1)
ALTER TABLE hospital_call ADD COLUMN acceptor TEXT;
ALTER TABLE hospital_call ADD COLUMN spoken_script TEXT;
