# Call91 Backend (Server)

응급실 뺑뺑이를 줄이기 위한 **병원 입장을 반영한 응급 이송 매칭** 서비스의 백엔드 서버.
구급대원 앱(React Native)이 환자 정보를 말하면, 서버가 병원 후보를 계산하고 AI 전화 호출·응답·상태를 관리한다.

> 근거 자료: 팀 콜나인원 설계 보완 발표(2026 AI 캡스톤), 응급 이송 매칭 목업.
> 아래 "가정" 표시는 자료에 없어 임의로 정한 부분이다.

## 1. 역할과 구조

```
[App: React Native]  --REST / WebSocket-->  [Server: Spring]  --HTTP-->  [AI: Python, H100]
  구급대원 / 병원(시연용 폰)                  후보 계산 · 상태 관리 · 기록        STT · LLM · TTS · 발신
```

| 저장소 | 스택 | 책임 |
|---|---|---|
| App | React Native (Expo) | 음성 녹음, GPS, 4단계 화면 (음성 호출 → 병원 호출 → 병원 선택 → 이송) |
| **Server (이 저장소)** | Spring Boot 4.2 / Java 17 / PostgreSQL 16 (인증 없음, 시연용) | 병원 후보 계산, KTAS 묶음 호출 스케줄, 호출 상태 머신, 기록 저장, 실시간 푸시 |
| AI | Python (학교 H100) | 음성 → 항목 추출, 빠진 항목 되묻기, 병원 통화 대본·TTS, 응답 분류(수락·거절·의사 확인 중·수락 확인 중·무응답) |

시연은 팀원 폰을 병원으로 쓴다(전화·문자는 AI 쪽 한국AI통신 070 회선). 실제 병원 번호로는 발신하지 않는다. 테스트는 `sim:` 번호만 쓴다.

## 2. 서버 파일 트리

기능(도메인) 단위 패키지 구조. 각 패키지는 `controller / service / repository / domain / dto`로 나눈다.

```
Backend/
├── build.gradle
├── settings.gradle
├── compose.yaml                        # 로컬 PostgreSQL
├── README.md
└── src/
    ├── main/
    │   ├── java/com/call91/
    │   │   ├── Call91Application.java
    │   │   │
    │   │   ├── global/
    │   │   │   ├── config/             # WebSocketConfig, AiClientConfig
    │   │   │   ├── web/                # ActorHeaderResolver (X-Paramedic-Id / X-Hospital-Staff-Id)
    │   │   │   ├── error/              # ErrorCode, GlobalExceptionHandler
    │   │   │   └── common/             # BaseTimeEntity, GeoUtil(Haversine 거리)
    │   │   │
    │   │   ├── team/                   # 구급대(팀)
    │   │   ├── paramedic/              # 구급대원
    │   │   │
    │   │   ├── hospital/
    │   │   │   ├── domain/             # Hospital, HospitalFacility, HospitalStaff
    │   │   │   ├── service/            # HospitalCandidateService (시설 필터 + 가까운 순 정렬)
    │   │   │   └── controller/
    │   │   │
    │   │   ├── dispatch/               # 출동 1건의 생명주기
    │   │   │   ├── domain/             # Dispatch, DispatchStatus, DispatchLocation
    │   │   │   ├── service/            # 출동 생성 · 병원 확정 · 출동 종료 · 위치 갱신/남은 거리·시간 계산
    │   │   │   └── controller/
    │   │   │
    │   │   ├── patient/                # 음성 → 항목 추출 결과, 대원 확인/수정, 이송 중 활력징후 기록
    │   │   │   ├── domain/             # PatientRecord, VitalSignLog(추가만)
    │   │   │   ├── service/            # 빠진 항목 판단, 이상값 경고
    │   │   │   └── controller/
    │   │   │
    │   │   ├── call/                   # 서버의 핵심: 병원 호출
    │   │   │   ├── domain/             # HospitalCall, CallEvent, CallPolicy, 상태 enum
    │   │   │   ├── service/
    │   │   │   │   ├── CallPlanner         # KTAS 정책대로 다음에 부를 병원 선택
    │   │   │   │   ├── CallScheduler       # KTAS 간격 추가 호출, 발신·수락 확인·의사 확인 타임아웃
    │   │   │   │   ├── CallStateMachine    # 허용된 상태 전이만 통과, CallEvent 기록
    │   │   │   │   └── DirectCallService   # 직접 전화 시 해당 병원 AI 발신 중단
    │   │   │   └── controller/         # 대원용 API + AI 결과 콜백(Webhook)
    │   │   │
    │   │   ├── ai/                     # Python AI 서버 호출 클라이언트와 DTO
    │   │   │   ├── AiClient
    │   │   │   └── dto/                # ExtractRequest/Response, CallRequest, CallResultCallback
    │   │   │
    │   │   ├── notification/           # WebSocket(STOMP) 상태 푸시, 통화 후 환자 요약 문자
    │   │   │   ├── RealtimePublisher
    │   │   │   └── SummaryMessageService
    │   │   │
    │   │   └── record/                 # 병원 보호용 기록
    │   │       ├── domain/             # ArrivalComparison (전달 내용 vs 실제 상태)
    │   │       ├── service/
    │   │       └── controller/
    │   │
    │   └── resources/
    │       ├── application.yml
    │       ├── application-local.yml
    │       └── db/migration/
    │           ├── V1__init_schema.sql
    │           ├── V2__seed_hospitals_and_call_policy.sql   # 병원 + KTAS 호출 정책
    │           ├── V3__use_sim_phone_numbers.sql            # 병원 번호를 sim: 번호로
    │           ├── V4__hospital_call_version.sql            # 낙관적 잠금
    │           ├── V5__jinju_hospitals_and_ktas3_policy.sql # 진주 병원 5곳, KTAS 3 정책
    │           ├── V6__hospital_call_acceptor_and_script.sql# 수락자, 실제 읽은 대본
    │           └── V7__vital_sign_log.sql                   # 이송 중 활력징후 기록
    │
    └── test/java/com/call91/
        ├── call/                       # CallPlanner, CallStateMachine 단위 테스트
        ├── hospital/                   # 후보 정렬·시설 필터 테스트
        └── dispatch/                   # 호출 → 선택 → 종료 통합 테스트
```

