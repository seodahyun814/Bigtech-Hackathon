# 02. 기술 명세서

> 기준: 2026-12-07 · 대상 브랜치 `android-agent` · 앱 프로젝트 `android/` · 서버 `backend/`

## 1. 전체 구조

```mermaid
flowchart TB
    subgraph Phone["안드로이드 폰 (com.reportfit.agent)"]
        UI["앱 화면 (Jetpack Compose)<br/>홈·동의·안내·검토·결과"]
        VT["VoiceTrigger<br/>SpeechRecognizer ko-KR<br/>+ 키워드 규칙"]
        AS["CollectorService<br/>(AccessibilityService)"]
        OV["플로팅 버튼·진행 표시<br/>(접근성 오버레이)"]
        SC["CollectionScript<br/>정해진 규칙의 상태 머신"]
        ST["CaseStore<br/>앱 전용 저장소<br/>캡처·텍스트·해시"]
        IN["가져오기<br/>카톡 .txt 공유 · 사진 선택기"]
        NET["ApiClient (OkHttp)"]
    end
    subgraph Server["리포트핏 서버 (FastAPI, 기존)"]
        EX["🆕 POST /api/evidence/extract"]
        AN["POST /api/analyze (기존)"]
        WEB["/result 웹 화면 (기존)"]
        LLM["Claude API<br/>claude-opus-5-5"]
    end
    UI --> VT --> UI
    UI --> AS
    AS --> OV --> SC
    SC --> AS
    SC --> ST
    IN --> ST
    ST --> NET --> EX --> LLM
    EX -->|"사건 초안"| NET
    NET --> AN
    AN --> UI
    UI -. WebView .-> WEB
```

**원칙 3가지**

