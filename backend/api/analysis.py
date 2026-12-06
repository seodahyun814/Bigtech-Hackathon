"""분석·가이드 API 라우터."""
from __future__ import annotations

from fastapi import APIRouter, HTTPException, Query

from backend.schemas.analysis import (
    FRAUD_TYPE_ALIASES,
    FRAUD_TYPE_LABELS,
    SUPPORTED_FRAUD_TYPES,
    AnalyzeRequest,
    AnalyzeResponse,
    ErrorResponse,
    GuideStep,
    FollowupRequest,
    FollowupResponse,
)
from backend.services import analyzer, guide

router = APIRouter(prefix="/api", tags=["analysis"])


def _resolve_fraud_type(value: str) -> str:
    code = FRAUD_TYPE_ALIASES.get(value.strip())
    if code is None:
        raise HTTPException(400, detail={"code": "UNKNOWN_FRAUD_TYPE", "message": "알 수 없는 피해 유형입니다."})
    if code not in SUPPORTED_FRAUD_TYPES:
        raise HTTPException(
            400,
            detail={
                "code": "UNSUPPORTED_FRAUD_TYPE",
                "message": f"{FRAUD_TYPE_LABELS[code]} 분석은 준비 중입니다. 현재는 중고거래 사기만 지원합니다.",
            },
        )
    return code


@router.post(
    "/analyze",
    response_model=AnalyzeResponse,
    responses={400: {"model": ErrorResponse}, 422: {"model": ErrorResponse}},
    summary="피해 정보 AI 분석",
)
async def analyze(req: AnalyzeRequest) -> AnalyzeResponse:
    code = _resolve_fraud_type(req.fraud_type)
    return await analyzer.analyze(req, code)


@router.get("/guides", response_model=list[GuideStep], summary="공식 대응 가이드 조회")
async def guides(fraud_type: str = Query("used_goods", description="중고거래 사기 | used_goods")) -> list[GuideStep]:
    code = _resolve_fraud_type(fraud_type)
    return guide.get_guides(code)


@router.post('/followup-questions', response_model=FollowupResponse, summary='추가 확인 질문')
async def followup_questions(req: FollowupRequest) -> FollowupResponse:
    from backend.services.followup import generate_questions
    _resolve_fraud_type(req.case.fraud_type)
    return await generate_questions(req)


@router.post("/external-verification", summary="?? ?? ?? ?? ? 2? ??")
async def external_verification():
    from backend.services import external_verification as service
    return await service.run()
