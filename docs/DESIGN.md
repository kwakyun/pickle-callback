# pickle-callback 설계 문서

> 기준 문서: [README.md](../README.md)  
> 대상 플랫폼: Android 전용 (개인용 사이드로드 APK)

---

## 1. 프로젝트 개요 및 핵심 원칙

**부재중 피클 콜백(`pickle-callback`)**은 부재중 전화 발생 시 사용자 본인 번호로 상대방에게 완곡한 안내 문자를 자동 발송하고, 알림 탭 한 번으로 피클 AI 에이전트용 콜백 프롬프트를 복사·실행해 주는 온디바이스 안드로이드 앱입니다.

### 핵심 설계 원칙
1. **100% 온디바이스 처리 (외부 전송 차단)**
   - `AndroidManifest.xml`에 `INTERNET` 권한을 선언하지 않습니다.
   - 전화 감지, 필터링, 문자 발송, 프롬프트 생성 전 과정을 기기 내부에서만 처리합니다.
2. **개인정보 최소화**
   - 기록 DB(`callback_logs`)에는 **마스킹된 번호(`010-****-5678`)만 저장**하고 **24시간 뒤 자동 삭제**합니다.
   - 10분 중복 발송 방지(쿨다운)는 원본 번호 대신 **로컬 랜덤 솔트 기반 SHA-256 해시**로만 판별합니다.
   - 알림 클릭 시 필요한 원본 번호는 DB에 저장하지 않고, 앱 내부 전용 비공개 Activity(`android:exported="false"`)로 향하는 `PendingIntent`에 일시 전달합니다(알림 탭·해제·재부팅 시 자동 소멸).
3. **향후 피클 API 확장 대비**
   - 핸드오프 동작을 `CallbackHandoffStrategy` 인터페이스로 추상화하고 Hilt `@Binds`로 주입해, 추후 피클 공개 API가 열리면 `PickleApiHandoff`로 손쉽게 전환할 수 있게 설계합니다.

---

## 2. 확정된 요구사항 및 정책

| 항목 | 확정 정책 |
|---|---|
| **지원 SDK** | `minSdk = 29` (Android 10) / `targetSdk = 35` (Android 15) |
| **기술 스택** | Kotlin, Jetpack Compose (Material 3), **Hilt**, Room, WorkManager, DataStore, Coroutines/Flow |
| **수신 거절(`REJECTED`) 처리** | 기본 `OFF`, 설정 화면에서 토글로 활성화 가능 |
| **자동 발송 대상 번호** | 정규화 후 한국 **`010` 휴대폰 번호(`^010\d{8}$`, `+8210...` 포함)**만 발송 |
| **연락처 / 지정 번호 제외** | 연락처 저장 번호 제외(기본 `ON`) + 사용자가 추가한 지정 번호 제외 |
| **중복 발송 방지** | 동일 번호(해시 기준) **10분 이내** 재발송 차단 |
| **동작 시간대** | 요일·시간대 스케줄(예: 수업 시간) 복수 등록 및 ON/OFF 지원 |
| **피클 앱 연동** | 설정 화면에서 기기 내 설치된 런처 앱 목록 중 피클 앱을 선택·저장 (`<queries>` 사용, `QUERY_ALL_PACKAGES` 미사용) |
| **기록 보관 기간** | 마스킹 번호·시각·발송 상태만 저장, **24시간 후 자동 삭제** |

### 기본 문구 및 피클 프롬프트

- **상대방 발송 기본 문자 (68자 · 완곡한 어조, 편집 가능)**
  > 지금 전화를 받을 수 없어 죄송합니다. 곧 제 AI 비서 피클 에이전트가 02 번호로 전화드리니 받아주시면 감사하겠습니다.

- **피클 에이전트 기본 프롬프트 (명령·구조화 형식, 편집 가능)**
  ```text
  [부재중 콜백 요청]
  - 대상 번호: {phone}
  - 부재중 시각: {missed_time}
  - 참고: 상대방에게 이미 안내 문자를 발송함

  [수행 지침]
  1. 위 번호로 전화해, 초반 상황 설명은 길게 하지 말고 정중하고 간결하게 인사 및 부재중 사과만 짧게 전할 것.
  2. 바로 용건, 회신 필요 여부, 긴급 사항을 깔끔하게 확인할 것.
  3. 임의의 확답이나 일정 약속은 하지 말고, 내용을 전달한 뒤 직접 연락드리겠다고 안내할 것.

  [결과 보고]
  - 통화 종료 후 상대방의 핵심 용건과 회신 필요 여부를 간결하게 요약해 보고할 것.
  ```

---

## 3. 아키텍처 및 패키지 구조

