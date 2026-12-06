# Bigtech-Hackathon — 리포트핏

AI 기반 사기 피해 분석 및 대응 지원 플랫폼 (1차 MVP: 중고거래 사기)

## 실행

```bash
python -m venv .venv
.venv\Scripts\activate            # macOS/Linux: source .venv/bin/activate
pip install -r backend/requirements.txt
copy backend\.env.example backend\.env   # API 키 설정 (비워 두면 규칙 기반 분석)
uvicorn backend.main:app --reload
```

http://localhost:8000 에서 프런트(static/)와 API가 함께 동작합니다. API 문서: http://localhost:8000/docs

## API

| Method | Endpoint | 기능 |
|---|---|---|
| GET | `/` `/input` `/result` | 페이지 |
| POST | `/api/analyze` | 피해 정보 AI 분석 |
| GET | `/api/guides?fraud_type=used_goods` | 공식 대응 가이드 조회 |
| GET | `/health` | 서버 상태 (LLM 사용 여부 포함) |

- 요청/응답 형식: `backend/schemas/analysis.py` (노션 최종합의안 7장 + 프런트 result.js 기준)
- 오류 응답: `{"error": {"code": "...", "message": "..."}}` (422 입력값 오류, 400 미지원 유형, 500 서버 오류)
- 응답의 `analysis_mode`: `llm` 또는 `rule_based`. LLM 키가 없거나 호출이 실패하면 규칙 기반 분석으로 같은 형식을 반환하고 `notice` 에 안내를 넣습니다.
- 입력에 없는 계좌번호·연락처 등은 null 로 반환합니다(LLM이 만든 값은 입력과 대조 후 버림).

## 구조

```
backend/
  main.py                 # FastAPI 앱, 페이지·정적 파일 제공, 오류 형식
  api/analysis.py         # /api/analyze, /api/guides
  schemas/analysis.py     # Pydantic 요청·응답·LLM 출력 모델
  services/analyzer.py    # 분석 오케스트레이션 + 규칙 기반 분석
  services/llm.py         # Claude API (구조화 출력)
  services/extractor.py   # 계좌번호·연락처·플랫폼 등 규칙 추출
  services/guide.py       # JSON 대응 가이드
  services/report.py      # 진술서 초안
  data/response_guides.json
static/                   # 프런트엔드
tests/test_analysis.py
```

전세사기 등 유형 추가: `response_guides.json` 에 키 추가, `analyzer.ANALYZERS` 에 분석 함수 등록, `schemas.SUPPORTED_FRAUD_TYPES` 에 코드 추가.

## 테스트

```bash
python -m pytest -q
```

외부 참고자료 검색은 선택 기능입니다. `backend/.env`에 `TAVILY_API_KEY`를 설정하고 결과 화면에서 실행합니다. 검색 서비스에는 사건 원문이나 개인정보 대신 중고거래 피해 대응에 관한 고정 검색어만 전송합니다. 기존 Claude 설정이 활성화되어 있으면 검색 결과 요약을 Claude에 전달해 일반 자료를 2차 비교합니다. 이 비교는 원문이나 개별 사건의 사실을 검증하지 않습니다. 키가 없으면 미실행, 검색 오류가 발생하면 실패로 표시됩니다. 검색 API 요금 및 공급자 정책은 별도로 확인하세요.

키는 루트 `.env`에도 설정할 수 있습니다. 같은 항목이 두 파일에 있으면 비어 있지 않은 `backend/.env` 값이 우선합니다. 결과 화면의 AI 추가 질문은 `POST /api/followup-questions`를 통해 Claude에 사건 입력을 보내고, 이미 입력된 항목과 모름·건너뛰기 처리한 항목은 질문 후보에서 제외합니다. 답변과 사건 연결은 현재 브라우저 탭에만 저장됩니다.

`POST /api/external-verification`은 `search_status`, `verification_status`, `followup_search_status`, `sources`, `findings`, `limitations`를 반환합니다. 중고거래 사기 관련성 및 공식 도메인을 확인해 검색 결과를 제한합니다. Claude가 추가 확인 주제를 선택하면 서버가 허용된 고정 검색어로 한 번 더 검색합니다. 추가 검색 자료는 Claude의 앞선 비교에 사용된 자료와 구분해 표시하며, 그 자체로 사건이나 원문을 검증하지 않습니다. 검색을 실행할 때 최대 두 번의 Tavily 호출이 발생할 수 있습니다. 기존 `/api/analyze` 응답 형식은 변경하지 않았습니다.

결과 화면에서 전체 사건 정리 보고서, 신고용 진술서, 증거자료 체크리스트를 PDF로, 타임라인을 CSV로 저장할 수 있습니다. 현재 탭의 사건 수정·증거 연결·사용자가 편집한 진술서를 사용합니다. PDF는 현재 서버로 전송된 화면 데이터를 메모리에서 처리하며 서버 파일로 저장하지 않습니다. 계좌번호와 연락처는 기본적으로 가려지지만 내려받은 문서를 공유하기 전 사용자가 직접 내용을 확인해야 합니다. PDF 글꼴은 SIL Open Font License의 Noto Sans KR이며 라이선스는 `static/assets/NotoSansKR-OFL.txt`에 있습니다. 기존 환경은 `pip install -r backend/requirements.txt` 실행 후 서버를 재시작하세요.
