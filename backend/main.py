"""FastAPI 진입점.

실행(레포 루트에서):  uvicorn backend.main:app --reload
프런트(static/)도 이 서버가 함께 제공한다:  /  /input  /result  /css/*  /js/*
"""
from __future__ import annotations

import logging
import os
from pathlib import Path

from dotenv import dotenv_values, load_dotenv

ROOT = Path(__file__).resolve().parent.parent
load_dotenv(ROOT / "backend" / ".env")
# Nonempty backend and process settings take precedence over the root .env.
for key, value in dotenv_values(ROOT / ".env", encoding="utf-8-sig").items():
    if value and not os.getenv(key):
        os.environ[key] = value

from fastapi import FastAPI, HTTPException, Request  # noqa: E402
from fastapi.exceptions import RequestValidationError  # noqa: E402
from fastapi.middleware.cors import CORSMiddleware  # noqa: E402
from fastapi.responses import FileResponse, JSONResponse  # noqa: E402
from fastapi.staticfiles import StaticFiles  # noqa: E402

from backend.api.analysis import router as analysis_router  # noqa: E402
from backend.api.evidence import router as evidence_router  # noqa: E402
from backend.services import llm  # noqa: E402

logging.basicConfig(level=os.getenv("LOG_LEVEL", "INFO"))
log = logging.getLogger("fraud-assist")

STATIC = ROOT / "static"

app = FastAPI(title="싹다정리 API", description="AI 기반 사기 피해 분석 및 대응 지원", version="0.1.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=[o.strip() for o in os.getenv("CORS_ORIGINS", "*").split(",")],
    allow_methods=["GET", "POST"],
    allow_headers=["Content-Type"],
)

# ---- 오류 응답은 모두 {"error": {"code", "message"}} 형태 (프런트 api.js 가 error.message 를 표시) ----

FIELD_LABELS = {
    "description": "피해 내용",
    "amount": "거래 금액",
    "incident_date": "거래일",
    "counterparty_info": "상대방 정보",
    "chat_history": "채팅 내용",
    "fraud_type": "피해 유형",
    "manifest": "수집 기록",
    "files": "첨부 파일",
}


@app.exception_handler(RequestValidationError)
async def validation_handler(_: Request, exc: RequestValidationError):
    fields = []
    for err in exc.errors():
        loc = [str(x) for x in err.get("loc", []) if x != "body"]
        fields.append(FIELD_LABELS.get(loc[0], loc[0]) if loc else "요청 본문")
    names = ", ".join(dict.fromkeys(fields)) or "입력값"
    return JSONResponse(
        status_code=422,
        content={"error": {"code": "INVALID_INPUT", "message": f"입력값을 확인해 주세요: {names}"}},
    )


@app.exception_handler(HTTPException)
async def http_handler(_: Request, exc: HTTPException):
    if isinstance(exc.detail, dict) and "code" in exc.detail:
        body = exc.detail
    else:
        body = {"code": f"HTTP_{exc.status_code}", "message": str(exc.detail)}
    return JSONResponse(status_code=exc.status_code, content={"error": body})


@app.exception_handler(Exception)
async def unhandled_handler(_: Request, exc: Exception):
    log.error("Unhandled error: %s", type(exc).__name__)
    return JSONResponse(
        status_code=500,
        content={"error": {"code": "SERVER_ERROR", "message": "서버 오류가 발생했습니다. 잠시 후 다시 시도해 주세요."}},
    )


# ---- API ----

app.include_router(analysis_router)
app.include_router(evidence_router)


@app.get("/health", tags=["system"])
async def health():
    return {"status": "ok", "llm_enabled": llm.is_enabled(), "model": llm.MODEL if llm.is_enabled() else None}


# ---- 페이지 ----

def _page(name: str):
    async def handler():
        return FileResponse(STATIC / name)

    return handler


app.get("/", include_in_schema=False)(_page("index.html"))
app.get("/input", include_in_schema=False)(_page("input.html"))
app.get("/result", include_in_schema=False)(_page("result.html"))
app.mount("/css", StaticFiles(directory=STATIC / "css"), name="css")
app.mount("/js", StaticFiles(directory=STATIC / "js"), name="js")
app.mount("/assets", StaticFiles(directory=STATIC / "assets", check_dir=False), name="assets")