단일 모듈(`:app`) 내 **UI – Domain – Data – Platform – DI** 계층 분리와 단방향 상태 흐름(UDF, `ViewModel` + `StateFlow`)을 따릅니다.

```text
app/src/main/java/com/picklecallback/
├── PickleCallbackApp.kt        # @HiltAndroidApp, HiltWorkerFactory 기반 WorkManager 설정
├── di/
│   ├── DatabaseModule.kt       # Room Database & DAOs 제공
│   ├── DataStoreModule.kt      # Preferences DataStore 제공
│   ├── RepositoryModule.kt     # Repository 바인딩
│   ├── HandoffModule.kt        # CallbackHandoffStrategy -> NotificationClipboardHandoff 바인딩
│   └── SystemModule.kt         # Clock, ContentResolver, SmsManager, PackageManager 등 제공
├── data/
│   ├── local/
│   │   ├── db/
│   │   │   ├── PickleDatabase.kt
│   │   │   ├── entity/         # CallbackLogEntity, ActiveScheduleEntity, ExcludedNumberEntity, CooldownEntryEntity
│   │   │   └── dao/            # CallbackLogDao, ScheduleDao, ExcludedNumberDao, CooldownDao
│   │   └── prefs/
│   │       └── SettingsDataStore.kt
│   ├── contacts/
│   │   └── AndroidContactLookup.kt   # ContactsContract.PhoneLookup
│   └── repository/             # SettingsRepository, CallbackLogRepository, ScheduleRepository, ExclusionRepository, CooldownRepository
├── domain/
│   ├── model/                  # AppSettings, MissedCallCandidate, CallbackStatus, SkipReason, InstalledAppInfo
│   ├── rules/
│   │   ├── PhoneNormalizer.kt  # +8210 / 하이픈·공백 정규화 및 010 패턴 판별
│   │   ├── PhoneMasker.kt      # 010-****-5678 마스킹
│   │   ├── PhoneHasher.kt      # 로컬 솔트 기반 SHA-256 해시
│   │   ├── ScheduleEvaluator.kt# 요일 비트마스크 & 시간대(자정 걸침 포함) 판별
│   │   └── SmsLengthChecker.kt # 70자 기준 글자 수 및 세그먼트 판별
│   ├── handoff/
│   │   └── CallbackHandoffStrategy.kt
│   └── usecase/
│       ├── HandleMissedCallUseCase.kt
│       └── BuildPicklePromptUseCase.kt
├── platform/
│   ├── call/
│   │   ├── CallStateReceiver.kt      # @AndroidEntryPoint, PHONE_STATE 감지
│   │   └── CallLogVerifier.kt        # CallLog.Calls 조회 및 CallLog._ID 중복 차단
│   ├── sms/
│   │   ├── AutoSmsSender.kt          # SmsManager 발송
│   │   └── SmsSentReceiver.kt        # @AndroidEntryPoint, 전송 결과 수신 및 DB 갱신
│   ├── notification/
│   │   └── CallbackNotificationManager.kt
│   ├── handoff/
│   │   ├── NotificationClipboardHandoff.kt
│   │   └── PickleHandoffActivity.kt  # @AndroidEntryPoint, 투명 Activity (클립보드 복사 + 피클 앱 실행)
│   └── worker/
│       ├── LogCleanupWorker.kt       # @HiltWorker, 24시간 경과 로그/만료 쿨다운 삭제
│       └── CleanupScheduler.kt       # PeriodicWorkRequest 등록
└── ui/
    ├── MainActivity.kt               # @AndroidEntryPoint
    ├── navigation/                   # 하단 3탭 NavHost
    ├── home/                         # HomeScreen, HomeViewModel (메인 토글, 권한 배너, 24시간 기록)
    ├── message/                      # MessageScreen, MessageViewModel (문자 70자 편집, 프롬프트, 피클 앱 선택, 테스트 알림)
    ├── rules/                        # RulesScreen, RulesViewModel (시간대, 연락처/지정번호 제외, 거절 전화 옵션)
    ├── onboarding/                   # PermissionGuideSheet / Screen (권한 및 배터리 최적화 제외)
    └── theme/                        # Material 3 Theme
```

---

## 4. 핵심 동작 흐름 (End-to-End)

