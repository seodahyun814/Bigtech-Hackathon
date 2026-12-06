"""신고 준비 현황과 사건별 다음 행동(중고거래 사기).

'피해 상황을 정리해 드려요'를 구체적인 결과로 바꾸는 부분이다.
- readiness: 경찰 신고 접수에 필요한 정보 중 입력으로 확인된 것 / 빠진 것 / 직접 챙길 서류
- next_actions: 이 사건의 금액·일시·계정을 넣은 '언제, 어디서, 무엇을' 목록

내용은 공식 대응 가이드(data/response_guides.json)의 경찰청·법령 안내를 근거로 하며,
기관·절차 안내는 LLM이 만들지 않고 규칙으로만 생성한다.
"""
from __future__ import annotations

from typing import Optional

from backend.schemas.analysis import (
    ActionItem,
    ActionPlan,
    AnalyzeRequest,
    ExtractedInformation,
    GuideStep,
    ReadinessItem,
)

ECRM_URL = "https://ecrm.police.go.kr/minwon/main"
HISTORY_LOOKUP_URL = "https://minwon24.police.go.kr/cvlcpt/cvlcptGdInfo.do?cvlcptId=MW-806"


def mask(value: Optional[str]) -> Optional[str]:
    """화면 공유·발표 중 노출을 막기 위해 계좌번호·연락처는 앞 3자리와 끝 2자리만 남긴다."""
    if not value:
        return None
    s = value.strip()
    return "••••" if len(s) < 5 else f"{s[:3]}••••{s[-2:]}"


def _won(amount: Optional[int]) -> Optional[str]:
    return f"{amount:,}원" if amount is not None else None


def build_readiness(req: AnalyzeRequest, info: ExtractedInformation) -> list[ReadinessItem]:
    who = " / ".join(x for x in (info.counterparty_name, mask(info.contact)) if x) or None
    items = [
        ReadinessItem(
            id="amount", label="피해 금액", status="ready" if info.amount is not None else "missing",
            value=_won(info.amount), how_to="이체확인증의 송금액을 그대로 적으세요.",
        ),
        ReadinessItem(
            id="date", label="송금 일시", status="ready" if info.transaction_date else "missing",
            value=info.transaction_date, how_to="날짜와 함께 송금 시각까지 은행 앱 거래내역에서 확인하세요.",
        ),
        ReadinessItem(
            id="account", label="상대방 수취 계좌번호", status="ready" if info.account_number else "missing",
            value=mask(info.account_number), how_to="이체확인증이나 은행 앱 거래내역에서 받는 사람 계좌·은행명을 확인하세요.",
        ),
        ReadinessItem(
            id="counterparty", label="상대방 계정·연락처", status="ready" if who else "missing",
            value=who, how_to="거래 앱의 판매자 프로필(닉네임)과 연락처를 캡처하세요.",
        ),
        ReadinessItem(
            id="platform", label="거래 플랫폼·게시글", status="ready" if info.platform else "missing",
            value=info.platform, how_to="판매 게시글 URL을 복사하고 화면을 캡처하세요. 삭제되면 확보가 어렵습니다.",
        ),
        ReadinessItem(
            id="chat", label="대화 내역", status="ready" if req.chat_history else "missing",
            value="입력됨" if req.chat_history else None, how_to="채팅방 전체를 처음부터 끝까지 캡처하고 원본을 지우지 마세요.",
        ),
        ReadinessItem(
            id="transfer_receipt", label="이체확인증", status="prepare",
            how_to="은행 앱의 거래내역에서 '이체확인증'을 발급·저장하세요(수취 계좌가 보이게).",
        ),
        ReadinessItem(
            id="id_card", label="신분증", status="prepare",
            how_to="경찰서 방문·진술 때 필요합니다.",
        ),
    ]
    return items


def build_next_actions(req: AnalyzeRequest, info: ExtractedInformation) -> list[ActionItem]:
    amount, date = _won(info.amount), info.transaction_date
    transfer = " ".join(x for x in (f"{date}에" if date else None, f"{amount}을" if amount else None) if x)
    account = mask(info.account_number)
    platform = info.platform or "거래 플랫폼"
    seller = f"'{info.counterparty_name}' " if info.counterparty_name else "판매자 "

    bank_detail = f"{transfer} 송금한 건이라고 알리고, " if transfer else "송금 일시와 금액을 알리고, "
    bank_detail += (
        f"받는 계좌({account})에 대해 가능한 조치를 문의하세요. "
        if account else "이체확인증으로 받는 계좌를 확인해 함께 알리세요. "
    )
    bank_detail += "중고물품 거래는 보이스피싱 피해구제(지급정지)가 자동 적용되지 않을 수 있어 경찰 신고와 함께 진행해야 합니다."

    lookup_target = " · ".join(x for x in (mask(info.contact), account) if x)
    lookup_detail = (
        f"{lookup_target}로 최근 3개월 사기 신고 이력을 조회하세요. 결과가 없어도 안전하다는 뜻은 아닙니다."
        if lookup_target else
        "상대방 전화번호나 계좌번호를 확보하면 최근 3개월 사기 신고 이력을 조회할 수 있습니다."
    )

    return [
        ActionItem(
            when="지금 바로", title="송금한 은행 고객센터에 전화", detail=bank_detail,
            where="송금한 은행 고객센터 · 금융감독원 1332",
        ),
        ActionItem(
            when="지금 바로", title=f"{platform} 게시글·프로필 캡처",
            detail=f"{seller}계정이 탈퇴하거나 게시글이 지워지기 전에 게시글 URL, 판매자 프로필, 채팅방 전체를 캡처하세요.",
            where=platform,
        ),
        ActionItem(
            when="오늘 안에", title="경찰청 사이버사기 신고 이력 조회", detail=lookup_detail,
            where="경찰민원24", source_url=HISTORY_LOOKUP_URL,
        ),
        ActionItem(
            when="오늘 안에", title="ECRM 온라인 신고(임시접수)",
            detail="이 화면의 진술서 초안을 붙여 넣고, 이체확인증과 대화 캡처를 첨부하세요. 접수 후 안내에 따라 경찰서에 방문합니다.",
            where="경찰청 사이버범죄 신고시스템", source_url=ECRM_URL,
        ),
        ActionItem(
            when="신고 후", title="경찰서 방문 진술",
            detail="신분증과 함께 이 화면에서 내려받은 사건 정리 보고서·진술서·증거 체크리스트 PDF를 가져가세요.",
            where="관할 경찰서",
        ),
    ]


def build_action_plan(req: AnalyzeRequest, info: ExtractedInformation, guides: list[GuideStep]) -> ActionPlan:
    readiness = build_readiness(req, info)
    inputs = [r for r in readiness if r.status != "prepare"]
    ready = [r for r in inputs if r.status == "ready"]
    missing = [r.label for r in inputs if r.status == "missing"]

    headline = f"신고에 필요한 정보 {len(inputs)}개 중 {len(ready)}개 확인"
    headline += f" · 남은 정보: {', '.join(missing)}" if missing else " · 입력 정보는 모두 확인됐어요"

    # 공식 가이드의 출처 URL이 바뀌면 그쪽을 따른다.
    urls = {g.step: g.source_url for g in guides if g.source_url}
    actions = build_next_actions(req, info)
    if urls.get(3):
        actions[3].source_url = urls[3]

    return ActionPlan(
        headline=headline,
        ready_count=len(ready),
        input_total=len(inputs),
        readiness=readiness,
        next_actions=actions,
    )
