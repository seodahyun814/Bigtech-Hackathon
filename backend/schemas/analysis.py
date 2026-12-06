"""API 요청·응답 스키마.

프런트엔드(static/js/input.js, result.js)와 노션 '최종합의안 7. API 데이터 규격'에 맞춘다.
입력 정보가 부족한 필드는 임의로 채우지 않고 null 로 반환한다.
"""
from __future__ import annotations

from datetime import date
from typing import Literal, Optional

from pydantic import BaseModel, Field, field_validator

# 프런트는 한글 라벨("중고거래 사기")을, 기술명세서는 코드("used_goods")를 쓴다. 둘 다 받는다.
FRAUD_TYPE_ALIASES: dict[str, str] = {
    "중고거래 사기": "used_goods",
    "중고거래": "used_goods",
    "used_goods": "used_goods",
    "전세사기": "jeonse",
    "전세 사기": "jeonse",
    "jeonse": "jeonse",
    "취업사기": "employment", "employment": "employment",
    "투자사기": "investment", "investment": "investment",
    "로맨스스캠": "romance", "romance": "romance",
    "대출사기": "loan", "loan": "loan",
}
SUPPORTED_FRAUD_TYPES = {"used_goods", "jeonse", "employment", "investment", "romance", "loan"}
FRAUD_TYPE_LABELS = {"used_goods": "중고거래 사기", "jeonse": "전세사기", "employment":"취업사기", "investment":"투자사기", "romance":"로맨스스캠", "loan":"대출사기"}


class AnalyzeRequest(BaseModel):
    fraud_type: str = Field(default="중고거래 사기", description="피해 유형 (중고거래 사기 | used_goods)")
    description: str = Field(..., min_length=1, max_length=5000, description="피해 내용 (필수)")
    incident_date: Optional[date] = Field(default=None, description="거래일 YYYY-MM-DD")
    amount: Optional[int] = Field(default=None, ge=0, le=100_000_000_000, description="거래(피해) 금액, 원")
    counterparty_info: Optional[str] = Field(default=None, max_length=1000)
    chat_history: Optional[str] = Field(default=None, max_length=20000)
    platform: Optional[str] = Field(default=None, max_length=50, description="사용자가 입력한 거래 플랫폼")

    @field_validator("description", "counterparty_info", "chat_history", "platform", mode="before")
    @classmethod
    def _strip(cls, v):
        return v.strip() if isinstance(v, str) else v

    @field_validator("incident_date", "amount", mode="before")
    @classmethod
    def _empty_to_none(cls, v):
        return None if v == "" else v

    @property
    def fraud_type_code(self) -> Optional[str]:
        return FRAUD_TYPE_ALIASES.get(self.fraud_type.strip())


class FollowupRequest(BaseModel):
    case: AnalyzeRequest
    excluded: list[Literal['account', 'last_contact', 'delivery', 'refund_request']] = Field(default_factory=list)


class FollowupSelection(BaseModel):
    topics: list[Literal['account', 'last_contact', 'delivery', 'refund_request']]


class FollowupQuestion(BaseModel):
    id: Literal['account', 'last_contact', 'delivery', 'refund_request']
    title: str


class FollowupResponse(BaseModel):
    questions: list[FollowupQuestion]


class SuspiciousFactor(BaseModel):
    title: str
    explanation: str


class ExtractedInformation(BaseModel):
    """키 목록은 result.js 의 labels 와 동일하게 유지한다."""

    amount: Optional[int] = None
    transaction_date: Optional[str] = None
    transaction_method: Optional[str] = None
    account_number: Optional[str] = None
    counterparty_name: Optional[str] = None
    platform: Optional[str] = None
    contact: Optional[str] = None


class GuideStep(BaseModel):
    step: int
    title: str
    description: str
    source: str = Field(description="공식 출처명 또는 'AI 생성'")
    source_url: Optional[str] = None


class ReadinessItem(BaseModel):
    id: str
    label: str
    status: Literal["ready", "missing", "prepare"] = Field(
        description="ready: 입력에서 확인됨 / missing: 입력에 없어 확인 필요 / prepare: 피해자가 직접 챙길 서류"
    )
    value: Optional[str] = Field(default=None, description="확인된 값(계좌번호·연락처는 가림)")
    how_to: str = Field(description="준비 방법 한 줄")


class ActionItem(BaseModel):
    when: Literal["지금 바로", "오늘 안에", "신고 후"]
    title: str
    detail: str = Field(description="이 사건의 금액·일시·계정 등을 넣은 구체적 안내")
    where: str = Field(description="연락·방문할 기관이나 서비스")
    source_url: Optional[str] = None


class ActionPlan(BaseModel):
    """'정리해 드려요'가 아니라 경찰 신고 접수까지 무엇이 남았는지 구체적으로 보여 준다.

    공식 대응 가이드(response_guides.json)를 근거로 규칙으로 만든다. LLM이 생성하지 않는다.
    """

    headline: str
    ready_count: int
    input_total: int
    readiness: list[ReadinessItem]
    next_actions: list[ActionItem]


class AnalyzeResponse(BaseModel):
    summary: str
    suspicious_factors: list[SuspiciousFactor]
    extracted_information: ExtractedInformation
    missing_information: list[str]
    evidence_checklist: list[str]
    response_guide: list[GuideStep]
    statement_draft: str
    disclaimer: str = "AI 분석 결과는 참고용이며 사기 여부를 확정하지 않습니다."
    analysis_mode: Literal["llm", "rule_based", "simple"] = Field(
        description="llm: LLM 분석 / rule_based: 규칙 기반 분석(LLM 미설정 또는 호출 실패 시)"
    )
    notice: Optional[str] = Field(default=None, description="LLM 호출 실패 등 사용자에게 알릴 안내")
    simple_analysis: Optional[dict] = None
    action_plan: Optional[ActionPlan] = Field(default=None, description="신고 준비 현황과 사건별 다음 행동(중고거래)")


class ErrorBody(BaseModel):
    code: str
    message: str


class ErrorResponse(BaseModel):
    error: ErrorBody


# ---- LLM 구조화 출력 전용 모델 (messages.parse 의 output_format) ----

class LLMExtracted(BaseModel):
    transaction_method: Optional[str] = Field(description="계좌이체/안전결제/카드결제/현금 등. 입력에 근거가 없으면 null")
    account_number: Optional[str] = Field(description="입력에 적힌 상대방 계좌번호 그대로. 없으면 null")
    counterparty_name: Optional[str] = Field(description="상대방 이름·계정명·닉네임. 없으면 null")
    platform: Optional[str] = Field(description="거래 플랫폼 이름. 없으면 null")
    contact: Optional[str] = Field(description="상대방 연락처(전화번호·메신저 ID). 없으면 null")
    transaction_item: Optional[str] = Field(description="거래 물품. 없으면 null")


class LLMExtraStep(BaseModel):
    title: str
    description: str


class LLMAnalysis(BaseModel):
    summary: str = Field(description="피해 상황 2~3문장 요약. 사기라고 단정하지 않는다")
    suspicious_factors: list[SuspiciousFactor] = Field(description="의심 정황과 입력 내용에 근거한 설명")
    extracted_information: LLMExtracted
    missing_information: list[str] = Field(description="신고·대응에 필요하지만 입력에 없는 정보")
    evidence_checklist: list[str] = Field(description="피해자가 확보해야 할 증거자료")
    additional_steps: list[LLMExtraStep] = Field(description="공식 가이드 외 이 사건에 특화된 추가 대응(0~2개)")
    after_payment_situation: Optional[str] = Field(description="입금 이후 상황 한두 문장. 입력에 없으면 null")
