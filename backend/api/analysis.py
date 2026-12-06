"""분석·가이드 API 라우터."""
from __future__ import annotations

from fastapi import APIRouter, HTTPException, Query
from fastapi.responses import Response
from pydantic import BaseModel
from typing import Literal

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


class ExportRequest(BaseModel):
    kind: Literal['report', 'statement', 'evidence']
    data: dict


@router.post('/export-pdf', summary='신고 준비 자료 PDF 생성')
async def export_pdf(req: ExportRequest):
    from backend.services.export_pdf import make_pdf
    try:
        content = make_pdf(req.kind, req.data)
    except ModuleNotFoundError as exc:
        if (exc.name or '').split('.')[0] == 'reportlab':
            raise HTTPException(503, detail={'code':'PDF_DEPENDENCY_MISSING','message':'서버의 PDF 생성 라이브러리가 설치되지 않았습니다. 의존성을 설치한 뒤 서버를 재시작해 주세요.'}) from exc
        raise
    except FileNotFoundError as exc:
        raise HTTPException(503, detail={'code':'PDF_FONT_MISSING','message':'PDF 한글 글꼴 파일을 찾을 수 없습니다. 서버에 글꼴 파일이 있는지 확인해 주세요.'}) from exc
    return Response(content, media_type='application/pdf', headers={'Content-Disposition': f'attachment; filename="{req.kind}.pdf"', 'Cache-Control': 'no-store'})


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
    if code != 'used_goods':
        from backend.services import simple_analysis
        try:
            return await simple_analysis.analyze(req, code)
        except RuntimeError as exc:
            raise HTTPException(503, detail={'code':'SIMPLE_ANALYSIS_UNAVAILABLE','message':str(exc)}) from exc
    return await analyzer.analyze(req, code)


@router.get("/guides", response_model=list[GuideStep], summary="공식 대응 가이드 조회")
async def guides(fraud_type: str = Query("used_goods", description="중고거래 사기 | used_goods")) -> list[GuideStep]:
    code = _resolve_fraud_type(fraud_type)
    if code != 'used_goods':
        raise HTTPException(400, detail={'code':'UNSUPPORTED_GUIDE','message':'이 유형의 공식 대응 안내는 제공하지 않습니다.'})
    return guide.get_guides(code)


@router.post('/followup-questions', response_model=FollowupResponse, summary='추가 확인 질문')
async def followup_questions(req: FollowupRequest) -> FollowupResponse:
    from backend.services.followup import generate_questions
    if _resolve_fraud_type(req.case.fraud_type) != 'used_goods':
        raise HTTPException(400, detail={'code':'UNSUPPORTED_FOLLOWUP','message':'간이 분석은 별도 AI 질문을 실행하지 않습니다.'})
    return await generate_questions(req)


@router.post("/external-verification", summary="?? ?? ?? ?? ? 2? ??")
async def external_verification():
    from backend.services import external_verification as service
    return await service.run()