## 3. ERD

```mermaid
erDiagram
    TEAM ||--o{ PARAMEDIC : "소속"
    TEAM ||--o{ DISPATCH : "출동"
    PARAMEDIC ||--o{ DISPATCH : "담당"
    DISPATCH ||--o| PATIENT_RECORD : "환자 정보"
    DISPATCH ||--o{ HOSPITAL_CALL : "병원 호출"
    DISPATCH ||--o{ DISPATCH_LOCATION : "위치 이력"
    DISPATCH ||--o{ VITAL_SIGN_LOG : "이송 중 활력징후"
    HOSPITAL ||--o{ HOSPITAL_CALL : "호출 대상"
    HOSPITAL ||--o{ HOSPITAL_FACILITY : "보유 시설"
    HOSPITAL ||--o{ HOSPITAL_STAFF : "담당자"
    HOSPITAL_CALL ||--o{ CALL_EVENT : "상태 이력"
    HOSPITAL_CALL ||--o{ SUMMARY_MESSAGE : "요약 문자"
    HOSPITAL |o--o{ DISPATCH : "최종 선택"
    HOSPITAL ||--o{ ARRIVAL_COMPARISON : "도착 기록"
    HOSPITAL_STAFF ||--o{ ARRIVAL_COMPARISON : "기록자"
    DISPATCH ||--o| ARRIVAL_COMPARISON : "도착 후 비교"
    CALL_POLICY |o--o{ DISPATCH : "KTAS별 호출 규칙"

    TEAM {
        bigint id PK
        varchar name "구급대 이름"
    }
    PARAMEDIC {
        bigint id PK
        bigint team_id FK
        varchar name
    }
    HOSPITAL {
        bigint id PK
        varchar name
        varchar address
        double lat
        double lng
        varchar phone "시연 시 팀원 폰 번호"
        boolean active
    }
    HOSPITAL_FACILITY {
        bigint id PK
        bigint hospital_id FK
        varchar facility_type "ICU, CEREBROVASCULAR, ..."
    }
    HOSPITAL_STAFF {
        bigint id PK
        bigint hospital_id FK
        varchar name
    }
    CALL_POLICY {
        int ktas_level PK "1~5"
        varchar mode "PARALLEL or SEQUENTIAL"
        int initial_batch_size
        int interval_sec "추가 호출 간격"
        int add_count "간격마다 추가할 병원 수"
    }
    DISPATCH {
        bigint id PK
        bigint team_id FK
        bigint paramedic_id FK
        int ktas_level FK "nullable: 음성 분석 후 확정"
        varchar emergency_category "CARDIAC_ARREST, SEVERE_TRAUMA, MI, STROKE, OTHER"
        varchar call_mode "AI or DIRECT"
        varchar status "VOICE, CALLING, SELECTED, TRANSPORTING, CLOSED, CANCELLED"
        double origin_lat
        double origin_lng
        bigint selected_hospital_id FK "nullable"
        timestamp started_at
        timestamp closed_at
    }
    DISPATCH_LOCATION {
        bigint id PK
        bigint dispatch_id FK
        double lat
        double lng
        double remaining_km "선택 병원까지 남은 거리"
        int eta_sec "남은 시간"
        timestamp recorded_at
    }
    PATIENT_RECORD {
        bigint id PK
        bigint dispatch_id FK, UK
        int age
        varchar sex
        varchar chief_complaint
        varchar consciousness
        jsonb vital_signs "혈압 맥박 호흡 체온 SpO2"
        boolean cpr_in_progress
        varchar medications "복용약"
        varchar surgery_history "수술력"
        timestamp onset_at "발생 시각"
        text raw_transcript "대원 음성 원문"
        jsonb ai_extracted "AI 추출 원본"
        jsonb missing_items "되묻기 대상"
        boolean confirmed "대원 확인 완료"
    }
    HOSPITAL_CALL {
        bigint id PK
        bigint dispatch_id FK
        bigint hospital_id FK "UK(dispatch_id, hospital_id)"
        varchar status "QUEUED, DIALING, CONFIRMING, ACCEPTED, REJECTED, DOCTOR_CHECKING, NO_ANSWER, CANCELLED, SELECTED"
        varchar caller "AI or PARAMEDIC"
        int sequence_no "가까운 순 순번"
        double distance_km
        int eta_min
        timestamp called_at
        timestamp responded_at
        timestamp connected_at "직통 통화 시작"
        timestamp ended_at "통화 종료(밀어서 종료)"
        timestamp wait_until "수락 확인·의사 확인 대기 제한"
        text transcript "통화 녹취 텍스트"
        varchar recording_url
        text conveyed_info "병원에 전달한 환자 정보 스냅샷"
        text acceptor "수락자 이름·직책 (들은 그대로)"
        text spoken_script "AI가 실제로 읽은 대본"
    }
    VITAL_SIGN_LOG {
        bigint id PK
        bigint dispatch_id FK
        jsonb vitals "다시 말한 활력징후"
        text transcript "AI가 알아들은 글자"
        timestamp recorded_at
    }
    CALL_EVENT {
        bigint id PK
        bigint hospital_call_id FK
        varchar from_status
        varchar to_status
        varchar reason "SCHEDULED, AI_RESULT, TIMEOUT, DIRECT_CALL, PARAMEDIC_RESULT, SELECT_OTHER, USER_CANCEL"
        timestamp occurred_at
    }
    SUMMARY_MESSAGE {
        bigint id PK
        bigint hospital_call_id FK
        text body "환자 요약"
        varchar send_status "SENT or FAILED"
        timestamp sent_at
    }
    ARRIVAL_COMPARISON {
        bigint id PK
        bigint dispatch_id FK, UK
        bigint hospital_id FK
        int actual_ktas_level
        text actual_condition "도착 후 실제 상태"
        boolean mismatch "전달 내용과 불일치"
        text note
        bigint recorded_by FK "hospital_staff"
        timestamp recorded_at
    }
```