1. **AI는 폰을 조작하지 않는다.** 폰의 수집 동작은 `CollectionScript`에 미리 정해진 규칙뿐이다. Claude는 서버에서 수집이 끝난 자료를 읽기만 한다 ([ADR-002](#adr-002-ai는-화면을-조작하지-않는다)).
2. **글자가 먼저, 이미지는 증거.** 접근성 트리에서 읽은 텍스트가 분석의 1차 자료이고, 캡처 이미지는 증거 보관과 텍스트가 없을 때(갤러리 경로)의 보조 자료다.
3. **기존 서버를 그대로 쓴다.** 새 엔드포인트는 "수집 자료 → 기존 `AnalyzeRequest` 초안" 변환 하나만 추가한다.

## 2. 사용자 흐름과 화면

```mermaid
stateDiagram-v2
    [*] --> Home
    Home --> Listening: 마이크 버튼 / 빠른 설정 타일
    Listening --> Home: 인식 실패 (버튼으로 계속 가능)
    Listening --> Consent: 사기 의도 감지, 권한 없음
    Listening --> Guide: 사기 의도 감지, 권한 있음
    Consent --> SystemSettings: 동의
    Consent --> Gallery: 거부 → 대체 경로
    SystemSettings --> Guide: 권한 켜짐 확인
    Guide --> Collecting: 채팅방에서 [여기서부터 모으기]
    Collecting --> Guide: 완료 또는 멈춤
    Guide --> Review: [다 모았어요]
    Gallery --> Review
    Review --> Uploading: [분석 보내기]
    Uploading --> Result
    Result --> [*]
```

| 화면 | 주요 요소 | 비고 |
|---|---|---|
| Home | 큰 마이크 버튼, "버튼으로 시작" 보조 버튼, 지난 사건 목록 | |
| Consent | 접근성 권한 **전용** 고지 + [동의하고 설정 열기] / [동의 안 함] | 문구는 [03 문서 §3](03-policy-privacy.md#3-앱-내-고지-문구-초안) |
| Guide | "거래한 채팅방을 열어 주세요" + 지원 앱 바로 열기 버튼 + 수집된 항목 수 | |
| Collecting (오버레이) | 진행("캡처 12장 · 메시지 84개"), [멈추기] | 다른 앱 위에 표시 |
| Review | 캡처 썸네일 그리드, 항목별 제외 토글, 마스킹 미리보기, [분석 보내기] | |
| Result | 웹 `/result` 를 WebView로 표시 + [증거 묶음 저장] | sessionStorage 주입 방식은 §5.4 |

## 3. 컴포넌트 명세

### 3.1 VoiceTrigger — 음성 시작

- `android.speech.SpeechRecognizer` + `RecognizerIntent.EXTRA_LANGUAGE = "ko-KR"`, `EXTRA_PARTIAL_RESULTS = true`.
- **의도 판별은 폰 안의 키워드 규칙**으로 한다(LLM 아님): `사기|속았|돈만 받고|잠수|연락이 안|입금했는데` 중 하나가 있으면 "사기 신고" 의도로 본다.
- 인식된 문장은 사건 메모(`voice_note`)로 저장해 서버 `description` 초안에 넣는다.
- 음성 인식 서비스가 없는 기기(`SpeechRecognizer.isRecognitionAvailable() == false`)는 버튼 흐름으로 바로 넘어간다.
- 상시 대기(호출어)는 하지 않는다. 진입점은 앱 버튼, 앱 바로가기(shortcut), 빠른 설정 타일(`TileService`)이다.

### 3.2 CollectorService — 접근성 서비스

`res/xml/collector_service.xml` (초안):

```xml
<accessibility-service
    android:description="@string/collector_service_description"
    android:accessibilityEventTypes="typeWindowStateChanged|typeWindowContentChanged|typeViewScrolled"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagReportViewIds|flagRetrieveInteractiveWindows"
    android:canRetrieveWindowContent="true"
    android:canTakeScreenshot="true"
    android:canPerformGestures="true"
    android:packageNames="com.towneers.www,com.kakao.talk"
    android:notificationTimeout="100" />
```

- `packageNames` 로 **지원 앱에서만** 이벤트를 받는다. 다른 앱(은행, 메신저 전체)의 화면은 읽지 않는다. 패키지 이름은 개발 시 실제 기기에서 다시 확인한다(❓).
- `isAccessibilityTool` 은 선언하지 않는다(장애인 보조가 주목적이 아니므로). 그래서 앱 안 전용 고지·동의가 필수다.
- 서비스는 **사용자가 [여기서부터 모으기]를 눌렀을 때만** `CollectionScript` 를 시작한다. 그 전에는 현재 창이 지원 앱인지 확인해 버튼을 보여 주는 일만 한다.
- 플로팅 버튼과 진행 표시는 `WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY` 로 띄운다. 별도 "다른 앱 위에 표시" 권한이 필요 없다.

### 3.3 CollectionScript — 수집 상태 머신

정해진 규칙만 실행하는 결정적(deterministic) 스크립트다. 화면 내용에 따라 *무엇을 할지* 새로 계획하지 않는다.

```mermaid
stateDiagram-v2
    [*] --> Read
    Read --> Capture: 보이는 메시지 노드 저장
    Capture --> ScrollUp: 화면 캡처 (직전 캡처 후 1초 이상)
    ScrollUp --> WaitStable: 위로 스크롤 (실패 시 스와이프 제스처)
    WaitStable --> Read: 내용 변화 멈춤 (최대 1.5초)
    WaitStable --> Done: 새 메시지 없음 = 맨 위 도달
    Read --> Done: 최대 장수, 사용자 멈춤, 지원 앱 이탈
    Done --> [*]
```

| 규칙 | 값 |
|---|---|
| 종료 조건 | 스크롤 후 새 메시지 0개 2회 연속, 캡처 40장, 사용자 [멈추기], 현재 창이 지원 앱이 아님 |
| 캡처 간격 | 최소 1초 (시스템이 더 짧은 요청을 `ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT` 로 거절) |
| 단일 화면 수집 | Read → Capture 한 번만 실행 (송금 화면, 게시글, 프로필) |
| 중복 제거 | 스크롤 사이에 겹치는 메시지는 `(보낸 쪽, 텍스트, 시간 표시, 화면 순서)` 로 합친다 |

**앱별 해석기 (`AppProfile`)** — 지원 앱마다 하나씩 둔다.

- 말풍선 판별: 텍스트 노드의 가로 위치로 보낸 쪽을 정한다(화면 왼쪽 = 상대, 오른쪽 = 나). 시간·날짜 구분선 노드를 따로 표시한다.
- 상대 이름, 거래 상품명(채팅방 상단)을 읽는다.
- 앱이 업데이트돼 구조가 바뀌면 해석기만 고친다. 해석에 실패해도 **캡처 이미지는 계속 모은다**(서버가 이미지로 대신 읽음).

### 3.4 화면 캡처

- `AccessibilityService.takeScreenshot(Display.DEFAULT_DISPLAY, executor, callback)` (API 30+).
- `HardwareBuffer` → `Bitmap` → 긴 변 1600px 이하로 줄인 JPEG(품질 85)로 저장한다. 원본 크기 PNG는 증거 묶음용으로 따로 둘지 ❓(용량 vs 증거력).
- 저장 직후 **SHA-256** 을 계산해 목록에 적는다.
- 보안 화면(은행 앱 등)은 캡처가 거절되거나 검은 화면이 나올 수 있다. 그때는 텍스트만 저장하고 항목에 `capture_blocked=true` 를 표시한 뒤, 사용자에게 "이 화면은 앱이 직접 캡처할 수 없어요. 이체확인증을 저장해서 사진으로 추가해 주세요"라고 안내한다.

### 3.5 가져오기 (대체 경로)

| 경로 | 구현 | 권한 |
|---|---|---|
| 카카오톡 내보내기 .txt | `ACTION_SEND` (text/plain) 인텐트 필터 + `ACTION_OPEN_DOCUMENT` 파일 선택 | 없음 |
| 갤러리 캡처 | `PickMultipleVisualMedia` (사진 선택기) | 없음 (저장소 권한 불필요) |
| 다른 앱에서 이미지 공유 | `ACTION_SEND_MULTIPLE` (image/*) | 없음 |

카카오톡 내보내기 파일 형식은 기기·버전에 따라 다르므로, 서버에서 줄 단위 정규식으로 `날짜 / 보낸 사람 / 내용` 을 나누고 실패한 줄은 원문 그대로 둔다.

### 3.6 CaseStore — 폰 안 저장

```
filesDir/cases/{case_id}/
├── manifest.json          # 아래 데이터 모델
├── captures/0001.jpg …    # 캡처 이미지
└── imports/kakao.txt      # 가져온 파일
```

- 앱 전용 저장소(`Context.filesDir`)만 쓴다. 다른 앱이 읽을 수 없다.
- 사건별 [삭제]는 폴더를 통째로 지운다. 앱 삭제 시 함께 지워진다.
- 증거 묶음(F11)은 위 폴더를 ZIP으로 만들어 `FileProvider` 로 공유한다.

### 3.7 ApiClient

- OkHttp + kotlinx.serialization. 기본 주소는 `BuildConfig.API_BASE_URL` (에뮬레이터 `http://10.0.2.2:8000`).
- 디버그 빌드만 평문 HTTP 허용(`usesCleartextTraffic`), 시연·배포는 HTTPS 주소를 쓴다.
- 업로드 타임아웃 90초, 실패 시 1회 재시도 후 "기본 분석으로 진행" 선택지를 보여 준다.

## 4. 데이터 모델

`manifest.json` (폰 저장 + 서버 전송 공통):

```json
{
  "schema_version": 1,
  "case_id": "c_20261207_0915_ab12",
  "created_at": "2026-12-07T09:15:02+09:00",
  "voice_note": "당근에서 아이패드 사려고 45만원 보냈는데 판매자가 잠수탔어",
  "fraud_type": "used_goods",
  "items": [
    {
      "id": "i1",
      "kind": "chat_scroll",
      "source_app": "com.towneers.www",
      "source_label": "당근",
      "captured_at": "2026-12-07T09:16:40+09:00",
      "images": [
        { "file": "captures/0001.jpg", "sha256": "9f2c…", "capture_blocked": false }
      ],
      "chat": {
        "title": "아이패드 미니 6 팝니다",
        "counterpart": "판매왕123",
        "messages": [
          { "side": "other", "text": "안전결제는 안 돼요. 계좌로 보내주세요", "time_label": "오후 3:12", "date_label": "2026년 12월 5일" },
          { "side": "me", "text": "네 보냈습니다", "time_label": "오후 3:20", "date_label": "2026년 12월 5일" }
        ]
      },
      "excluded": false
    },
    { "id": "i2", "kind": "single_screen", "source_app": "com.kakao.talk", "images": [], "screen_text": ["…"], "excluded": false },
    { "id": "i3", "kind": "gallery_image", "images": [ { "file": "captures/0013.jpg", "sha256": "…" } ], "excluded": false },
    { "id": "i4", "kind": "kakao_export", "file": "imports/kakao.txt", "sha256": "…", "excluded": false }
  ]
}
```

| 필드 | 설명 |
|---|---|
| `kind` | `chat_scroll` 자동 수집 · `single_screen` 단일 화면 · `gallery_image` 갤러리 · `kakao_export` 카톡 파일 |
| `side` | `me` / `other` / `unknown` (해석 실패) |
| `excluded` | 검토 화면에서 사용자가 뺀 항목. **서버로 보내지 않는다** |
| `sha256` | 저장 직후 계산한 파일 해시. 증거 묶음 목록에 그대로 실린다 |

## 5. 서버 API

### 5.1 🆕 `POST /api/evidence/extract`

> ✅ 구현됨: `backend/api/evidence.py`, `backend/services/evidence.py`, `backend/schemas/evidence.py`, 테스트 `tests/test_evidence.py`. 실제 Claude로 이미지 1장 + 채팅 3줄 추출에 약 9초.

수집 자료를 기존 `AnalyzeRequest` 형식의 **초안**으로 바꾼다. 분석은 하지 않는다.

**요청** `multipart/form-data`

| 파트 | 형식 | 제한 |
|---|---|---|
| `manifest` | JSON 문자열 (§4, `excluded=true` 항목 제외) | 1MB |
| `files` | 캡처 JPEG·카톡 txt, 파일명은 manifest 의 `file` 값 | 최대 40개, 개당 2MB, 합계 30MB |

**응답** `200 application/json`

```json
{
  "draft": {
    "fraud_type": "used_goods",
    "description": "당근에서 아이패드 미니 6을 사기로 하고 450,000원을 계좌이체했으나 이후 판매자가 답하지 않음.",
    "incident_date": "2026-12-05",
    "amount": 450000,
    "counterparty_info": "당근 닉네임 판매왕123",
    "chat_history": "[상대] 안전결제는 안 돼요. 계좌로 보내주세요 (오후 3:12)\n[나] 네 보냈습니다 (오후 3:20)",
    "platform": "당근"
  },
  "evidence": [
    { "item_id": "i1", "label": "판매자 채팅 (당근)", "why": "안전결제 거부·계좌이체 요구가 담김" }
  ],
  "field_sources": { "amount": "i1", "incident_date": "i1" },
  "warnings": ["송금 화면 캡처가 없어요. 이체확인증을 추가하면 좋아요."],
  "extraction_mode": "llm"
}
```

**서버 처리 순서**

1. manifest 검증(Pydantic), 파일 해시 재계산 → manifest 와 다르면 `warnings` 에 기록.
2. **`chat_history` 는 규칙으로 만든다**: 수집된 메시지 노드와 카톡 txt를 시간순으로 이어 붙인다(LLM이 대화를 지어내지 않게).
3. Claude 호출(기존 `services/llm.py` 의 `parse_structured`, `claude-opus-5-5` + Pydantic 구조화 출력): 텍스트 + **텍스트가 없는 이미지만**(최대 20장) 이미지 블록으로 보내 `description`, `amount`, `incident_date`, `counterparty_info`, `platform`, 증거 설명, **이미지 속 대화 받아쓰기**(`[상대]`/`[나]`)를 받는다. 받아쓴 내용은 `=== 이미지에서 읽은 내용 (항목 파일) ===` 머리글을 붙여 `chat_history` 뒤에 더한다.
4. **검증**: LLM이 낸 금액·날짜·계좌는 수집 텍스트(또는 이미지에서 읽은 문장)에 실제로 있는지 확인하고, 없으면 버린다(기존 `merge_extracted` 원칙과 동일).
5. LLM이 없거나 실패하면 규칙 기반(`services/extractor.py`)으로 같은 형식의 초안을 만들고 `extraction_mode: "rule_based"` 로 응답한다.

**오류**: `413` 파일 한도 초과 · `422` manifest 형식 오류 · `502` 아님(LLM 실패는 규칙 기반으로 대체해 200).

> Claude 이미지 입력의 장수·크기 한도는 구현할 때 공식 문서로 다시 확인하고, 넘으면 이미지를 나눠 여러 번 호출한다(❓ 비용 확인 필요).

### 5.2 `POST /api/analyze` (기존, 변경 없음)

앱은 5.1의 `draft` 를 사용자 확인 후 그대로 보낸다. 응답에는 `action_plan` 을 포함한 기존 결과가 온다.

### 5.3 개인정보 처리

- 서버는 요청 처리 후 업로드 파일을 디스크에 남기지 않는다(메모리에서 처리, 임시 파일은 응답 후 삭제).
- 로그에 채팅 내용·이미지·계좌번호를 남기지 않는다(현재 서버의 로그 정책 유지).

### 5.4 결과 화면 재사용

- WebView로 `{API_BASE_URL}/result` 를 연다. 웹 결과 화면은 `sessionStorage.fraud_case` 를 읽으므로, 페이지 로드 전에 `evaluateJavascript` 로 `{payload, result, analysis_mode:'API', platform}` 을 넣는다.
- 증거 묶음 저장 같은 앱 기능은 WebView 아래 고정 버튼으로 둔다.

## 6. 권한

| 권한 / 선언 | 용도 | 사용자에게 보이는 것 |
|---|---|---|
| `BIND_ACCESSIBILITY_SERVICE` (서비스 선언) | 지원 앱 화면 읽기·스크롤·캡처 | 시스템 설정에서 직접 켬 + 앱 안 전용 고지 |
| `RECORD_AUDIO` | 음성 시작 | 런타임 권한 요청 |
| `INTERNET` | 서버 업로드 | 없음 |
| `BIND_QUICK_SETTINGS_TILE` (서비스 선언) | 빠른 설정 타일 | 사용자가 타일 추가 |
| ~~`SYSTEM_ALERT_WINDOW`~~ | 쓰지 않음 (접근성 오버레이로 대체) | |
| ~~`READ_MEDIA_IMAGES`~~ | 쓰지 않음 (사진 선택기로 대체) | |
| ~~포그라운드 서비스~~ | 쓰지 않음 (접근성 서비스는 시스템이 유지) | |

## 7. 프로젝트 구조

> ✅ 구현됨 (2026-12-07). 화면 디자인은 `ui/Theme.kt`(색·글꼴)·`ui/Components.kt`(버튼·카드)·`res/values/overlay.xml`(오버레이 색)에서 바꾼다.

```
android/app/src/main/java/com/reportfit/agent/
├── MainActivity.kt          # 화면 전환, 공유·타일·오버레이에서 들어오는 길
├── ui/                      # Home(음성) · Consent · Guide · Review · Draft · Result(WebView) + AppState, Theme, Components
├── voice/                   # VoiceTrigger(SpeechRecognizer ko-KR), IntentRules(키워드), ReportTileService(빠른 설정)
├── collect/                 # CollectorService(접근성), Overlay, CollectionScript, ScreenReader, ChatParser(+ChatMerger, AppProfile)
├── importer/                # Importer: 카톡 txt·사진 선택기·[공유] 받기
├── store/                   # CaseStore(폴더·해시·ZIP·삭제), Manifest(모델), Masking
└── net/                     # ApiClient(OkHttp: extract, analyze)
android/app/src/main/res/xml/collector_service.xml   # 대상 앱: 당근·카카오톡
android/app/src/debug/res/xml/collector_service.xml  # 디버그 전용: + 테스트 채팅 앱
android/testchat/            # 개발·시연용 가짜 채팅 앱 (com.reportfit.testchat, 지어낸 대화)
backend/
├── api/evidence.py          # 🆕 /api/evidence/extract
├── schemas/evidence.py      # 🆕 manifest·응답 모델
└── services/evidence.py     # 🆕 chat_history 조립, Claude 추출, 검증
```

| 항목 | 버전 (빌드 확인됨) |
|---|---|
| Android Gradle Plugin | 8.11.1 |
| Gradle | 8.14.3 (wrapper) |
| Kotlin / Compose 컴파일러 | 2.2.20 |
| compileSdk / targetSdk / minSdk | 36 / 36 / 30 |
| Compose BOM | 2025.06.00 |
| JDK (Gradle 실행) | Temurin 21 |

## 8. 오류·예외 처리

| 상황 | 처리 |
|---|---|
| 접근성 권한 꺼짐 | Guide 진입 시 확인 → Consent 로 / 갤러리 경로 안내 |
| 지원하지 않는 앱에서 버튼 누름 | 버튼을 아예 띄우지 않음 (`packageNames` 제한) |
| 스크롤이 안 움직임 | 제스처로 1회 재시도 → 그래도 같으면 맨 위로 보고 종료 |
| 해석기 실패 (앱 구조 변경) | 텍스트 없이 이미지만 수집, 서버가 이미지로 읽음 |
| 캡처 차단 (보안 화면) | 텍스트만 저장, 사진 추가 안내 |
| 서버 실패 / 시간 초과 | 1회 재시도 → 규칙 기반 결과 또는 나중에 다시 보내기 (사건은 폰에 남음) |
| 음성 인식 불가 | 버튼 흐름으로 진행 |

## 9. 기술 결정 기록 (ADR)

### ADR-001 네이티브 Kotlin + Jetpack Compose

- **결정**: Flutter 대신 Kotlin 네이티브.
- **이유**: 핵심 기능(접근성 서비스, `takeScreenshot`, 오버레이, `SpeechRecognizer`, `TileService`)이 전부 안드로이드 고유 API다. Flutter로 하면 이 부분을 어차피 Kotlin으로 짜고 채널로 연결해야 하며, 접근성 서비스는 Flutter 엔진이 꺼져 있어도 돌아야 해서 구조가 복잡해진다. 화면은 5개뿐이고 결과 화면은 웹을 재사용한다.
- **대안**: Flutter + `flutter_accessibility_service` 류 플러그인. 팀이 Flutter에 훨씬 익숙하다면 재검토(❓).

### ADR-002 AI는 화면을 조작하지 않는다

- **결정**: 폰의 수집은 정해진 규칙의 상태 머신만 실행한다. LLM은 서버에서 수집 결과를 읽고 정리하는 데만 쓴다.
- **이유**: 구글 플레이 접근성 API 정책은 접근성 API로 *스스로 시작·계획·실행하는* 동작을 금지하고, 정해진 규칙("X가 일어나면 Y를 한다")의 자동화는 허용 범위로 둔다([03 문서](03-policy-privacy.md)). 또한 AI가 남의 앱을 마음대로 누르면 오작동(잘못된 송금 버튼 등) 위험이 있다.
- **결과**: "AI 비서가 폰을 대신 조작" 대신 **"사용자가 시작한, 정해진 순서의 수집 + AI 정리"** 로 소개한다.

### ADR-003 수집 경로 3중화

- **결정**: ① 접근성 자동 수집 ② 카카오톡 내보내기 파일 ③ 갤러리 캡처를 같은 manifest 로 합친다.
- **이유**: 앱 구조 변경, 보안 화면, 권한 거부, 시연 기기 문제 중 하나로 시연이 멈추지 않게 한다.

### ADR-004 API 키는 서버에만

- **결정**: 앱은 리포트핏 서버만 호출하고 Claude는 서버가 호출한다.
- **이유**: 앱에 넣은 키는 APK에서 쉽게 꺼낼 수 있다. 기존 서버의 검증·대체 로직도 그대로 재사용된다.

### ADR-005 증거 무결성

- **결정**: 캡처 저장 직후 SHA-256과 수집 시각·앱 이름을 기록하고, 증거 묶음에 목록으로 넣는다.
- **이유**: 정리본만으로는 증거력이 약하다. 원본과 "언제, 어느 앱에서, 수정되지 않았는지"를 함께 낼 수 있어야 한다. (법적 증거 능력을 보장한다는 뜻은 아니다. 수사기관 안내에 따라 원본 기기 제출이 필요할 수 있음을 앱에서도 알린다.)

## 10. 남은 질문 (❓)

1. 당근·카카오톡의 실제 패키지 이름과 채팅 화면 노드 구조 — 개발 첫날 실제 기기에서 `uiautomator dump` 로 확인.
2. 증거용 원본 PNG를 따로 보관할지 (용량 vs 증거력).
3. Claude 이미지 입력 한도와 사건당 예상 비용 — 서버 구현 전에 공식 문서·토큰 계산으로 확인.
4. 시연 서버 주소(HTTPS) — 로컬 PC + 같은 와이파이 / 클라우드 배포 중 선택.
