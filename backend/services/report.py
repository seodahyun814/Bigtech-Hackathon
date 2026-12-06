"""신고 준비용 진술서 초안.

입력되지 않은 정보는 만들어 내지 않고 '[직접 입력해 주세요]'로 남긴다.
섹션 구성은 프런트 result.js 의 makeDraft 와 같다(확보 증거 섹션은 프런트가 체크 상태로 갱신).
"""
from __future__ import annotations

from typing import Optional

from backend.schemas.analysis import AnalyzeRequest, ExtractedInformation

BLANK = "[직접 입력해 주세요]"


def _val(v: Optional[str]) -> str:
    return v.strip() if isinstance(v, str) and v.strip() else BLANK


def build_statement(
    req: AnalyzeRequest,
    info: ExtractedInformation,
    after_payment: Optional[str] = None,
) -> str:
    date = req.incident_date.isoformat() if req.incident_date else BLANK
    amount = f"{req.amount:,}원" if req.amount is not None else BLANK

    counterparty_lines = [_val(req.counterparty_info)]
    if info.platform:
        counterparty_lines.append(f"거래 플랫폼: {info.platform}")

    sections = [
        ("피해 경위", _val(req.description)),
        ("거래 일시 및 금액", f"{date} / {amount} (시간: {BLANK})"),
        ("상대방 정보", "\n".join(counterparty_lines)),
        ("송금 방식", info.transaction_method if info.transaction_method and info.transaction_method in " ".join(filter(None, [req.description, req.counterparty_info, req.chat_history])) else "[미입력: 직접 입력해 주세요]"),
        ("대화 내용", _val(req.chat_history)),
        ("입금 이후 상황", "[사용자 진술을 참고하여 직접 입력해 주세요]"),
        ("확보 증거", "[직접 확인 후 입력해 주세요]"),
    ]
    return "\n\n".join(f"{title}\n{body}" for title, body in sections)
