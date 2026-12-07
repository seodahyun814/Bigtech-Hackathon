"""안드로이드 앱 증거 추출 API. 수집 자료 → /api/analyze 초안."""
from __future__ import annotations

from fastapi import APIRouter, File, Form, HTTPException, UploadFile
from pydantic import ValidationError

from backend.schemas.evidence import EvidenceManifest, ExtractResponse
from backend.services import evidence

router = APIRouter(prefix="/api", tags=["evidence"])

MAX_MANIFEST = 1 * 1024 * 1024
MAX_FILES = 40
MAX_FILE = 2 * 1024 * 1024
MAX_TOTAL = 30 * 1024 * 1024


def _too_large(message: str) -> HTTPException:
    return HTTPException(413, detail={"code": "PAYLOAD_TOO_LARGE", "message": message})


@router.post(
    "/evidence/extract",
    response_model=ExtractResponse,
    summary="앱 수집 증거 → 분석 초안",
    description="안드로이드 앱이 모은 대화·캡처(manifest + 파일)를 /api/analyze 요청 초안으로 바꿉니다. "
    "업로드 파일은 메모리에서만 처리하고 저장하지 않습니다.",
)
async def extract(
    manifest: str = Form(..., description="docs/android/02-technical-spec.md §4 형식의 JSON"),
    files: list[UploadFile] = File(default=[], description="캡처 이미지·카카오톡 txt. 파일 이름은 manifest 의 file 값"),
) -> ExtractResponse:
    if len(manifest.encode("utf-8")) > MAX_MANIFEST:
        raise _too_large("수집 기록(manifest)이 너무 큽니다.")
    if len(files) > MAX_FILES:
        raise _too_large(f"파일은 한 번에 {MAX_FILES}개까지 보낼 수 있어요.")
    try:
        parsed = EvidenceManifest.model_validate_json(manifest)
    except ValidationError as e:
        where = ".".join(str(x) for x in e.errors()[0]["loc"]) if e.errors() else ""
        raise HTTPException(422, detail={"code": "INVALID_MANIFEST", "message": f"수집 기록 형식이 올바르지 않습니다({where})."}) from e

    uploads: dict[str, evidence.Upload] = {}
    total = 0
    for f in files:
        data = await f.read(MAX_FILE + 1)
        if len(data) > MAX_FILE:
            raise _too_large(f"{f.filename}: 파일 하나는 {MAX_FILE // (1024 * 1024)}MB까지 보낼 수 있어요.")
        total += len(data)
        if total > MAX_TOTAL:
            raise _too_large(f"파일 전체 크기는 {MAX_TOTAL // (1024 * 1024)}MB까지 보낼 수 있어요.")
        name = f.filename or ""
        uploads[name] = evidence.Upload(name=name, data=data)

    return await evidence.extract(parsed, uploads)
