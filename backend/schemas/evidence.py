"""안드로이드 앱이 수집한 증거(manifest) 와 추출 API 응답 스키마.

형식은 docs/android/02-technical-spec.md §4·§5.1 과 맞춘다.
"""
from __future__ import annotations

from datetime import datetime
from typing import Literal, Optional

from pydantic import BaseModel, Field

from backend.schemas.analysis import AnalyzeRequest

ItemKind = Literal["chat_scroll", "single_screen", "gallery_image", "kakao_export"]


class ChatMessage(BaseModel):
    side: Literal["me", "other", "unknown"] = "unknown"
    text: str = Field(..., max_length=4000)
    time_label: Optional[str] = Field(default=None, max_length=40)
    date_label: Optional[str] = Field(default=None, max_length=40)


class ChatCapture(BaseModel):
    title: Optional[str] = Field(default=None, max_length=200, description="채팅방 상단 제목(거래 상품명 등)")
    counterpart: Optional[str] = Field(default=None, max_length=100, description="상대 이름·닉네임")
    messages: list[ChatMessage] = Field(default_factory=list, max_length=3000)


class ImageRef(BaseModel):
    file: str = Field(..., max_length=200, description="업로드 파트의 파일 이름과 같은 값")
    sha256: Optional[str] = Field(default=None, pattern=r"^[0-9a-fA-F]{64}$")
    capture_blocked: bool = False


class EvidenceItem(BaseModel):
    id: str = Field(..., max_length=40)
    kind: ItemKind
    source_app: Optional[str] = Field(default=None, max_length=100)
    source_label: Optional[str] = Field(default=None, max_length=50)
    captured_at: Optional[datetime] = None
    images: list[ImageRef] = Field(default_factory=list, max_length=60)
    chat: Optional[ChatCapture] = None
    screen_text: list[str] = Field(default_factory=list, max_length=500)
    file: Optional[str] = Field(default=None, max_length=200, description="kakao_export 파일 이름")
    sha256: Optional[str] = Field(default=None, pattern=r"^[0-9a-fA-F]{64}$")
    excluded: bool = False


class EvidenceManifest(BaseModel):
    schema_version: Literal[1] = 1
    case_id: str = Field(..., max_length=80)
    created_at: Optional[datetime] = None
    voice_note: Optional[str] = Field(default=None, max_length=2000, description="음성으로 말한 사건 메모")
    fraud_type: str = Field(default="used_goods", max_length=30)
    items: list[EvidenceItem] = Field(..., min_length=1, max_length=60)


class EvidenceNote(BaseModel):
    item_id: str
    label: str = Field(description="화면에 보일 증거 이름")
    why: str = Field(description="신고에 왜 필요한지 한 줄")


class ExtractResponse(BaseModel):
    draft: AnalyzeRequest = Field(description="사용자 확인 후 /api/analyze 로 그대로 보낼 수 있는 초안")
    evidence: list[EvidenceNote]
    field_sources: dict[str, str] = Field(default_factory=dict, description="필드 → 근거 항목 id")
    warnings: list[str] = Field(default_factory=list)
    extraction_mode: Literal["llm", "rule_based"]


# ---- Claude 구조화 출력 (서버 내부용) ----

class ImageTranscript(BaseModel):
    item_id: str
    file: str
    lines: list[str] = Field(description="이미지에 보이는 메시지·문구를 위에서 아래로 한 줄씩. 말풍선은 '[상대] …' / '[나] …'")


class LLMExtraction(BaseModel):
    description: str = Field(description="피해 상황 요약 2~4문장, 400자 이내")
    incident_date: Optional[str] = Field(default=None, description="송금(거래)한 날짜 YYYY-MM-DD. 자료에 없으면 null")
    amount_won: Optional[int] = Field(default=None, description="피해자가 보낸 금액(원). 자료에 없으면 null")
    counterparty_info: Optional[str] = Field(default=None, description="상대방 닉네임·계좌·연락처를 자료에 적힌 그대로. 없으면 null")
    platform: Optional[str] = Field(default=None, description="거래 플랫폼 이름. 없으면 null")
    image_transcripts: list[ImageTranscript] = Field(default_factory=list)
    evidence: list[EvidenceNote] = Field(default_factory=list)
