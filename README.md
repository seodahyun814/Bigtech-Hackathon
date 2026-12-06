# Bigtech-Hackathon — 리포트핏

청년이 일상·취업·주거·금융에서 겪는 다양한 피해를 정리하고 대응 준비를 돕는 서비스입니다. 중고거래를 핵심 MVP로 삼고 취업·전세·투자·대출 피해 사례를 우선 제공합니다. 로맨스스캠을 포함한 중고거래 외 유형은 간이 분석을 지원합니다.

## 구현 범위와 체험

- 중고거래: 사용자가 입력한 텍스트를 Claude 또는 규칙 기반으로 분석하고 사건·증거를 수정할 수 있습니다. 분석은 사기 여부를 확정하지 않습니다.
- 중고거래·취업·전세·투자·대출: 입력 화면의 가상 사례를 선택해 결과 화면과 내보내기를 체험할 수 있습니다. 자료는 실제 업로드 파일이 아닌 텍스트 설명이며, 예시 결과는 AI나 외부 검색을 실행하지 않습니다.
- 중고거래 외 유형은 Claude를 1회 호출하는 간이 분석입니다. 입력 원문과 일치하는 사건만 제시하고, 유형별 고정 체크리스트의 확보 여부는 사용자가 다시 확인해야 합니다. 법률 판단이나 공식 대응 안내가 아닙니다. 키가 없거나 호출이 실패하면 결과를 임의 생성하지 않습니다.
- 간이 분석의 선택된 유형에 따라 개인정보를 제외한 고정 검색어로 Tavily 공식 기관 자료를 최대 3개 검색합니다. 검색은 외부 자료 원문이나 개별 사건을 검증하지 않습니다. 중고거래 전용 기관 안내와 별도 AI 질문은 간이 분석에 적용하지 않습니다.
- 파일 선택은 이름 표시만 제공하며 업로드·OCR·문서 분석은 구현되지 않았습니다. 현재 기록은 브라우저 탭의 sessionStorage에 저장돼 새로고침에는 유지되지만 탭 종료나 다른 기기에서는 복구되지 않습니다.
- 사건은 ID·유형별 제목·발생 내용·일시·인물·출처·확인 상태·증거 ID를, 증거는 ID·이름·유형·설명·확보 상태를 사용합니다. 한 증거는 여러 사건에 연결할 수 있습니다. 예시 데이터는 `static/js/example-cases.js`에서 실제 분석 로직과 분리해 관리합니다.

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

중고거래 결과 화면은 증거 체크리스트, 경찰 신고 준비와 금융기관 문의 안내, 진술서 및 두 가지 PDF를 중심으로 표시합니다. 체크리스트 옆에서 선택한 파일은 현재 페이지의 메모리에만 보관되며 새로고침하면 사라집니다. 서버로 전송하거나 이미지의 내용을 읽지 않으며 PDF에 자동 첨부하지 않습니다. 파일 원본은 사용자가 직접 보관하고 신고 시 별도로 첨부해야 합니다. 경찰 신고와 은행 문의는 연결된 공식 경로에서 직접 진행합니다.

경찰 진술서 초안에는 경기남부경찰청이 공개한 인터넷 사기 간이진술서의 질문 항목을 참고합니다. 공개 원본은 자필 작성을 안내하며, 생성 PDF는 원본 서식을 복제한 공식 문서가 아닙니다. 금융기관별 안내는 공식 자료에서 확인한 내용만 표시하고, 출처가 없는 접수 요건은 확인 필요로 남깁니다. 전기통신금융사기 피해구제신청서는 별도 제도 대상에 쓰는 양식이며 중고거래에 자동 적용되지 않습니다.

PDF는 화면의 입력과 사용자가 수정한 진술서를 이용해 서버 메모리에서 생성합니다. 기관별 공식 양식이나 신고 접수 완료 문서가 아니며, 기본 마스킹된 계좌번호·연락처는 필요한 제출처에 맞게 확인해야 합니다. 기존 PDF·CSV 생성 코드와 API는 호환성을 위해 유지하지만 결과 화면에는 타임라인 CSV와 증거 체크리스트 PDF 버튼을 표시하지 않습니다. PDF 글꼴은 SIL Open Font License의 Noto Sans KR이며 라이선스는 `static/assets/NotoSansKR-OFL.txt`에 있습니다.
