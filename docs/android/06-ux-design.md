# 06. 안드로이드 UX·화면 설계

> 대상: 디자이너·안드로이드 개발자·발표자. 앱의 화면 흐름, 화면마다 하는 일, 디자인 토큰, 공통 컴포넌트, 그림 자료를 정리했습니다.
> 화면 캡처는 에뮬레이터(Pixel, 1080×2400)에서 **가짜 거래 데이터**로 찍었습니다.

## 1. 설계 원칙

| 원칙 | 앱에서 지킨 방법 |
|---|---|
| **한 화면에 한 가지 일** | 예전 '모으기 안내' 한 화면을 ① 방법 고르기 ② 채팅방 안내 ③ 카톡 파일 안내 세 화면으로 나눴습니다. 화면 아래 버튼은 많아야 2개입니다. |
| **지금 어디쯤인지 늘 보이게** | 위쪽 막대에 4단계(모으기 → 확인 → 정리 → 결과)와 `1/4 모으기` 같은 글자를 함께 둡니다. |
| **글보다 그림 먼저** | 방법 고르기·안내·빈 화면·기다림 화면에 그림을 넣고, 설명은 한두 줄로 줄였습니다. |
| **자세한 내용은 눌러야 보이게** | 자료 내용은 아래에서 올라오는 시트, 초안 항목 고치기는 대화상자로 엽니다. 처음 화면에는 요약만 있습니다. |
| **기다리는 동안 무슨 일인지 알려 주기** | 서버 작업(최대 1분) 동안 전체 화면 기다림 화면이 지금 하는 일을 3.5초마다 바꿔 보여 줍니다. 그동안 뒤로 가기는 막습니다. |
| **누구나 누를 수 있게** | 버튼 높이 56dp 이상, 누르는 영역 48dp 이상, 본문 17sp를 지킵니다. 흰 글씨 버튼은 진한 청록(#1A8F81)이라 명도 대비가 4.5:1 이상입니다. |
| **개인정보는 화면에서도 가리기** | 계좌·전화번호는 화면에 보일 때 `000-••••-••00`처럼 가립니다(서버로 보내는 원문은 바꾸지 않음). |

## 2. 화면 흐름

```mermaid
flowchart LR
    H["첫 화면<br/>🎤 말 또는 ⌨ 글로 시작"] --> M["1 모으기<br/>방법 고르기"]
    M -->|채팅방에서 바로| CN{"접근성<br/>켜짐/동의?"}
    CN -->|아니오| CS["접근성 고지·동의"] --> CG
    CN -->|예| CG["채팅방 안내<br/>(설정 → 앱 열기)"]
    M -->|카톡 대화 파일| KG["카톡 파일 안내"]
    M -->|사진·캡처| PP["사진 고르기<br/>(시스템 화면)"]
    CG -. 오버레이로 수집 .-> M
    KG --> M
    PP --> M
    M -->|자료 1개 이상| RV["2 확인<br/>자료 켜기/끄기"]
    RV -->|분석 보내기| B1(("기다림")) --> DR["3 정리<br/>초안 요약·고치기"]
    DR -. 상대방 조회 .-> LK["사기 이력 조회 시트<br/>(경찰청·더치트 직접 조회 후 결과 기록)"] -.-> DR
    DR -->|이대로 분석하기| B2(("기다림")) --> RS["4 결과<br/>웹 결과"]
    RS -->|경찰 제출용 문서 만들기| PDF["PDF 한 부 저장·공유"] --> NX["다음에 할 일 시트<br/>ECRM 신고 · zip 저장"]
```

뒤로 가기: 동의·채팅방 안내·카톡 안내·확인 → 방법 고르기, 방법 고르기 → 첫 화면, 정리 → 확인. 결과 화면은 앱 위쪽의 ‹ 버튼으로 정리 화면에 돌아갑니다.

## 3. 화면별 설명

| 화면 | 하는 일 | 주 버튼 |
|---|---|---|
| <img src="design/screens/01-home.png" width="180"> | **첫 화면.** 큰 마이크 버튼 하나. “중고거래 사기 당했어요”처럼 말하거나, 말하기 어려운 곳에서는 [글로 적어서 시작하기] 시트에 적으면 시작합니다(예시 문장 칩 3개, 음성과 같은 판단 규칙). 하던 일이 있으면 아래에 이어서 하기 카드가 보입니다. | 마이크 / 글로 적어서 시작하기 / 말 없이 버튼으로 시작하기 |
| <img src="design/screens/02-method.png" width="180"> | **1 모으기: 방법 고르기.** 그림 카드 3개 중 하나만 고르면 됩니다. 모은 자료 수가 아래 버튼에 표시됩니다. | 모은 자료 확인하기 · N개 |
| <img src="design/screens/03-chat-guide.png" width="180"> | **채팅방 안내.** 접근성이 꺼져 있으면 켜는 3단계와 ‘제한된 설정’ 도움말(접어 둠)을 보여 줍니다. 켜져 있으면 당근·카카오톡을 여는 버튼으로 바뀝니다. | 설정 열기 / 당근 열기 |
| <img src="design/screens/04-kakao-guide.png" width="180"> | **카톡 파일 안내.** 카카오톡 ‘대화 내용 내보내기’ 4단계. 공유로 바로 보내는 지름길도 한 줄로 알려 줍니다. | 대화 파일 고르기 |
| <img src="design/screens/05-review.png" width="180"> | **2 확인.** 모은 자료를 한 줄씩 보여 주고 스위치로 뺄 수 있습니다. 켜 둔 것만 서버로 간다는 안내가 버튼 아래에 있습니다. | 분석 보내기 · N개 |
| <img src="design/screens/06-review-sheet.png" width="180"> | **자료 내용 시트.** 줄을 누르면 아래에서 올라옵니다. 계좌·전화번호는 가려서 보여 줍니다. | (아래로 내려 닫기) |
| <img src="design/screens/07-busy.png" width="180"> | **기다림.** 그림, 제목, 지금 하는 일(바뀜), 진행 막대, “최대 1분” 안내. | 없음 |
| <img src="design/screens/08-draft.png" width="180"> | **3 정리.** AI가 만든 초안을 요약 카드로 보여 줍니다. 틀린 줄만 눌러 고칩니다. 빈 항목은 주황 글씨로 “비어 있어요 · 눌러서 입력”. [상대방 사기 이력 조회] 줄에서 조회 시트를 엽니다. | 이대로 분석하기 |
| <img src="design/screens/09-result.png" width="180"> | **4 결과.** 기존 웹 결과 화면을 앱 안에서 보여 줍니다. 앱 안에서는 웹의 머리말·단계 표시를 숨겨 겹치지 않게 했습니다. [경찰 제출용 문서 만들기]를 누르면 PDF 한 부를 만들어 공유 창을 열고, 돌아오면 ‘다음에 할 일’ 시트가 보입니다. | 경찰 제출용 문서 만들기 / 지우기 |

**상대방 사기 이력 조회 시트.** 대화·상대방 정보에서 찾은 전화·계좌번호를 미리 채웁니다. ① 경찰청 ‘사이버사기 피해 신고 이력 조회’, ② 더치트 웹 검색 버튼은 번호를 복사하고 그 사이트를 브라우저로 엽니다. 사용자가 본 결과를 [신고 있음 / 결과 없음]으로 고르고 [조회 결과를 신고 문서에 넣기]를 누르면 PDF 4장에 들어갑니다. 유료인 더치트 API는 쓰지 않고, 사이트를 대신 긁어 오지도 않으며, 번호를 리포트핏 서버로 보내지 않습니다.

**경찰 제출용 문서(PDF).** 폰 안에서 `PdfDocument`로 만듭니다(`report/PoliceReportPdf.kt`, 서버로 다시 보내지 않음). 차례: 1 사건 개요 → 2 피해 내용(진술서 초안) → 3 의심 정황 → 4 상대방 사기 이력 조회 → 5 증거 목록(SHA-256, zip 의 hashes.txt 와 같음) → 6 대화 기록 → 7 캡처 화면 → 8 더 챙길 자료 → 9 다음에 할 일. 경찰에 내는 문서라 상대방 계좌·연락처를 가리지 않으며, 시트에 그 주의 문구를 둡니다.

**다음에 할 일 시트.** 서버 `action_plan.next_actions`(사건별 안내)를 시점 칩(지금 바로·오늘 안에·신고 후)과 번호로 보여 줍니다. 없으면 기본 3단계(경찰 신고·은행 지급정지·플랫폼 신고). 버튼: 경찰에 온라인 신고하기(ECRM) / 문서 다시 저장·공유 / 원본 증거 묶음(zip) 저장.

접근성 고지·동의 화면은 처음 한 번만 나옵니다. 그림 1장, 제목, 6줄 고지(보는 것·모으는 것·폰에만 저장·AI는 서버에서만·자동 전송 없음·언제든 삭제), 같은 크기의 버튼 2개(동의하고 설정 열기 / 동의 안 함 · 파일이나 사진으로 올릴게요)로 되어 있습니다. 문구 원문은 [정책·개인정보 체크리스트](03-policy-privacy.md)를 따릅니다.

## 4. 디자인 토큰

코드 위치: `android/app/src/main/java/com/reportfit/agent/ui/Theme.kt` (`Brand`, `Space`, `Radius`). 웹 리포트핏과 같은 색을 씁니다.

| 이름 | 값 | 쓰는 곳 |
|---|---|---|
| Teal | `#27B6A4` | 진행 막대, 그림 강조 |
| Teal600 | `#1A8F81` | 주 버튼 배경, 링크 글씨 (흰 글씨 대비 확보) |
| Teal50 | `#E7F7F4` | 아이콘 배경 원, 배지 |
| Navy | `#142B46` | 제목·본문 진한 글씨, 오버레이 배경 |
| Text2 / Text3 | `#475A70` / `#6B7C90` | 설명 글씨 / 보조 글씨 |
| Bg / Surface | `#F4F7FA` / `#FFFFFF` | 화면 배경 / 카드 |
| Line / LineStrong | `#E3E8EF` / `#CDD6E1` | 테두리 / 비활성 막대 |
| Amber | `#F2A65A` | 그림 포인트 |
| Warn·WarnBg | `#94600F` · `#FFF1DC` | 주의 띠 |
| Bad·BadBg | `#B3392A` · `#FCE9E6` | 오류 띠 |
| Ok·OkBg | `#1F7A4D` · `#E4F4EA` | 완료 띠 |

- 글자: 제목 26sp 굵게, 본문 17sp, 버튼 17sp 반굵게, 보조 15sp.
- 간격(4dp 단위): xs 4 · s 8 · m 12 · l 16 · xl 24 · xxl 32. 화면 좌우 여백 24dp.
- 모서리: 버튼 16dp, 카드 20dp.
- 수집 오버레이(다른 앱 위에 뜨는 막대) 색은 `res/values/overlay.xml`에 따로 있습니다(네이비 배경 + 청록 버튼).

## 5. 공통 컴포넌트

코드 위치: `ui/Components.kt`. 새 화면은 아래 조합으로 만듭니다.

| 컴포넌트 | 역할 |
|---|---|
| `Screen(step, onBack, bottom) { … }` | 모든 화면의 뼈대. 위쪽 막대(뒤로 + 단계) · 스크롤되는 본문 · 아래 버튼 영역 |
| `StepBar(step)` | 4단계 진행 막대와 `n/4 이름` |
| `Illustration`, `Title`, `Lead` | 그림 · 큰 제목 · 한두 줄 설명 |
| `PrimaryButton`, `SecondaryButton`, `LinkButton` | 주 버튼(56dp) · 보조 버튼 · 글자 버튼 |
| `ChoiceTile(illus, title, desc, badge)` | 그림이 있는 선택 카드 (방법 고르기) |
| `StepRow(number, title, desc, illus)` | 번호가 붙은 안내 단계 |
| `InfoRow(icon, text)` | 아이콘 + 한 줄 고지 |
| `SummaryRow(icon, label, value)` | 초안 요약 한 줄. 누르면 고치기 |
| `Banner(text, kind)` | 완료·주의·안내·오류 띠 (`BannerKind`) |
| `MicButton` | 듣는 동안 숨 쉬듯 커지는 큰 마이크 버튼 |
| `BusyScreen(illus, title, steps, footer)` | 전체 화면 기다림 |
| `EmptyState(illus, title, desc)` | 자료가 없을 때 |

## 6. 그림·아이콘 자료

- **하나의 원본에서 두 가지를 만듭니다.** `android/design/make_assets.py`를 실행하면
  - 앱용 VectorDrawable → `android/app/src/main/res/drawable/ic_*.xml`, `illus_*.xml`
  - Figma용 SVG → `docs/android/design/assets/*.svg`
  가 같은 모양으로 생성됩니다. 그림을 고치려면 이 파일의 `ICONS`/`ILLUS`만 고치고 다시 실행하세요.

  ```
  python android/design/make_assets.py
  ```

- 아이콘 25개(24×24, 선 굵기 2, 색은 코드에서 입힘): mic, back, chevron_right, check, close, edit, lock, no_send, sparkle, device, trash, share, chat, file, image, warning, eye, shield, money, calendar, store, person, text, plus, settings
- 그림 12개: 큰 장면 240×180(hero, consent, settings, working, empty, done), 선택 카드 96×96(tile_chat/file/photo), 안내 단계 160×120(step_open/button/scroll)

## 7. Figma 파일

Figma MCP로 만든 파일입니다. 코드(`Theme.kt`, `Components.kt`, SVG)가 원본이고, Figma는 그것을 편집 가능한 레이어로 옮긴 것입니다.

| 파일 | 내용 |
|---|---|
| [리포트핏 안드로이드 디자인](https://www.figma.com/design/nHCeiyk0BZhp8AmE0BeUHy) | **01 Foundations** 색·간격·모서리 변수(`ReportFit Tokens`, 변수마다 Compose 이름을 ANDROID 코드 문법으로 기록), 글자 스타일 6개(Noto Sans KR), UX 원칙<br>**02 Components & Assets** 아이콘 25개·그림 12개 컴포넌트, Button(Primary/Secondary/Disabled), StepBar(1~4), Banner(Warn/Ok/Info/Error), ChoiceTile, SummaryRow, ItemRow, StepRow, InfoRow, MicButton<br>**03 Screens** 첫 화면, 접근성 고지·동의, 방법 고르기, 채팅방 안내, 카톡 파일 안내, 확인, 정리, 기다림 (360×800, 모두 컴포넌트 인스턴스) |
| [화면 흐름 (FigJam)](https://www.figma.com/board/PaxbnD6jBXAyjZ9nakYkPL) | §2 흐름도와 같은 내용 |

- 결과 화면은 기존 웹 결과 화면을 앱 안 웹뷰로 보여 주므로 Figma에는 그리지 않았습니다.
- Figma에서 색이나 컴포넌트를 바꾸면 `Theme.kt`·`Components.kt`도 같이 고쳐야 합니다. 변수 이름(`color/brand/teal-600` ↔ `Brand.Teal600`)으로 짝을 찾으세요.
- 그림·아이콘을 새로 만들 때는 `make_assets.py`를 고친 뒤, 생성된 SVG를 Figma 02 페이지에 다시 올리면 됩니다.