```mermaid
flowchart TD
    A["수신 전화 발생 (PHONE_STATE)"] --> B{"RINGING -> IDLE\n(OFFHOOK 미경유)?"}
    B -- 아니오 --> Z["종료"]
    B -- 예 --> C["1.2초 대기 후 CallLog.Calls 조회"]
    C --> D{"MISSED (또는 옵션 ON 시 REJECTED)\n& 미처리 CallLog._ID?"}
    D -- 아니오 --> Z
    D -- 예 --> E{"자동 대응 ON &\n동작 시간대 해당?"}
    E -- 아니오 --> Z
    E -- 예 --> F{"정규화 후 010 번호?"}
    F -- 아니오 --> S1["기록: SKIPPED_NON_MOBILE"]
    F -- 예 --> G{"지정 제외 번호 또는\n연락처 저장 번호?"}
    G -- 예 --> S2["기록: SKIPPED_EXCLUDED / CONTACT"]
    G -- 아니오 --> H{"최근 10분 내\n동일 번호 해시 발송?"}
    H -- 예 --> S3["기록: SKIPPED_COOLDOWN"]
    H -- 아니오 --> I["DB 기록(SENDING, 마스킹 번호)\n& 쿨다운 해시 저장(10분)"]
    I --> J["SmsManager 자동 발송 (sentIntent 포함)"]
    J --> K["SmsSentReceiver -> DB 상태 갱신\n(SENT / FAILED)"]
    J --> L["CallbackHandoffStrategy 실행\n-> 알림 게시 (원본 번호 PendingIntent 전달)"]
    L --> M["사용자 알림 탭 -> PickleHandoffActivity"]
    M --> N["프롬프트 클립보드 복사 -> 피클 앱 실행 -> finish()"]
```

### Android OS 제약 사항 대응
1. **`PHONE_STATE` 중복 이벤트 & CallLog 기록 지연**
   - Android 9+에서는 `ACTION_PHONE_STATE_CHANGED`가 동일 통화에 대해 두 번 발생할 수 있고, `IDLE` 시점에 `CallLog`가 아직 기록되지 않았을 수 있습니다.
   - `goAsync()` + 짧은 지연(약 1.2초) 후 `CallLog.Calls`에서 최근 부재중 항목을 조회하고, `callback_logs.call_log_id`(UNIQUE)로 중복 처리를 원천 차단합니다.
2. **Android 10+ 백그라운드 클립보드 제한 & Android 12+ BAL 제한**
   - 알림 클릭 시 `BroadcastReceiver`가 아닌 투명 포그라운드 Activity(`PickleHandoffActivity`, `exported="false"`)를 실행합니다.
   - Activity가 포커스를 얻은 상태에서 `ClipboardManager`에 프롬프트를 복사하고, 저장된 `picklePackageName`의 런처 인텐트를 실행한 뒤 Toast를 띄우고 `finish()` 합니다.
3. **Hilt + WorkManager 연동**
   - `AndroidManifest.xml`에서 기본 `WorkManagerInitializer`를 제거(`tools:node="remove"`)하고, `PickleCallbackApp`이 `Configuration.Provider`를 구현하여 `HiltWorkerFactory`를 제공합니다.
4. **권한 및 배터리 최적화**
   - 필요 런타임 권한: `READ_PHONE_STATE`, `READ_CALL_LOG`, `SEND_SMS`, `READ_CONTACTS`, `POST_NOTIFICATIONS`(Android 13+).
   - 삼성 One UI 등의 백그라운드 절전을 피하기 위해 온보딩·홈 배너에서 배터리 최적화 제외 설정 화면으로 바로 이동할 수 있게 안내합니다.

---

## 5. 데이터 스키마 설계

### A. DataStore Preferences (`SettingsDataStore`)

| Key | Type | 기본값 | 설명 |
|---|---|---|---|
| `auto_reply_enabled` | `Boolean` | `false` | 전체 자동 대응 마스터 스위치 |
| `schedule_mode_enabled` | `Boolean` | `false` | `false`: 항상 동작 / `true`: 등록된 시간대에만 동작 |
| `sms_template` | `String` | 68자 기본 문구 | 자동 발송 문자 문구 |
| `prompt_template` | `String` | 구조화 기본 프롬프트 | 피클 복사 프롬프트 (`{phone}`, `{missed_time}`) |
| `pickle_package_name` | `String` | `""` | 사용자가 선택한 피클 앱 패키지명 |
| `exclude_saved_contacts` | `Boolean` | `true` | 연락처 저장 번호 제외 여부 |
| `include_rejected_calls` | `Boolean` | `false` | 직접 수신 거절 통화 포함 여부 |
| `local_hash_salt` | `String` | 최초 1회 UUID/난수 생성 | 쿨다운 단방향 해시용 로컬 솔트 |

### B. Room Database (`PickleDatabase`)

