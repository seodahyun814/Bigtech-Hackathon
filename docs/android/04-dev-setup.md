# 04. 개발 환경 세팅 가이드

## 1. 이 PC에서 확인한 환경 (2026-12-07)

| 항목 | 상태 | 값 |
|---|---|---|
| Android Studio | ✅ 설치됨 | `C:\Program Files\Android\Android Studio` |
| Android SDK | ✅ | `%LOCALAPPDATA%\Android\Sdk` · platforms 34 / 36 / 36.1 · build-tools 35.0.0, 36.1.0 |
| SDK 라이선스 | ✅ 빌드에 필요한 것 수락됨 | `android-sdk-license` 있음 (`flutter doctor` 는 일부 미수락 경고, 이 프로젝트 빌드에는 영향 없음) |
| JDK | ⚠️ 주의 | 시스템 기본 Java는 **25** → Gradle 8.14가 실행되지 않음. **Temurin 21** (`C:\Users\jum47\jdks\temurin21\jdk-21.0.12.1+1`) 로 실행해야 함 |
| 에뮬레이터 | ✅ | AVD `Pixel_Flutter` (Android 16 / API 36, Google APIs x86_64) |
| 빌드 | ✅ | `android/` 빈 프로젝트 `assembleDebug` 성공, 에뮬레이터 설치·실행 확인 |
| 서버 연결 | ✅ | 에뮬레이터 → `http://10.0.2.2:8000/health` 응답 확인 |
| 저장소 경로 | ⚠️ 주의 | 경로에 한글(`해커톤`)이 있어 AGP가 빌드를 막음 → `android/gradle.properties` 에 `android.overridePathCheck=true` 로 해결 |

## 2. 빠른 확인 (이 PC)

PowerShell에서 저장소 루트 기준:

```powershell
$env:JAVA_HOME = "C:\Users\jum47\jdks\temurin21\jdk-21.0.12.1+1"
```

```powershell
cd android; .\gradlew.bat assembleDebug
```

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\emulator\emulator.exe" -avd Pixel_Flutter
```

```powershell
.\gradlew.bat installDebug; adb shell am start -n com.reportfit.agent/.MainActivity
```

화면에 "리포트핏 에이전트 · 백엔드: http://10.0.2.2:8000" 이 보이면 정상입니다.

서버는 기존과 같이 저장소 루트에서 실행합니다(에뮬레이터는 PC의 `localhost` 를 `10.0.2.2` 로 봅니다).

```powershell
.\.venv\Scripts\python -m uvicorn backend.main:app --port 8000
```

## 3. 처음 받는 팀원 설치 순서

1. **Android Studio** 최신 안정판 설치 → 처음 실행 마법사에서 SDK Platform 36, Build-Tools, Emulator, Platform-Tools 설치.
2. **SDK 라이선스 수락**: Android Studio의 SDK Manager에서 수락하거나 터미널에서 직접 실행합니다(라이선스 동의는 본인이 읽고 진행).
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\cmdline-tools\latest\bin\sdkmanager.bat" --licenses
   ```
3. **JDK 17 또는 21** 준비. Android Studio로 열면 내장 JDK를 쓰므로 따로 필요 없습니다. 터미널에서 `gradlew` 를 쓸 때만 `JAVA_HOME` 을 17~21로 지정하세요(25는 안 됨).
4. **에뮬레이터 만들기**: Device Manager → Pixel 계열 → API 34 이상(Google APIs 또는 Google Play 이미지). 음성 인식 테스트는 Google 앱이 있는 이미지가 필요합니다.
5. Android Studio에서 **`android/` 폴더를 프로젝트로 열기** (저장소 루트가 아님).
6. 저장소 경로에 한글·공백이 있으면 빌드 경고가 날 수 있습니다. 이미 `overridePathCheck` 로 막아 두었지만, 이상한 빌드 오류가 나면 영문 경로(예: `C:\dev\Bigtech-Hackathon`)로 클론해서 다시 시도하세요.

## 4. 실제 폰으로 테스트

