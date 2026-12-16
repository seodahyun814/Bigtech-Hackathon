"""신고 준비 현황과 사건별 다음 행동(중고거래 사기).

'피해 상황을 정리해 드려요'를 구체적인 결과로 바꾸는 부분이다.
- readiness: 경찰 신고 접수에 필요한 정보 중 입력으로 확인된 것 / 빠진 것 / 직접 챙길 서류
- next_actions: 이 사건의 금액·일시·계정을 넣은 '언제, 어디서, 무엇을' 목록

내용은 공식 대응 가이드(data/response_guides.json)의 경찰청·법령 안내를 근거로 하며,
기관·절차 안내는 LLM이 만들지 않고 규칙으로만 생성한다.
"""
from __future__ import annotations

import re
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


def _text(req: AnalyzeRequest) -> str:
    return "\n".join(x for x in (req.description, req.counterparty_info or "", req.chat_history or "") if x)


# 상대가 보낸 링크(가짜 결제 페이지)에 카드 정보를 넣게 한 사건. 이때 피해는 은행 송금이 아니라 카드 결제로 생긴다.
CARD_PHISHING = re.compile(
    r"카드\s*(?:정보|번호|비밀번호)|카드로\s*결제|결제\s*(?:링크|주소|URL)|(?:보내(?:는|준|드린|드릴)|드리는|드린)\s*(?:링크|주소|URL)"
)
BANK_TRANSFER = re.compile(r"(?:입금|송금|이체)\s*(?:했|완료|해\s*드렸|하였|함)|계좌로\s*(?:보냈|보내\s*드렸)")


def payment_kind(req: AnalyzeRequest, info: ExtractedInformation) -> tuple[bool, bool]:
    """(카드 정보 노출 의심, 계좌 송금 확인). 카드 의심이 없으면 지금처럼 계좌 송금 사건으로 본다."""
    text = _text(req)
    card = bool(CARD_PHISHING.search(text))
    bank = bool(info.account_number or BANK_TRANSFER.search(text)) or not card
    return card, bank