1. **`callback_logs`** *(24시간 후 자동 삭제)*
   - `id: Long` (PK, autoGenerate)
   - `callLogId: Long` (UNIQUE — CallLog `_ID`, 테스트 알림은 음수/별도 처리)
   - `maskedNumber: String` (예: `010-****-5678`, 원본 번호 저장 금지)
   - `occurredAt: Long` (epoch millis)
   - `status: String` (`SENDING`, `SENT`, `FAILED`, `SKIPPED`)
   - `reason: String?` (`NON_MOBILE`, `EXCLUDED_NUMBER`, `SAVED_CONTACT`, `COOLDOWN`, `SMS_ERROR_...`)
   - `createdAt: Long` (epoch millis, 24시간 만료 기준)

2. **`active_schedules`**
   - `id: Long` (PK, autoGenerate)
   - `label: String` (예: `"수업 시간"`)
   - `daysOfWeekMask: Int` (월~일 7비트 마스크)
   - `startMinute: Int` (`0..1439`)
   - `endMinute: Int` (`0..1439`, `endMinute < startMinute`이면 자정 걸침으로 해석)
   - `enabled: Boolean`

3. **`excluded_numbers`**
   - `id: Long` (PK, autoGenerate)
   - `normalizedNumber: String` (UNIQUE, 예: `01012345678`)
   - `memo: String`
   - `createdAt: Long`

4. **`cooldown_entries`** *(10분 TTL, 원본 번호 미저장)*
   - `numberHash: String` (PK, `SHA-256(salt + ":" + normalizedNumber)`)
   - `lastSentAt: Long`
   - `expiresAt: Long` (`lastSentAt + 10분`)

### C. 24시간 자동 삭제 정책
- `LogCleanupWorker` (`PeriodicWorkRequest`, 6시간 주기): `createdAt < now - 24h`인 `callback_logs`와 `expiresAt < now`인 `cooldown_entries` 삭제.
- DAO 조회 쿼리에서도 `WHERE createdAt >= :cutoff24h` 조건을 상시 적용해 24시간이 지난 항목이 화면에 노출되지 않도록 이중 보장합니다.

---

## 6. UI 화면 구성 (Compose Material 3)

하단 3탭 네비게이션으로 구성합니다.

1. **홈 (`HomeScreen`)**
   - 자동 대응 ON/OFF 대형 스위치 및 현재 활성 상태 배지(항상 동작 / 활성 시간대명 표시)
   - 누락된 권한·배터리 최적화 미해제 경고 카드(원클릭 설정 이동)
   - 최근 24시간 부재중 대응 기록 목록 (마스킹 번호, 시각, 발송/실패/제외 상태 칩)
2. **문자·피클 (`MessageScreen`)**
   - 사과 문자 편집기 + `68 / 70자` 실시간 카운터 (70자 초과 시 분할/LMS 주의 표시) + 기본 문구 복원
   - 피클 프롬프트 템플릿 편집기 + 실시간 치환 미리보기 + 기본 프롬프트 복원
   - 피클 앱 선택기 (기기 설치 런처 앱 검색·선택) + **"테스트 알림 보내기"** 버튼 (실제 문자 발송 없이 알림 → 복사 → 피클 실행 검증)
3. **규칙 (`RulesScreen`)**
   - 동작 시간대 모드 스위치 + 시간대(수업/회의 등) 추가·수정·삭제·토글
   - 연락처 저장 번호 제외 토글
   - 지정 제외 번호 목록(직접 입력 추가·삭제)
   - 직접 수신 거절(`REJECTED`) 전화 포함 토글

---

## 7. 단계별 구현 마일스톤

- **Phase 1 — 프로젝트 스캐폴딩 & 도메인/데이터 계층**
  - Android Gradle(Kotlin DSL, Version Catalog), Compose, Hilt, Room, DataStore, WorkManager 구성
  - 도메인 규칙(`PhoneNormalizer`, `PhoneMasker`, `PhoneHasher`, `ScheduleEvaluator`, `BuildPicklePromptUseCase`) 구현 및 단위 테스트 작성
- **Phase 2 — 부재중 감지 & 자동 문자 발송 파이프라인**
  - `CallStateReceiver`, `CallLogVerifier`, `AndroidContactLookup`, `HandleMissedCallUseCase` 구현
  - `AutoSmsSender`, `SmsSentReceiver`, `LogCleanupWorker` 구현 및 UseCase 단위 테스트
- **Phase 3 — 알림 & 피클 핸드오프**
  - `CallbackNotificationManager`, `NotificationClipboardHandoff`, `PickleHandoffActivity` 구현
  - 런처 앱 목록 조회 및 테스트 알림 플로우 연동
- **Phase 4 — Compose UI 완성 & 실기기 검증**
  - 권한 온보딩 + 홈 / 문자·피클 / 규칙 3탭 UI 구현
  - 실기기 시나리오 테스트(부재중, 수신 거절, 010 외 번호, 연락처 제외, 10분 쿨다운, 24시간 만료, 절전 상태) 및 사이드로드 APK 빌드
