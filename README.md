# Bigtech-Hackathon — 안심정리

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