설계 포인트
- **`hospital_call`이 중심**이다. 출동 1건 × 병원 1곳의 호출 한 줄이며, 수락/거절/의사 확인 중/수락 확인 중/무응답과 직접 전화 여부(`caller`)가 여기에 있다.
- **`conveyed_info`·`transcript`·`call_event`·`arrival_comparison`**은 분쟁 시 병원의 근거 자료다. `call_event`는 append-only, `transcript`·`recording_url`은 AI 콜백으로 한 번 채워진 뒤에는 수정하지 않는다. 같은 병원에 재통화가 생기면 같은 `hospital_call`에 `call_event`로 이어 기록한다(`dispatch_id + hospital_id` 유일).
- **`call_policy`는 테이블**로 둔다. 코드 수정 없이 값만 바꾸기 위해서다.
- **`vital_sign_log`는 추가만** 한다. 이송 중 다시 말한 활력징후를 시간순으로 쌓아 그래프로 보여 준다.
- 병원 시설은 `hospital_facility`로 분리해 목업의 "필요 시설"(ICU, 뇌혈관, 중독·약물 등)로 후보를 거른다.

## 4. 호출 규칙 (KTAS)

KTAS는 **대원이 앱에서 고른 값**이다. AI는 대원이 말로 KTAS를 말했을 때만 값을 주고, 안 말하면 `null`이라 대원 값을 유지한다. 병원 호출이 시작된 뒤에는 음성을 다시 올려도 KTAS가 바뀌지 않는다.

