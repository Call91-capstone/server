-- Team (구급대)
CREATE TABLE team (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Paramedic (구급대원)
CREATE TABLE paramedic (
    id BIGSERIAL PRIMARY KEY,
    team_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (team_id) REFERENCES team(id)
);

-- Hospital (병원)
CREATE TABLE hospital (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    address VARCHAR(500) NOT NULL,
    lat DOUBLE PRECISION NOT NULL,
    lng DOUBLE PRECISION NOT NULL,
    phone VARCHAR(20),
    active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Hospital Facility (병원 시설)
CREATE TABLE hospital_facility (
    id BIGSERIAL PRIMARY KEY,
    hospital_id BIGINT NOT NULL,
    facility_type VARCHAR(50) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (hospital_id) REFERENCES hospital(id)
);

-- Hospital Staff (병원 담당자)
CREATE TABLE hospital_staff (
    id BIGSERIAL PRIMARY KEY,
    hospital_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (hospital_id) REFERENCES hospital(id)
);

-- Call Policy (KTAS별 호출 정책)
CREATE TABLE call_policy (
    ktas_level INTEGER PRIMARY KEY,
    mode VARCHAR(20) NOT NULL,
    initial_batch_size INTEGER NOT NULL,
    interval_sec INTEGER NOT NULL,
    add_count INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Dispatch (출동)
CREATE TABLE dispatch (
    id BIGSERIAL PRIMARY KEY,
    team_id BIGINT NOT NULL,
    paramedic_id BIGINT NOT NULL,
    ktas_level INTEGER,
    emergency_category VARCHAR(30),
    call_mode VARCHAR(20),
    status VARCHAR(20) NOT NULL,
    origin_lat DOUBLE PRECISION NOT NULL,
    origin_lng DOUBLE PRECISION NOT NULL,
    selected_hospital_id BIGINT,
    started_at TIMESTAMP NOT NULL,
    closed_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (team_id) REFERENCES team(id),
    FOREIGN KEY (paramedic_id) REFERENCES paramedic(id),
    FOREIGN KEY (selected_hospital_id) REFERENCES hospital(id)
);

-- Dispatch Location (위치 이력)
CREATE TABLE dispatch_location (
    id BIGSERIAL PRIMARY KEY,
    dispatch_id BIGINT NOT NULL,
    lat DOUBLE PRECISION NOT NULL,
    lng DOUBLE PRECISION NOT NULL,
    remaining_km DOUBLE PRECISION,
    eta_sec INTEGER,
    recorded_at TIMESTAMP NOT NULL,
    FOREIGN KEY (dispatch_id) REFERENCES dispatch(id)
);

-- Patient Record (환자 정보)
CREATE TABLE patient_record (
    id BIGSERIAL PRIMARY KEY,
    dispatch_id BIGINT NOT NULL UNIQUE,
    age INTEGER,
    sex VARCHAR(10),
    chief_complaint VARCHAR(500),
    consciousness VARCHAR(100),
    vital_signs JSONB,
    cpr_in_progress BOOLEAN,
    medications VARCHAR(500),
    surgery_history VARCHAR(500),
    onset_at TIMESTAMP,
    raw_transcript TEXT,
    ai_extracted JSONB,
    missing_items JSONB,
    confirmed BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (dispatch_id) REFERENCES dispatch(id)
);

-- Hospital Call (병원 호출)
CREATE TABLE hospital_call (
    id BIGSERIAL PRIMARY KEY,
    dispatch_id BIGINT NOT NULL,
    hospital_id BIGINT NOT NULL,
    status VARCHAR(30) NOT NULL,
    caller VARCHAR(20),
    sequence_no INTEGER NOT NULL,
    distance_km DOUBLE PRECISION,
    eta_min INTEGER,
    called_at TIMESTAMP,
    responded_at TIMESTAMP,
    connected_at TIMESTAMP,
    ended_at TIMESTAMP,
    wait_until TIMESTAMP,
    transcript TEXT,
    recording_url VARCHAR(500),
    conveyed_info TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (dispatch_id) REFERENCES dispatch(id),
    FOREIGN KEY (hospital_id) REFERENCES hospital(id),
    UNIQUE (dispatch_id, hospital_id)
);

-- Call Event (호출 상태 이력)
CREATE TABLE call_event (
    id BIGSERIAL PRIMARY KEY,
    hospital_call_id BIGINT NOT NULL,
    from_status VARCHAR(30),
    to_status VARCHAR(30) NOT NULL,
    reason VARCHAR(30),
    occurred_at TIMESTAMP NOT NULL,
    FOREIGN KEY (hospital_call_id) REFERENCES hospital_call(id)
);

-- Summary Message (요약 문자)
CREATE TABLE summary_message (
    id BIGSERIAL PRIMARY KEY,
    hospital_call_id BIGINT NOT NULL,
    body TEXT NOT NULL,
    send_status VARCHAR(20) NOT NULL,
    sent_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (hospital_call_id) REFERENCES hospital_call(id)
);

-- Arrival Comparison (도착 후 기록)
CREATE TABLE arrival_comparison (
    id BIGSERIAL PRIMARY KEY,
    dispatch_id BIGINT NOT NULL UNIQUE,
    hospital_id BIGINT NOT NULL,
    actual_ktas_level INTEGER,
    actual_condition TEXT,
    mismatch BOOLEAN NOT NULL DEFAULT false,
    note TEXT,
    recorded_by BIGINT NOT NULL,
    recorded_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (dispatch_id) REFERENCES dispatch(id),
    FOREIGN KEY (hospital_id) REFERENCES hospital(id),
    FOREIGN KEY (recorded_by) REFERENCES hospital_staff(id)
);

-- Indexes for performance
CREATE INDEX idx_paramedic_team_id ON paramedic(team_id);
CREATE INDEX idx_hospital_facility_hospital_id ON hospital_facility(hospital_id);
CREATE INDEX idx_hospital_staff_hospital_id ON hospital_staff(hospital_id);
CREATE INDEX idx_dispatch_team_id ON dispatch(team_id);
CREATE INDEX idx_dispatch_paramedic_id ON dispatch(paramedic_id);
CREATE INDEX idx_dispatch_status ON dispatch(status);
CREATE INDEX idx_dispatch_location_dispatch_id ON dispatch_location(dispatch_id);
CREATE INDEX idx_hospital_call_dispatch_id ON hospital_call(dispatch_id);
CREATE INDEX idx_hospital_call_hospital_id ON hospital_call(hospital_id);
CREATE INDEX idx_hospital_call_status ON hospital_call(status);
CREATE INDEX idx_call_event_hospital_call_id ON call_event(hospital_call_id);
CREATE INDEX idx_summary_message_hospital_call_id ON summary_message(hospital_call_id);
CREATE INDEX idx_arrival_comparison_hospital_id ON arrival_comparison(hospital_id);
