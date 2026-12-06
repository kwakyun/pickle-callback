

https://github.com/user-attachments/assets/b71d8cc6-df58-4a97-9f4f-a251a772e820

# pickle-callback

부재중 전화가 오면 내 번호로 상대에게 안내 문자를 자동으로 보내고, 알림 탭 한 번으로 피클 AI 에이전트가 대신 다시 전화하도록 이어 주는 온디바이스 Android 앱입니다.

[![Build Android APK](https://github.com/kwakyun/pickle-callback/actions/workflows/build-apk.yml/badge.svg)](https://github.com/kwakyun/pickle-callback/actions/workflows/build-apk.yml)
![Platform](https://img.shields.io/badge/platform-Android%2010%2B-3DDC84)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1.0-7F52FF)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202025.02.00-4285F4)
![targetSdk](https://img.shields.io/badge/targetSdk-35-informational)



---

## 목차

1. [시연 영상](#1-시연-영상)
2. [문제 정의](#2-문제-정의)
3. [핵심 기능](#3-핵심-기능)
4. [시스템 아키텍처](#4-시스템-아키텍처)
5. [부재중 처리 파이프라인](#5-부재중-처리-파이프라인)
6. [데이터 모델](#6-데이터-모델)
7. [개인정보 및 보안 설계](#7-개인정보-및-보안-설계)
8. [개발 환경 및 버전](#8-개발-환경-및-버전)
9. [빌드 및 실행](#9-빌드-및-실행)
10. [앱 사용 방법](#10-앱-사용-방법)
11. [테스트 전략](#11-테스트-전략)
12. [CI/CD](#12-cicd)
13. [프로젝트 구조](#13-프로젝트-구조)
14. [한계와 확장 계획](#14-한계와-확장-계획)

---

## 1. 시연 영상

https://github.com/user-attachments/assets/6deb27ab-7a1f-4080-8b50-9b8d8e8c6274


<p align="center">
  <img width="480" height="1040" alt="demo" src="https://github.com/user-attachments/assets/7ec52862-77e8-48e0-aa35-40707a0a15e4" />
</p>

위 GIF는 3배속 미리보기입니다. 원본 속도 영상(약 2분 10초, 720x1600, H.264)은 [docs/assets/demo.mp4](docs/assets/demo.mp4)에서 볼 수 있습니다.

촬영 환경

| 항목 | 값 |
|---|---|
| 기기 | Docker 에뮬레이터 `pickle_api35` (Pixel 6 프로필, 1080x2400) |
| OS | Android 15 (API 35), `google_apis` x86_64 시스템 이미지 |
| 부재중 전화 | 에뮬레이터 GSM 콘솔 `adb emu gsm call` / `gsm cancel` |
| 녹화 | `adb shell screenrecord`, 모든 조작은 adb 입력 스크립트로 자동 수행 |
| 피클 앱 | 에뮬레이터에 피클 앱이 없어 Google Messages를 대체 앱으로 연결 |

장면 구성

| 순서 | 장면 | 확인 포인트 |
|---|---|---|
| 1 | 홈 화면, 자동 대응 꺼짐 상태 | 기록 0건 |
| 2 | 문자·피클 탭 | 68 / 70자 기본 문자, 프롬프트 템플릿과 샘플 치환 미리보기 |
| 3 | 피클 앱 선택 다이얼로그에서 검색 후 연결 | 설치된 런처 앱 목록 조회, 연결 완료 스낵바 |
| 4 | 규칙 탭 | 동작 시간대, 연락처 저장 번호 제외, 거절 통화 포함, 지정 제외 번호 |
| 5 | 홈에서 자동 대응 ON | 상태 배지가 "항상 동작 중"으로 변경 |
| 6 | 010-1234-5678 수신 후 응답 없이 종료 | 약 1.2초 뒤 기록에 `010-****-5678` 발송됨 표시 |
| 7 | 알림 패널에서 피클 콜백 알림 탭 | 프롬프트가 클립보드에 복사(민감 정보로 가려짐)되고 연결한 앱 실행 |
| 8 | Messages 대화방 | 사용자 번호로 상대에게 실제 발송된 안내 문자 확인 |
| 9 | 같은 번호로 10분 이내 재수신 | 기록 2건, 새 항목은 제외됨 "10분 내 중복 발송 방지" |

---

## 2. 문제 정의

피클 AI가 대신 전화를 걸면 수신자 화면에는 낯선 02 번호가 표시되고, 상대는 스팸으로 판단해 받지 않는 경우가 많습니다. 이 앱은 그 사이를 메웁니다.

1. 부재중 전화를 감지합니다.
2. 사용자 본인 번호로 상대에게 "곧 02 번호로 AI 비서가 전화드립니다"라는 안내 문자를 먼저 보냅니다.
3. 알림을 탭하면 상대 번호가 채워진 피클 프롬프트가 복사되고 피클 앱이 열립니다.
4. 사용자가 붙여넣고 보내면 피클이 02 번호로 전화해 용건을 받아 요약합니다.

기본 발송 문자 (68자, 단문 SMS 70자 이내)

```text
지금 전화를 받을 수 없어 죄송합니다. 곧 제 AI 비서 피클 에이전트가 02 번호로 전화드리니 받아주시면 감사하겠습니다.
```

---

## 3. 핵심 기능

| 영역 | 기능 | 구현 위치 |
|---|---|---|
| 감지 | `RINGING -> IDLE` (OFFHOOK 미경유) 전이 감지, CallLog 교차 검증 | `CallStateReceiver`, `CallStateTracker`, `CallLogVerifier` |
| 필터링 | 마스터 스위치, 동작 시간대(요일 비트마스크, 자정 걸침), 010 휴대폰 번호만 허용 | `HandleMissedCallUseCase`, `ScheduleEvaluator`, `PhoneNormalizer` |
| 제외 | 연락처 저장 번호 제외(기본 ON), 사용자 지정 제외 번호 | `AndroidContactLookup`, `ExclusionRepository` |
| 중복 방지 | CallLog `_ID` UNIQUE 제약, 동일 번호 10분 쿨다운(솔트 해시 기준) | `CallbackLogDao`, `CooldownRepository`, `PhoneHasher` |
| 발송 | `SmsManager` 발송과 `sentIntent` 결과 수신 후 상태 갱신 | `AutoSmsSender`, `SmsSentReceiver` |
| 핸드오프 | 알림, 비공개 투명 Activity, 클립보드 복사, 피클 앱 실행 | `NotificationClipboardHandoff`, `PickleHandoffActivity` |
| 편집 | 문자 템플릿 70자 카운터, 프롬프트 템플릿과 실시간 미리보기, 피클 앱 선택 | `MessageScreen`, `SmsLengthChecker` |
| 정리 | 24시간 경과 기록, 만료 쿨다운 자동 삭제 (6시간 주기) | `LogCleanupWorker` |

---

## 4. 시스템 아키텍처

Clean Architecture 기반 멀티 모듈 구조입니다. 도메인 계층은 Android 의존성이 없는 순수 Kotlin(JVM) 모듈이며, 플랫폼 기능은 모두 Port 인터페이스 뒤에 숨기고 Hilt `@Binds`로 주입합니다.

### 4.1 모듈 의존 그래프

```mermaid
flowchart TB
    app[":app<br/>Application, MainActivity, Hilt 진입점"]

    subgraph feature["feature 계층 (Android Library)"]
        ui[":feature:ui<br/>Compose 화면, ViewModel"]
        pipeline[":feature:call-pipeline<br/>Receiver, SMS, 알림, 핸드오프"]
    end

    subgraph core["core 계층"]
        data[":core:data<br/>Room, DataStore, WorkManager<br/>(Android Library)"]
        domain[":core:domain<br/>UseCase, Rules, Port<br/>(Pure Kotlin JVM)"]
        model[":core:model<br/>도메인 모델<br/>(Pure Kotlin JVM)"]
    end

    app --> ui
    app --> pipeline
    app --> data
    app --> domain
    ui --> domain
    pipeline --> domain
    data --> domain
    domain --> model
    ui --> model
    pipeline --> model
    data --> model
```

### 4.2 계층별 책임

```mermaid
flowchart LR
    subgraph Presentation
        S["Compose Screen"] -->|이벤트| VM["ViewModel"]
        VM -->|StateFlow| S
    end

    subgraph Domain
        UC["UseCase<br/>HandleMissedCall<br/>BuildPicklePrompt"]
        R["Rules<br/>Normalizer, Masker<br/>Hasher, ScheduleEvaluator"]
        P["Port / Repository 인터페이스"]
        UC --> R
        UC --> P
    end

    subgraph Data_Platform["Data / Platform"]
        RI["RepositoryImpl<br/>Room, DataStore"]
        PI["Port 구현<br/>SmsManager, ContactsContract<br/>PackageManager, WorkManager"]
    end

    VM --> UC
    VM --> P
    P -.구현.-> RI
    P -.구현.-> PI
```

| 원칙 | 적용 방식 |
|---|---|
| 의존성 역전 | `SmsSender`, `ContactLookup`, `TimeProvider`, `LocalSaltProvider`, `InstalledAppProvider`, `CleanupScheduler`를 도메인 Port로 정의하고 data, pipeline 모듈이 구현 |
| 단방향 데이터 흐름 | ViewModel이 `StateFlow<UiState>`를 노출하고 화면은 이벤트만 전달 |
| 테스트 용이성 | 도메인 로직 전체를 JVM 단위 테스트로 검증, 시간은 `TimeProvider`로 주입 |
| 확장 지점 | `CallbackHandoffStrategy` 하나만 교체하면 수동 핸드오프에서 API 자동 호출로 전환 가능 |

### 4.3 런타임 컴포넌트

```mermaid
flowchart LR
    OS["Android Telephony"] -->|PHONE_STATE| CSR["CallStateReceiver<br/>(exported, goAsync)"]
    CSR --> CLV["CallLogVerifier<br/>CallLog.Calls 조회"]
    CLV --> UC["HandleMissedCallUseCase"]
    UC --> DB[("Room<br/>PickleDatabase")]
    UC --> DS[("DataStore<br/>Settings")]
    UC --> SMS["AutoSmsSender<br/>SmsManager"]
    SMS -->|sentIntent| SSR["SmsSentReceiver<br/>(not exported)"]
    SSR --> DB
    UC --> HO["NotificationClipboardHandoff"]
    HO --> NM["Notification"]
    NM -->|PendingIntent| HA["PickleHandoffActivity<br/>(not exported, translucent)"]
    HA --> CB["ClipboardManager"]
    HA --> PK["피클 앱 Launch Intent"]
    WM["WorkManager<br/>LogCleanupWorker"] --> DB
```

---

## 5. 부재중 처리 파이프라인

### 5.1 의사결정 흐름

`HandleMissedCallUseCase`는 아래 순서로 평가하며, 앞 단계에서 걸러지면 이후 단계는 실행하지 않습니다.

```mermaid
flowchart TD
    A["PHONE_STATE 수신"] --> B{"RINGING -> IDLE<br/>OFFHOOK 미경유?"}
    B -- 아니오 --> X["무시"]
    B -- 예 --> C["1.2초 대기 후 CallLog 조회"]
    C --> D{"자동 대응 ON?"}
    D -- 아니오 --> X
    D -- 예 --> E{"거절 통화이고<br/>거절 포함 옵션 OFF?"}
    E -- 예 --> X
    E -- 아니오 --> F{"시간대 모드 ON이고<br/>활성 시간대 밖?"}
    F -- 예 --> X
    F -- 아니오 --> G{"이미 처리한<br/>CallLog _ID?"}
    G -- 예 --> X
    G -- 아니오 --> H{"010 휴대폰 번호?"}
    H -- 아니오 --> S1["SKIPPED NON_MOBILE"]
    H -- 예 --> I{"지정 제외 번호?"}
    I -- 예 --> S2["SKIPPED EXCLUDED_NUMBER"]
    I -- 아니오 --> J{"연락처 저장 번호?"}
    J -- 예 --> S3["SKIPPED SAVED_CONTACT"]
    J -- 아니오 --> K{"10분 쿨다운 중?"}
    K -- 예 --> S4["SKIPPED COOLDOWN"]
    K -- 아니오 --> L["SENDING 기록, 쿨다운 해시 저장"]
    L --> M["SMS 발송"]
    M -- 즉시 실패 --> F1["FAILED"]
    M -- 접수 --> N["피클 핸드오프 알림 게시"]
    M -.sentIntent.-> O["SENT 또는 FAILED 갱신"]
```

### 5.2 시퀀스

```mermaid
sequenceDiagram
    autonumber
    participant Caller as 발신자
    participant OS as Android OS
    participant RX as CallStateReceiver
    participant UC as HandleMissedCallUseCase
    participant DB as Room
    participant SMS as SmsManager
    participant User as 사용자
    participant HA as PickleHandoffActivity
    participant Pickle as 피클 앱

    Caller->>OS: 전화 발신
    OS->>RX: RINGING
    OS->>RX: IDLE (응답 없음)
    RX->>RX: goAsync, 1.2초 대기
    RX->>OS: CallLog.Calls 최신 MISSED 조회
    RX->>UC: MissedCallCandidate
    UC->>DB: 설정, 시간대, 제외, 쿨다운 확인
    UC->>DB: SENDING 기록 (마스킹 번호)
    UC->>SMS: sendTextMessage
    SMS-->>Caller: 안내 문자 (사용자 번호로 발신)
    SMS-->>DB: sentIntent, SENT 갱신
    UC->>User: 핸드오프 알림
    User->>HA: 알림 탭
    HA->>HA: 프롬프트 클립보드 복사
    HA->>Pickle: Launch Intent
    User->>Pickle: 붙여넣기, 전송
    Pickle-->>Caller: 02 번호로 AI 콜백
```

### 5.3 Android 플랫폼 제약 대응

| 제약 | 원인 | 대응 |
|---|---|---|
| PHONE_STATE 중복 브로드캐스트 | Android 9 이상에서 동일 통화 이벤트가 2회 전달될 수 있음 | `CallStateTracker` 상태 머신과 CallLog `_ID` UNIQUE 제약으로 이중 차단 |
| CallLog 기록 지연 | IDLE 시점에 CallLog가 아직 커밋되지 않을 수 있음 | `goAsync()` 후 1,200ms 지연 조회 |
| 백그라운드 클립보드 접근 제한 | Android 10 이상은 포커스 없는 앱의 클립보드 접근 차단 | 포커스를 가진 투명 Activity에서 복사 |
| Background Activity Launch 제한 | Android 12 이상은 Receiver에서 Activity 실행 제한 | 알림의 Activity PendingIntent로 사용자 상호작용 기반 실행 |
| 패키지 가시성 | Android 11 이상은 설치 앱 조회 제한 | `QUERY_ALL_PACKAGES` 대신 LAUNCHER `<queries>` 선언 |
| Hilt Worker 주입 | 기본 WorkManager 초기화는 HiltWorkerFactory를 쓰지 않음 | `WorkManagerInitializer` 제거, `Configuration.Provider` 구현 |
| 제조사 절전 정책 | One UI 등에서 백그라운드 Receiver 지연 | 홈 배너에서 배터리 최적화 제외 설정으로 바로 이동 |

---

## 6. 데이터 모델

### 6.1 Room (`PickleDatabase`)

```mermaid
erDiagram
    callback_logs {
        Long id PK
        Long callLogId UK "CallLog _ID"
        String maskedNumber "010-****-5678"
        Long occurredAt
        String status "SENDING SENT FAILED SKIPPED"
        String reason "nullable"
        Long createdAt "24시간 TTL 기준"
    }
    cooldown_entries {
        String numberHash PK "SHA-256(salt:number)"
        Long lastSentAt
        Long expiresAt "lastSentAt + 10분"
    }
    active_schedules {
        Long id PK
        String label
        Int daysOfWeekMask "월-일 7비트"
        Int startMinute "0-1439"
        Int endMinute "start보다 작으면 자정 걸침"
        Boolean enabled
    }
    excluded_numbers {
        Long id PK
        String normalizedNumber UK
        String memo
        Long createdAt
    }
```

테이블 간 외래 키는 없습니다. 원본 번호와 기록이 결합되지 않도록 의도적으로 분리했습니다.

### 6.2 DataStore Preferences

| Key | Type | 기본값 | 설명 |
|---|---|---|---|
| `auto_reply_enabled` | Boolean | false | 자동 대응 마스터 스위치 |
| `schedule_mode_enabled` | Boolean | false | false는 항상 동작, true는 등록 시간대에만 동작 |
| `sms_template` | String | 68자 기본 문구 | 자동 발송 문자 |
| `prompt_template` | String | 구조화 기본 프롬프트 | `{phone}`, `{missed_time}` 치환 |
| `pickle_package_name` | String | 빈 문자열 | 선택한 피클 앱 패키지명 |
| `exclude_saved_contacts` | Boolean | true | 연락처 저장 번호 제외 |
| `include_rejected_calls` | Boolean | false | 직접 거절한 통화 포함 |
| `local_hash_salt` | String | 최초 1회 생성 | 쿨다운 해시용 로컬 솔트 |

---

## 7. 개인정보 및 보안 설계

| 원칙 | 구현 | 검증 |
|---|---|---|
| 기기 외부 전송 없음 | `INTERNET` 권한 미선언 | CI에서 병합 Manifest 파싱, 발견 시 빌드 실패 |
| 설치 앱 전체 조회 금지 | `QUERY_ALL_PACKAGES` 미선언, LAUNCHER `<queries>`만 사용 | CI Manifest 감사 |
| 백업 차단 | `android:allowBackup="false"` | CI Manifest 감사 |
| 원본 번호 비저장 | 기록에는 `010-****-5678` 마스킹 번호만 저장 | `PrivacyAndManifestWhiteBoxAuditTest` |
| 쿨다운 비가역 처리 | 로컬 랜덤 솔트 기반 SHA-256 해시로만 비교 | `PhoneHasherTest` |
| 자동 만료 | 기록 24시간, 쿨다운 10분 후 삭제, 조회 쿼리에도 24시간 조건 적용 | `PickleDatabaseDaoWhiteBoxTest` |
| 원본 번호 전달 경로 최소화 | 원본 번호는 비공개 Activity로 가는 PendingIntent에만 일시 보관 | `PickleHandoffActivity` `exported="false"` CI 감사 |
| 로그 노출 방지 | 예외 로그에 번호 대신 예외 클래스명만 기록 | 코드 리뷰 기준 |

피클 앱에 프롬프트를 붙여넣는 순간 상대 번호는 피클 서비스로 전달됩니다. 이 지점은 사용자의 명시적 행동으로만 일어나도록 설계했습니다.

---

## 8. 개발 환경 및 버전

### 8.1 Android 타깃

| 항목 | 값 | 비고 |
|---|---|---|
| minSdk | 29 | Android 10 |
| targetSdk | 35 | Android 15 |
| compileSdk | 35 | Android 15 |
| Build Tools | 35.0.0 | Docker 이미지 기준 |
| applicationId | `com.picklecallback` | |
| versionName / versionCode | 1.0.0 / 1 | |
| 지원 기기 | SMS 발송 가능한 SIM 장착 Android 10 이상 실기기 | 태블릿, Wi-Fi 전용 기기 제외 |
| 배포 형태 | Debug APK 사이드로드 | Play 스토어 배포 대상 아님 |

### 8.2 빌드 툴체인

| 도구 | 버전 |
|---|---|
| JDK (빌드 실행) | 21 (Temurin) |
| Java 소스/타깃 호환성 | 17 |
| Kotlin | 2.1.0 |
| Gradle Wrapper | 8.11.1 |
| Android Gradle Plugin | 8.7.3 |
| KSP | 2.1.0-1.0.29 |
| Kotlin DSL + Version Catalog | `gradle/libs.versions.toml` |

### 8.3 주요 라이브러리

| 분류 | 라이브러리 | 버전 |
|---|---|---|
| UI | Jetpack Compose BOM | 2025.02.00 |
| UI | Material 3, Material Icons Extended | BOM 관리 |
| UI | Activity Compose | 1.10.0 |
| UI | Navigation Compose | 2.8.7 |
| Lifecycle | lifecycle-runtime / viewmodel (compose) | 2.8.7 |
| DI | Hilt (Dagger) | 2.55 |
| DI | AndroidX Hilt (work, navigation-compose) | 1.2.0 |
| 저장소 | Room | 2.6.1 |
| 저장소 | DataStore Preferences | 1.1.2 |
| 백그라운드 | WorkManager | 2.10.0 |
| 비동기 | Kotlin Coroutines | 1.9.0 |
| Core | core-ktx | 1.15.0 |

### 8.4 테스트 라이브러리

| 라이브러리 | 버전 | 용도 |
|---|---|---|
| JUnit | 4.13.2 | 테스트 러너 |
| Robolectric | 4.14.1 | JVM에서 Android 프레임워크, Compose UI 테스트 |
| Turbine | 1.2.0 | Flow 검증 |
| kotlinx-coroutines-test | 1.9.0 | 가상 시간 기반 코루틴 테스트 |
| Room Testing, Work Testing | 2.6.1, 2.10.0 | DAO, Worker 검증 |
| Kotlinx Kover | 0.9.1 | 커버리지 집계 |

### 8.5 런타임 권한

| 권한 | 용도 | 요청 시점 |
|---|---|---|
| `READ_PHONE_STATE` | 통화 상태 브로드캐스트 수신 | 최초 실행 |
| `READ_CALL_LOG` | 부재중 항목, 발신 번호 확인 | 최초 실행 |
| `SEND_SMS` | 안내 문자 자동 발송 | 최초 실행 |
| `READ_CONTACTS` | 연락처 저장 번호 제외 | 최초 실행 |
| `POST_NOTIFICATIONS` | 핸드오프 알림 (Android 13 이상) | 최초 실행 |

---

## 9. 빌드 및 실행

실행 경로는 세 가지입니다. 실기기에서 바로 써 보려면 9.1, 로컬 개발은 9.2, 실기기 없이 부재중 시나리오를 재현하려면 9.3을 사용합니다.

### 9.1 릴리스 APK 설치 (가장 빠른 방법)

1. 휴대폰 브라우저에서 [Releases](https://github.com/kwakyun/pickle-callback/releases) 페이지를 엽니다.
2. `latest-debug` 또는 `v*` 태그의 `pickle-callback-debug.apk`를 내려받습니다.
3. 설정 > 보안 > 출처를 알 수 없는 앱 설치에서 사용 중인 브라우저를 허용합니다.
4. APK를 열어 설치합니다.

### 9.2 로컬 빌드 (Android Studio 또는 CLI)

사전 요구 사항

| 항목 | 요구 버전 |
|---|---|
| JDK | 21 (`JAVA_HOME` 설정) |
| Android SDK | Platform 35, Build-Tools 35.0.0, Platform-Tools |
| Android Studio | Ladybug (2024.2) 이상 권장, AGP 8.7 지원 버전 |

```bash
git clone https://github.com/kwakyun/pickle-callback.git
cd pickle-callback

# 단위 테스트 + Debug APK 빌드
./gradlew :core:domain:test testDebugUnitTest assembleDebug

# 결과물
# app/build/outputs/apk/debug/app-debug.apk
```

USB 디버깅이 켜진 기기에 설치하고 실행합니다.

```bash
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb shell dumpsys deviceidle whitelist +com.picklecallback
adb shell am start -n com.picklecallback/.MainActivity
```

Windows PowerShell에서는 `./gradlew` 대신 `.\gradlew.bat`을 사용합니다.

### 9.3 Docker 기반 빌드 및 에뮬레이터

로컬에 Android SDK를 설치하지 않고 빌드, 테스트, 에뮬레이터 실행까지 컨테이너로 처리합니다.

```mermaid
flowchart LR
    subgraph Host["Host (Windows / Linux)"]
        PS["scripts/emu.ps1"]
        Browser["Browser<br/>localhost:6080"]
    end
    subgraph Docker["Docker Compose"]
        B["builder<br/>JDK 21 + SDK 35<br/>Gradle 빌드, 테스트"]
        E["emulator<br/>Android 15 x86_64<br/>KVM, GSM Modem, noVNC"]
    end
    PS -->|build / test| B
    PS -->|install / missed-call| E
    B -->|app-debug.apk<br/>공유 볼륨| E
    Browser -->|noVNC| E
```

| 서비스 | 이미지 | 내용 |
|---|---|---|
| builder | `pickle-callback-sdk:35` | Temurin 21, cmdline-tools, platforms;android-35, build-tools;35.0.0 |
| emulator | `pickle-callback-emulator:35` | `system-images;android-35;google_apis;x86_64`, Pixel 6 AVD, RAM 4GB, 4 Core, GSM Modem |

| 포트 | 용도 |
|---|---|
| 5554 | 에뮬레이터 콘솔 (GSM 전화, SMS 시뮬레이션) |
| 5555 | ADB over TCP |
| 6080 | noVNC 웹 뷰어 |

호스트 요구 사항: Docker Desktop(Compose v2), KVM 가상화 지원(`/dev/kvm`). Windows는 WSL2 백엔드에서 중첩 가상화가 활성화되어 있어야 합니다.

```powershell
# 1. 에뮬레이터 기동 (최초 실행 시 이미지 빌드로 수 분 소요)
.\scripts\emu.ps1 up

# 2. 부팅 완료 확인 (sys.boot_completed = 1)
.\scripts\emu.ps1 status

# 3. 브라우저로 화면 확인
#    http://localhost:6080/vnc.html?autoconnect=true

# 4. 컨테이너에서 APK 빌드 후 설치, 권한 자동 부여, 실행
.\scripts\emu.ps1 build
.\scripts\emu.ps1 install

# 5. 부재중 전화 시뮬레이션 (4초 울린 뒤 끊기)
.\scripts\emu.ps1 missed-call -Phone 01012345678 -RingSeconds 4

# 기타
.\scripts\emu.ps1 test                 # 컨테이너에서 단위 테스트
.\scripts\emu.ps1 logs                 # 에뮬레이터 로그
.\scripts\emu.ps1 adb logcat -s CallStateReceiver
.\scripts\emu.ps1 down                 # 중지
```

Linux, macOS에서는 동일한 작업을 Compose로 직접 실행합니다.

```bash
docker compose up -d --build emulator
docker compose run --rm builder ./gradlew assembleDebug
docker exec pickle-emulator adb -s emulator-5556 install -r -g /workspace/app/build/outputs/apk/debug/app-debug.apk
docker exec pickle-emulator adb -s emulator-5556 emu gsm call 01012345678
docker exec pickle-emulator adb -s emulator-5556 emu gsm cancel 01012345678
```

에뮬레이터에서는 실제 통신사 망이 없으므로 SMS 발송 결과가 실패로 기록될 수 있습니다. 감지, 필터링, 기록, 알림, 핸드오프 흐름 검증 용도로 사용하고 실제 문자 수신은 실기기에서 확인합니다.

---

## 10. 앱 사용 방법

### 10.1 최초 설정

| 단계 | 화면 | 작업 |
|---|---|---|
| 1 | 홈 | 권한 배너에서 전화, 통화 기록, SMS, 연락처, 알림 권한을 모두 허용 |
| 2 | 홈 | 배터리 최적화 제외 배너를 눌러 "제한 없음"으로 설정 (삼성 One UI 등 필수) |
| 3 | 문자·피클 | 피클 앱 선택기에서 설치된 피클 앱 지정 |
| 4 | 문자·피클 | 테스트 알림 보내기로 알림, 복사, 피클 실행이 동작하는지 확인 (실제 문자 미발송) |
| 5 | 홈 | 자동 대응 스위치 ON |

### 10.2 화면 구성

| 탭 | 구성 요소 |
|---|---|
| 홈 | 자동 대응 스위치, 현재 상태 배지(항상 동작 또는 활성 시간대명), 권한 및 절전 경고 카드, 최근 24시간 대응 기록(마스킹 번호, 시각, 상태 칩) |
| 문자·피클 | 문자 편집기와 `n / 70자` 카운터(초과 시 분할 경고), 기본 문구 복원, 프롬프트 템플릿 편집과 미리보기, 피클 앱 선택, 테스트 알림 |
| 규칙 | 동작 시간대 모드와 시간대 추가, 수정, 삭제, 토글, 연락처 저장 번호 제외, 지정 제외 번호 관리, 거절 통화 포함 옵션 |

### 10.3 일상 사용 흐름

1. 수업이나 회의 중 걸려 온 전화를 받지 못하면 상대에게 안내 문자가 자동으로 나갑니다.
2. 상태 표시줄에 피클 콜백 알림이 뜹니다.
3. 알림을 탭하면 프롬프트가 복사된 상태로 피클 앱이 열립니다.
4. 입력창에 붙여넣고 보내면 피클이 02 번호로 전화하고 통화 결과를 요약해 줍니다.

피클 프롬프트 기본 템플릿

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

### 10.4 기록 상태 해석

| 상태 | 사유 | 의미 |
|---|---|---|
| SENDING | | 발송 요청 후 결과 대기 |
| SENT | | 통신사 접수 완료 |
| FAILED | `SMS_ERROR_*` | 발송 실패 (무선 꺼짐, 서비스 없음 등) |
| SKIPPED | `NON_MOBILE` | 010 휴대폰 번호가 아님 |
| SKIPPED | `EXCLUDED_NUMBER` | 지정 제외 번호 |
| SKIPPED | `SAVED_CONTACT` | 연락처에 저장된 번호 |
| SKIPPED | `COOLDOWN` | 같은 번호에 10분 이내 발송 이력 있음 |

### 10.5 문제 해결

| 증상 | 확인 사항 |
|---|---|
| 부재중인데 아무 기록이 없음 | 자동 대응 ON, 시간대 모드 범위, 배터리 최적화 제외, 전화 및 통화 기록 권한 |
| 기록은 있는데 문자가 안 감 | SEND_SMS 권한, 기본 SIM 설정, 기록 상태의 FAILED 사유 |
| 알림을 눌러도 피클이 안 열림 | 문자·피클 탭에서 피클 앱 재선택 |
| 직접 거절한 전화에 반응하지 않음 | 규칙 탭에서 거절 통화 포함 옵션 ON |

---

## 11. 테스트 전략

총 117개 테스트 케이스가 JVM에서 실행되며, 계층마다 블랙박스와 화이트박스 관점을 분리했습니다.

| 계층 | 블랙박스 (명세 기반) | 화이트박스 (분기, 내부 구현) |
|---|---|---|
| core:domain | `BlackBoxSpecificationTest` 요구사항 시나리오 | `DomainBranchWhiteBoxTest`, Rule별 단위 테스트 |
| core:data | `RepositoryImplTest` | `PickleDatabaseDaoWhiteBoxTest`, `WorkerAndContactWhiteBoxTest` |
| feature:call-pipeline | `CallPipelineBlackBoxTransitionTest` 통화 상태 전이 | `PipelineInternalsWhiteBoxTest`, `SmsSentReceiverErrorMappingTest` |
| feature:ui | `ComposeBlackBoxUiTest` (Robolectric Compose) | ViewModel 단위 테스트 |
| app | | `PrivacyAndManifestWhiteBoxAuditTest` 개인정보 불변식 |

```bash
# 전체 단위 테스트
./gradlew :core:domain:test testDebugUnitTest

# Kover 통합 커버리지 리포트 (HTML)
./gradlew koverHtmlReport
# build/reports/kover/html/index.html
```

Kover 집계에서는 Hilt, Room이 생성한 코드(`*_Factory`, `*_Impl`, `Hilt_*`, `ComposableSingletons` 등)를 제외해 직접 작성한 코드만 측정합니다.

---

## 12. CI/CD

`.github/workflows/build-apk.yml`이 main 푸시, `v*` 태그, PR, 수동 실행 시 동작합니다.

```mermaid
flowchart LR
    T["push main / tag v* / PR"] --> A["JDK 21 + Gradle 캐시"]
    A --> B["단위 테스트<br/>assembleDebug"]
    B --> C["병합 Manifest 개인정보 감사"]
    C --> D["Workflow Artifact 업로드<br/>(30일 보관)"]
    D --> E{"PR인가?"}
    E -- 예 --> F["종료"]
    E -- 아니오 --> G{"v* 태그?"}
    G -- 예 --> H["Release v* 생성"]
    G -- 아니오 --> I["latest-debug<br/>Pre-release 갱신"]
```

병합 Manifest 감사 항목

| 검사 | 실패 조건 |
|---|---|
| 금지 권한 | `INTERNET` 또는 `QUERY_ALL_PACKAGES` 존재 |
| 백업 | `android:allowBackup`이 false가 아님 |
| 핸드오프 Activity | `PickleHandoffActivity` 누락 또는 `exported`가 false가 아님 |

릴리스 태그 배포

```bash
git tag v1.0.0
git push origin v1.0.0
```

---

## 13. 프로젝트 구조

```text
pickle-callback/
├── app/                                  # Application, MainActivity, Hilt 진입점, Manifest
├── core/
│   ├── model/                            # 순수 Kotlin 도메인 모델 (CallbackLog, AppSettings, SkipReason ...)
│   ├── domain/                           # 순수 Kotlin 비즈니스 로직
│   │   ├── usecase/                      # HandleMissedCallUseCase, BuildPicklePromptUseCase
│   │   ├── rules/                        # PhoneNormalizer, PhoneMasker, PhoneHasher, ScheduleEvaluator, SmsLengthChecker
│   │   ├── port/                         # SmsSender, ContactLookup, TimeProvider, LocalSaltProvider ...
│   │   ├── repository/                   # Repository 인터페이스
│   │   └── handoff/                      # CallbackHandoffStrategy
│   └── data/                             # Room, DataStore, WorkManager, ContactsContract 구현
├── feature/
│   ├── call-pipeline/                    # CallStateReceiver, CallLogVerifier, AutoSmsSender, 알림, PickleHandoffActivity
│   └── ui/                               # Compose 화면 (home, message, rules), ViewModel, 테마
├── docker/                               # Dockerfile (sdk-base, emulator 멀티 스테이지), 에뮬레이터 엔트리포인트
├── scripts/emu.ps1                       # 빌드, 설치, 부재중 시뮬레이션 헬퍼
├── docs/DESIGN.md                        # 상세 설계 문서
├── gradle/libs.versions.toml             # Version Catalog
├── docker-compose.yml
└── .github/workflows/build-apk.yml
```

상세 설계 배경은 [docs/DESIGN.md](docs/DESIGN.md)를 참고합니다.

---

## 14. 한계와 확장 계획

| 항목 | 현재 | 계획 |
|---|---|---|
| 피클 연동 | 공개 API가 없어 붙여넣기 단계에 사용자 탭 1회 필요 | API 공개 시 `CallbackHandoffStrategy` 구현체를 `PickleApiHandoff`로 교체해 완전 자동화 |
| 플랫폼 | Android 전용 | iOS는 부재중 감지와 자동 SMS 발송이 OS 수준에서 차단되어 지원 불가 |
| 번호 범위 | 국내 010 휴대폰 번호만 발송 | 국제 번호 정책 옵션화 검토 |
| 문자 길이 | 70자 초과 시 분할 경고만 표시 | 장문(LMS) 발송 옵션 검토 |
| 배포 | Debug APK 사이드로드 | 서명된 Release 빌드와 R8 최적화 적용 |
