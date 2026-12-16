"""규칙 기반 정보 추출.

LLM 없이도 동작하는 기본 추출기이자, LLM 결과를 검증하는 기준으로도 쓴다.
(입력에 없는 계좌번호·연락처를 LLM이 만들어 내면 버린다.)
"""
from __future__ import annotations

import re
from typing import Optional

from backend.schemas.analysis import AnalyzeRequest, ExtractedInformation

PHONE_RE = re.compile(r"(?<!\d)(01[016789])[-\s.]?(\d{3,4})[-\s.]?(\d{4})(?!\d)")
ACCOUNT_LABELED_RE = re.compile(r"계좌(?:번호)?\s*[:：]?\s*(?:[가-힣A-Za-z]{2,6}(?:은행)?\s*)?([0-9][0-9\s-]{6,}[0-9])")
ACCOUNT_DASHED_RE = re.compile(r"(?<![\d-])(\d{2,6}-\d{2,6}-\d{2,8}(?:-\d{1,6})?)(?![\d-])")
ACCOUNT_LABEL_NAME_RE = re.compile(r"(?:판매자|구매자|상대방)?\s*(?:계정|아이디|ID|닉네임|이름)\s*[:：]\s*([^\s/,|]+)", re.IGNORECASE)

PLATFORMS = [
    ("당근", "당근마켓"),
    ("중고나라", "중고나라"),
    ("번개장터", "번개장터"),
    ("번장", "번개장터"),
    ("번개톡", "번개장터"),
    ("KREAM", "KREAM"),
    ("kream", "KREAM"),
    ("크림에서", "KREAM"),  # '크림'만으로는 '핸드크림' 같은 물건 이름과 헷갈린다
    ("헬로마켓", "헬로마켓"),
    ("세컨웨어", "세컨웨어"),
    ("인스타그램", "인스타그램"),
    ("페이스북", "페이스북"),
    ("가상마켓", "가상마켓"),
]

METHODS = [
    (re.compile(r"안전\s*결제\s*(?:로|를\s*통해|으로)\s*(?:결제|구매|입금)"), "안전결제"),
    (re.compile(r"계좌\s*이체|이체|입금|송금"), "계좌이체"),
    # 상대가 보낸 가짜 결제 페이지에 카드 정보를 넣게 한 경우(번개장터 실제 사례)
    (re.compile(r"(?:링크|주소|URL)[^\n]{0,12}카드\s*(?:정보|번호)|카드\s*(?:정보|번호)[^\n]{0,12}(?:링크|주소|URL)|보내(?:는|준|드린|드릴)\s*(?:링크|주소|URL)"), "결제 링크(카드 정보 입력)"),
    (re.compile(r"카드\s*결제|신용카드"), "카드결제"),
    # '직거래 가능'은 상품 안내(번개장터 상품 카드의 거래방법)일 뿐 실제 결제 방식이 아니다
    (re.compile(r"현금|직거래(?!\s*(?:가능|불가))"), "현금(직거래)"),
]


def _digits(s: str) -> str:
    return re.sub(r"\D", "", s)


def source_text(req: AnalyzeRequest) -> str:
    return "\n".join(x for x in (req.description, req.counterparty_info or "", req.chat_history or "") if x)


def find_phone(text: str) -> Optional[str]:
    m = PHONE_RE.search(text)
    return "-".join(m.groups()) if m else None


def find_account(text: str) -> Optional[str]:
    for regex in (ACCOUNT_LABELED_RE, ACCOUNT_DASHED_RE):
        for m in regex.finditer(text):
            candidate = re.sub(r"\s+", "", m.group(1)).strip("-")
            if PHONE_RE.fullmatch(candidate) or len(_digits(candidate)) < 8:
                continue  # 전화번호·날짜 등은 제외
            if re.fullmatch(r"\d{4}-\d{2}-\d{2}", candidate):
                continue
            return candidate
    return None


def find_platform(text: str) -> Optional[str]:
    for keyword, name in PLATFORMS:
        if keyword in text:
            return name
    return None


def find_method(text: str) -> Optional[str]:
    for regex, name in METHODS:
        if regex.search(text):
            return name
    return None


def find_counterparty_name(req: AnalyzeRequest) -> Optional[str]:
    for text in (req.counterparty_info or "", req.description):
        m = ACCOUNT_LABEL_NAME_RE.search(text)
        if m:
            return m.group(1)
    return None


def extract(req: AnalyzeRequest) -> ExtractedInformation:
    text = source_text(req)
    return ExtractedInformation(
        amount=req.amount,
        transaction_date=req.incident_date.isoformat() if req.incident_date else None,
        transaction_method=find_method(text),
        account_number=find_account(text),
        counterparty_name=find_counterparty_name(req),
        platform=req.platform or find_platform(text),
        contact=find_phone(text),
    )


def appears_in(value: Optional[str], text: str) -> bool:
    """LLM이 뽑은 값이 실제 입력에 있는지 확인한다(숫자는 구분자 무시)."""
    if not value:
        return False
    if value in text:
        return True
    d = _digits(value)
    return len(d) >= 6 and d in _digits(text)