| KTAS | 모드 | 처음 호출 | 이후 | 비고 |
|---|---|---|---|---|
| 1 소생 | PARALLEL | 3곳 | 30초마다 +2곳 | 심정지는 처음부터 DIRECT 선택 가능 |
| 2 긴급 | PARALLEL | 2곳 | 60초마다 +2곳 | |
| 3 응급 | PARALLEL | 2곳 | 90초마다 +1곳 | |
| 4~5 | SEQUENTIAL | 1곳 | 응답 후 다음 1곳 | |

후보는 필요 시설을 가진 병원 중 **가까운 순**(출발 좌표 기준)으로 정렬한다.
열린 호출이 모두 거절·무응답으로 끝나면 간격을 기다리지 않고 **남은 병원을 최대 5곳까지 한 번에** 건다.

대기 시간

| 상태 | 제한 | 지나면 |
|---|---|---|
| `DIALING` (AI 발신) | 120초 | `NO_ANSWER` |
| `CONFIRMING` (수락 확인 중) | 60초 | `NO_ANSWER` |
| `DOCTOR_CHECKING` (의사 확인 중) | 180초 | `NO_ANSWER` |

대기 중에도 다음 병원 호출은 계속한다.

### 호출 상태 전이

```mermaid
stateDiagram-v2
    [*] --> QUEUED
    QUEUED --> DIALING : 호출 차례
    DIALING --> ACCEPTED : 수락
    DIALING --> REJECTED : 거절
    DIALING --> DOCTOR_CHECKING : 의사 확인 중
    DIALING --> CONFIRMING : 수락 확인 중
    DIALING --> NO_ANSWER : 무응답
    CONFIRMING --> ACCEPTED : 수락 확정
    CONFIRMING --> REJECTED : 거절
    CONFIRMING --> DOCTOR_CHECKING : 의사 확인 중
    CONFIRMING --> NO_ANSWER : 대기 시간 초과
    DOCTOR_CHECKING --> CONFIRMING : 수락 확인 중
    DOCTOR_CHECKING --> ACCEPTED : 승인
    DOCTOR_CHECKING --> REJECTED : 불가
    DOCTOR_CHECKING --> NO_ANSWER : 대기 시간 초과
    QUEUED --> ACCEPTED : 직접 전화 결과(대원 기록)
    QUEUED --> REJECTED : 직접 전화 결과(대원 기록)
    QUEUED --> DOCTOR_CHECKING : 직접 전화 결과(대원 기록)
    ACCEPTED --> SELECTED : 대원이 선택(ACCEPTED만 허용)
    QUEUED --> CANCELLED : 다른 병원 선택
    DIALING --> CANCELLED : 다른 병원 선택
    DOCTOR_CHECKING --> CANCELLED : 다른 병원 선택
    CONFIRMING --> CANCELLED : 다른 병원 선택
    ACCEPTED --> CANCELLED : 다른 병원 선택
    REJECTED --> [*]
    NO_ANSWER --> [*]
    SELECTED --> [*]
    CANCELLED --> [*]
```

`DOCTOR_CHECKING`의 최종 회신(승인/불가)은 AI 재통화 또는 대원 기록으로 같은 콜백/`result` API를 한 번 더 호출해 반영한다. SEQUENTIAL(4~5단계)에서도 `DOCTOR_CHECKING`은 응답으로 보고 다음 병원을 부르되, 이 병원의 회신은 계속 받는다. 첫 `ACCEPTED`가 나오면 새 묶음 확대(+N곳)는 멈추고, 이미 건 호출의 응답은 계속 받는다(목업 기준). 선택 시 나머지는 `CANCELLED`로 바꾸며 AI가 취소를 알린다. 심정지 `DIRECT` 모드는 `CallPolicy`를 쓰지 않고 `HOSPITAL_CALL`을 대원이 고른 병원 순서로 만든다.

