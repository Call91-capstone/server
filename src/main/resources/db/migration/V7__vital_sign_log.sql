-- 이송 중 대원이 다시 말한 활력징후 (시간에 따른 그래프용, TOSS 21-2). 추가만 한다
CREATE TABLE vital_sign_log (
    id BIGSERIAL PRIMARY KEY,
    dispatch_id BIGINT NOT NULL,
    vitals JSONB NOT NULL,
    transcript TEXT,
    recorded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (dispatch_id) REFERENCES dispatch(id)
);
CREATE INDEX idx_vital_sign_log_dispatch ON vital_sign_log(dispatch_id, recorded_at);