1. 폰: 설정 → 휴대전화 정보 → 빌드 번호 7번 탭 → 개발자 옵션 → **USB 디버깅** 켜기.
2. USB 연결 후 `adb devices` 에 기기가 보이는지 확인.
3. 서버 주소: 폰은 `10.0.2.2` 를 쓸 수 없습니다. PC와 같은 와이파이에서 PC의 IP로 서버를 열고, 앱의 `API_BASE_URL` 을 그 주소로 바꿉니다.
   ```powershell
   .\.venv\Scripts\python -m uvicorn backend.main:app --host 0.0.0.0 --port 8000
   ```
   - Windows 방화벽이 8000 포트를 묻으면 **개인 네트워크만** 허용하세요.
   - 공용 와이파이(대회장)에서는 다른 사람도 접속할 수 있으니, 시연은 개인 핫스팟이나 HTTPS 배포 서버를 권장합니다.

## 5. 개발에 자주 쓰는 명령

| 목적 | 명령 |
|---|---|
| 대상 앱 화면 구조 보기 (해석기 만들 때) | `adb shell uiautomator dump /sdcard/ui.xml` → `adb pull /sdcard/ui.xml` |
| 패키지 이름 확인 | `adb shell pm list packages \| findstr -i "kakao towneers"` |
| 접근성 서비스 켜기 (**에뮬레이터·개발 기기 전용**) | `adb shell settings put secure enabled_accessibility_services com.reportfit.agent/.collect.CollectorService` 후 `adb shell settings put secure accessibility_enabled 1` |
| 두 앱 빌드·설치 | `.\gradlew.bat assembleDebug` 후 `adb install -r -g app\build\outputs\apk\debug\app-debug.apk`, `adb install -r testchat\build\outputs\apk\debug\testchat-debug.apk` |
| 실기기용 서버 주소로 빌드 | `.\gradlew.bat installDebug -PapiBaseUrl=http://192.168.0.10:8000` |
| 단위 테스트 (해석기·마스킹·키워드) | 아래 '문제 해결'의 영문 드라이브 방법으로 `.\gradlew.bat :app:testDebugUnitTest` |
| 앱 로그 | `adb logcat -s ReportFit` |
| 앱 데이터 초기화 | `adb shell pm clear com.reportfit.agent` |

> 접근성 서비스를 adb로 켜는 것은 개발 편의용입니다. 실제 사용자 흐름(고지 → 동의 → 설정)은 반드시 따로 테스트하세요.

## 6. 문제 해결

| 증상 | 원인 | 해결 |
|---|---|---|
| `What went wrong: 25.0.2` 같은 짧은 오류로 Gradle 실패 | JDK 25로 Gradle 실행 | `JAVA_HOME` 을 JDK 21로 지정 |
| `Your project path contains non-ASCII characters` | 경로에 한글 | `gradle.properties` 의 `android.overridePathCheck=true` 확인 (이미 들어 있음) |
| `Cannot find a Java installation ... languageVersion=17` | 빌드 스크립트에 JDK 툴체인 고정 | `jvmToolchain(…)` 를 쓰지 말고 `jvmTarget` 만 지정 (현재 설정) |
| 앱 글자가 상태 표시줄과 겹침 | Android 15+ 기본 전체 화면(edge-to-edge) | Compose 루트에 `safeDrawingPadding()` (현재 적용) |
| 에뮬레이터에서 서버 연결 실패 | `localhost` 사용 | `10.0.2.2` 사용, 서버가 켜져 있는지 확인 |
| 단위 테스트가 `ClassNotFoundException: ...ChatParserTest` 로 실패 | 테스트 실행기가 한글 경로의 클래스를 못 찾음 | 영문 드라이브로 잠깐 연결해 실행: `subst R: "C:\…\Bigtech-Hackathon"` → `cd R:\android` → `.\gradlew.bat :app:testDebugUnitTest` (끝나면 `subst R: /d`). 앱 빌드 자체는 한글 경로에서도 됩니다 |
| 접근성 설정에서 리포트핏이 회색으로 막힘 (Android 13+) | 스토어 밖에서 설치한 앱의 '제한된 설정' | 설정 › 앱 › 리포트핏 › ⋮ › [제한된 설정 허용] 후 다시 켜기 |
| 오버레이가 안 뜸 | 사건이 없거나 대상 앱이 아님 | 앱에서 [말로/글자로 시작하기] 로 사건을 만든 뒤 대상 앱(디버그는 테스트 채팅) 열기 |
| 실기기에서 서버 연결 실패 | 서버가 `127.0.0.1` 에만 열림 / 방화벽 | `--host 0.0.0.0`, 방화벽 개인 네트워크 허용 |