직접 전화는 상태가 아니라 `caller = PARAMEDIC` 로 표시한다. 누르는 순간 서버가 AI에 해당 병원 발신 중단을 요청하고, 나머지 병원은 계속 호출한다. `QUEUED`·`DIALING`·`CONFIRMING`에서 할 수 있다.

같은 `callId`로 `ACCEPTED` 콜백이 두 번 올 수 있다. 첫 번째로 수락하고, 두 번째는 수락자 이름·직책(`acceptor`)만 덧붙인다. 이미 `SELECTED`가 된 호출에도 붙인다.

## 5. 주요 API

| 구분 | Method | Path | 설명 |
|---|---|---|---|
| 설정 | GET | `/api/me?paramedicId=` | 헤더용 팀·대원 정보 (로그인 없음, ID는 앱 설정값) |
| 출동 | POST | `/api/dispatches` | 출동 시작 (위치, 팀) |
| 출동 | GET | `/api/dispatches/{id}` | 출동 조회 |
| 환자 | POST | `/api/dispatches/{id}/voice` | 음성 업로드(multipart `audio`) 또는 글자(JSON) → AI 항목 추출, 빠진 항목 반환 |
| 환자 | GET | `/api/dispatches/{id}/patient` | 환자 정보 조회 |
| 환자 | PUT | `/api/dispatches/{id}/patient` | 대원이 확인·수정 후 확정 (`ktasLevel` 포함) |
| 환자 | POST | `/api/dispatches/{id}/vitals/voice` | 이송 중 활력징후 다시 말하기 (multipart `audio`, 추가만) |
| 환자 | GET | `/api/dispatches/{id}/vitals` | 활력징후 기록 (시간순) |
| 호출 | POST | `/api/dispatches/{id}/calls/start` | KTAS 정책대로 병원 호출 시작 (출동당 한 번) |
| 호출 | GET | `/api/dispatches/{id}/calls` | 병원별 호출 상태 (수락 병원 우선 정렬, `hospitalPhone`·`acceptor` 포함) |
| 호출 | POST | `/api/calls/{callId}/direct` | 직접 전화 (해당 병원 AI 중단) |
| 호출 | POST | `/api/calls/{callId}/result` | 직접 통화 결과를 탭 한 번으로 기록 |
| 호출 | DELETE | `/api/dispatches/{id}/calls` | 전체 호출 취소 (출동도 취소) |
| 선택 | POST | `/api/dispatches/{id}/select` | ACCEPTED 호출만 확정 가능, 나머지 호출 자동 취소 |
| 위치 | PUT | `/api/dispatches/{id}/location` | 구급차 GPS 갱신, 선택 병원까지 남은 거리·시간 반환 (이송 화면) |
| 종료 | POST | `/api/dispatches/{id}/close` | 이송 완료 · 출동 종료 |
| 기록 | POST | `/api/dispatches/{id}/arrival` | 병원이 실제 상태 입력 (전달 내용과 비교) |
| AI 콜백 | POST | `/internal/ai/call-result` | AI → 서버, 통화 결과 |
| 실시간 | WS | `/ws` → `/topic/dispatches/{id}` | 호출 상태 변경을 앱에 푸시 |

## 6. 서버 ↔ AI 데이터 형식

AI 서버가 이 형식에 맞췄다. 모두 camelCase다.