def build_readiness(req: AnalyzeRequest, info: ExtractedInformation) -> list[ReadinessItem]:
    who = " / ".join(x for x in (info.counterparty_name, mask(info.contact)) if x) or None
    card, bank = payment_kind(req, info)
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
            value=mask(info.account_number), how_to="이체확인증이나 은행 앱 거래내역에서 받는 사람 계좌와 은행명을 확인하세요.",
        ),
        ReadinessItem(
            id="counterparty", label="상대방 계정과 연락처", status="ready" if who else "missing",
            value=who, how_to="거래 앱의 판매자 프로필(닉네임)과 연락처를 캡처하세요.",
        ),
        ReadinessItem(
            id="platform", label="거래 플랫폼과 게시글", status="ready" if info.platform else "missing",
            value=info.platform, how_to="판매 게시글 URL을 복사하고 화면을 캡처하세요. 삭제되면 확보가 어렵습니다.",
        ),
        ReadinessItem(
            id="chat", label="대화 내역", status="ready" if req.chat_history else "missing",
            value="입력됨" if req.chat_history else None, how_to="채팅방 전체를 처음부터 끝까지 캡처하고 원본을 지우지 마세요.",
        ),
        ReadinessItem(
            id="transfer_receipt", label="이체확인증", status="prepare",
            how_to="은행 앱의 거래내역에서 '이체확인증'을 발급해 저장하세요(수취 계좌가 보이게).",
        ),
        ReadinessItem(
            id="id_card", label="신분증", status="prepare",
            how_to="경찰서에 가서 진술할 때 필요합니다.",
        ),
    ]
    if card and not bank:
        # 링크 결제(카드) 사건: 받는 계좌·이체확인증 대신 카드 승인 내역과 결제 링크가 필요하다
        items = [i for i in items if i.id not in ("account", "transfer_receipt")]
        items.insert(2, ReadinessItem(
            id="payment_link", label="상대방이 보낸 결제 링크", status="prepare",
            how_to="채팅방의 링크 주소를 길게 눌러 복사해 두세요. 링크는 다시 누르지 마세요.",
        ))
        items.insert(len(items) - 1, ReadinessItem(
            id="card_history", label="카드 승인과 결제 내역", status="prepare",
            how_to="카드사 앱이나 고객센터에서 그 무렵 승인 내역을 확인해 캡처하세요(결제가 없어도 '없음'을 확인).",
        ))
    elif card:
        items.insert(len(items) - 1, ReadinessItem(
            id="card_history", label="카드 승인과 결제 내역", status="prepare",
            how_to="링크에 카드 정보를 넣었다면 카드사 앱에서 승인 내역도 캡처하세요.",
        ))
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

    lookup_target = ", ".join(x for x in (mask(info.contact), account) if x)
    lookup_detail = (
        f"{lookup_target}로 최근 3개월 사기 신고 이력을 조회하세요. 결과가 없어도 안전하다는 뜻은 아닙니다."
        if lookup_target else
        "상대방 전화번호나 계좌번호를 확보하면 최근 3개월 사기 신고 이력을 조회할 수 있습니다."
    )

    card, bank = payment_kind(req, info)
    money: list[ActionItem] = []
    if card:
        money.append(ActionItem(
            when="지금 바로", title="카드사에 전화해 카드 정지 요청",
            detail=(
                "상대방이 보낸 링크에 카드 정보를 입력했다면 카드 뒷면의 카드사 고객센터에 바로 전화해 "
                "가짜 결제 페이지에 카드 정보가 넘어갔다고 알리고, 카드 사용 정지와 재발급을 요청하세요. "
                + (f"{date} 전후로 " if date else "")
                + "모르는 결제가 있으면 부정사용으로 이의제기(결제 취소)를 신청하세요. 링크는 다시 누르지 마세요."
            ),
            where="카드사 고객센터(카드 뒷면), 금융감독원 1332",
        ))
    if bank:
        money.append(ActionItem(
            when="지금 바로", title="송금한 은행 고객센터에 전화", detail=bank_detail,
            where="송금한 은행 고객센터, 금융감독원 1332",
        ))
    evidence = "이체확인증과 대화 캡처" if bank and not card else (
        "카드 승인 내역, 결제 링크 주소, 대화 캡처" if not bank else "이체확인증, 카드 승인 내역, 대화 캡처")

    return money + [
        ActionItem(
            when="지금 바로", title=f"{platform} 게시글과 프로필 캡처",
            detail=f"{seller}계정이 탈퇴하거나 게시글이 지워지기 전에 게시글 URL, 판매자 프로필, 채팅방 전체를 캡처하세요.",
            where=platform,
        ),
        ActionItem(
            when="오늘 안에", title="경찰청 사이버사기 신고 이력 조회", detail=lookup_detail,
            where="경찰민원24", source_url=HISTORY_LOOKUP_URL,
        ),
        ActionItem(
            when="오늘 안에", title="ECRM 온라인 신고(임시접수)",
            detail=f"이 화면의 진술서 초안을 붙여 넣고, {evidence}를 첨부하세요. 접수 후 안내에 따라 경찰서에 방문합니다.",
            where="경찰청 사이버범죄 신고시스템", source_url=ECRM_URL,
        ),
        ActionItem(
            when="신고 후", title="경찰서 방문 진술",
            detail="신분증과 함께 이 화면에서 내려받은 사건 정리 보고서, 진술서, 증거 체크리스트 PDF를 가져가세요.",
            where="관할 경찰서",
        ),
    ]


def build_action_plan(req: AnalyzeRequest, info: ExtractedInformation, guides: list[GuideStep]) -> ActionPlan:
    readiness = build_readiness(req, info)
    inputs = [r for r in readiness if r.status != "prepare"]
    ready = [r for r in inputs if r.status == "ready"]
    missing = [r.label for r in inputs if r.status == "missing"]

    headline = f"신고에 필요한 정보 {len(inputs)}개 중 {len(ready)}개 확인"
    headline += f". 남은 정보: {', '.join(missing)}" if missing else ". 입력 정보는 모두 확인됐어요"

    # 공식 가이드의 출처 URL이 바뀌면 그쪽을 따른다.
    urls = {g.step: g.source_url for g in guides if g.source_url}
    actions = build_next_actions(req, info)
    if urls.get(3):
        # 돈 관련 단계 수가 사건마다 달라(카드·은행) 순서 대신 제목으로 찾는다
        for a in actions:
            if a.title.startswith("ECRM"):
                a.source_url = urls[3]

    return ActionPlan(
        headline=headline,
        ready_count=len(ready),
        input_total=len(inputs),
        readiness=readiness,
        next_actions=actions,
    )