```jsonc
// 서버 → AI : 항목 추출 (글자 / 녹음)
POST {ai}/extract        { "transcript": "..." }
POST {ai}/extract/audio  (녹음 바이트)   // 응답은 /extract 와 같고 "transcript"가 더 붙는다
→ { "ktasLevel": null | 1~5,            // 대원이 말했을 때만
    "category": "CARDIAC_ARREST", "warnings": ["혈압 이상값"],
    "items": { "age", "sex", "consciousness", "gcs", "bloodPressure", "pulse", "spo2",
               "respiratoryRate", "temperature", "oxygen", ... },
    "missing": ["medications"], "questions": ["복용 중인 약이 있나요?"], "transcript": "..." }

// 서버 → AI : 병원 발신. etaMin은 최근 5분 안의 구급차 GPS로 계산(없으면 후보 계산 때 값)
POST {ai}/call  { "callId": 12, "hospitalPhone": "sim:...", "script": { "ktas": 1, "age": 60, ... }, "etaMin": 8 }

// 서버 → AI : 발신 중단 (직접 전화 / 다른 병원 선택 / 전체 취소)
POST {ai}/call/{callId}/cancel

// AI → 서버 : 결과 콜백 (같은 callId로 여러 번 올 수 있다)
POST /internal/ai/call-result
{ "callId": 12, "result": "ACCEPTED | REJECTED | DOCTOR_CHECKING | CONFIRMING | NO_ANSWER",
  "transcript": "수용 가능합니다 / 네 / 응급실 김철수 간호사입니다", "recordingUrl": null,
  "acceptor": "응급실 김철수 간호사입니다",                 // 두 번째 ACCEPTED에만
  "spokenScript": "119 구급대 응급환자 수용 문의입니다. …" }  // AI가 실제로 읽은 대본
```

`vitalSigns` 키는 앱과 AI가 같은 이름을 쓴다: `bloodPressure`("90/60"), `pulse`, `spo2`, `gcs`, `respiratoryRate`, `temperature`, `oxygen`, `consciousness`.

## 7. 남은 결정

- 4대 응급(심정지·중증외상·급성심근경색·뇌졸중) 분류 기준 확정
- 병원 측 앱 사용 여부: 시연은 팀원 폰이 병원 역할이라 `hospital_staff` + WebSocket으로 가정했다 (가정)
- 로그인·인증은 시연 범위에서 제외했다. 목업에 로그인·선택 화면이 없어, 앱이 설정값(대원 ID / 병원 ID)을 요청 헤더(`X-Paramedic-Id`, `X-Hospital-Staff-Id`)에 실어 보낸다. 시연 대원·병원 데이터는 시드로 넣는다. 기록이 분쟁 근거가 되므로 실서비스 전환 시 인증·권한은 반드시 추가해야 한다 (가정)
- 실제 전화·문자는 AI 쪽에서 한국AI통신(070)으로 연결됐다. 문자는 건당 요금이라 AI의 `KAT_SMS=1`일 때만 보낸다(지금은 꺼 둠)
- 판단 기록(고칠 수 없게 남기기)과 병원용 문자 결정 링크는 아직 하지 않았다. 녹취 보관 기간은 팀이 정해야 한다
- 시드 병원은 진주 5곳이다(V5). 다만 병원별 보유 시설(`hospital_facility`)은 진주 병원 실제 정보를 받기 전이라, 같은 id의 예전 시드 값을 그대로 쓴다
- 도착 기록(`/arrival`)은 선택된 병원의 담당자만 가능하도록 검증 (가정)
- 소송 보호·인력 보충은 제도 과제로 제언하며 서버 구현 범위에 넣지 않음

## 8. 현재 개발 환경 설정 (2026-12-15)

### 기술 스택
- **Spring Boot**: 4.2.0
- **Java**: 17 (OpenJDK)
- **Database**: PostgreSQL 16-alpine
- **Build Tool**: Gradle 9.9.2
- **Package**: com.call91

### 로컬 데이터베이스 설정
```yaml
# compose.yaml
Database: call91
Username: call91
Password: call91dev
Port: 5432
```

### 주요 의존성
- spring-boot-starter-web (REST API)
- spring-boot-starter-data-jpa (ORM)
- spring-boot-starter-websocket (실시간 푸시)
- spring-boot-starter-webflux (AI 서버 HTTP 클라이언트)
- spring-boot-starter-validation (입력 검증)
- postgresql (JDBC Driver)
- flyway-core, flyway-database-postgresql (DB 마이그레이션, V1~V7: 서버를 켜면 자동 적용)

### 실행 방법
```bash
# PostgreSQL 컨테이너 시작
docker compose up -d

# 애플리케이션 빌드
./gradlew clean build

# 애플리케이션 실행
./gradlew bootRun
# 또는
java -jar build/libs/Backend-0.0.1-SNAPSHOT.jar
```

### application.yml 주요 설정
```yaml
server:
  port: 8080

spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/call91
    username: call91
    password: call91dev

  jpa:
    hibernate:
      ddl-auto: none   # 스키마는 Flyway가 만든다
    show-sql: true

  flyway:
    enabled: true
    baseline-on-migrate: true

ai:
  server:
    base-url: http://localhost:8000   # AI 서버
```
