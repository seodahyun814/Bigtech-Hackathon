"""피해 분석 오케스트레이션.

LLM이 설정돼 있으면 LLM으로 분석하고, 결과를 규칙 기반 추출값으로 검증·보정한다.
LLM이 없거나 실패하면 규칙 기반 분석으로 같은 형식의 결과를 돌려준다(시연이 끊기지 않도록).
사기 유형을 추가할 때는 ANALYZERS 에 유형별 규칙 분석 함수를 등록한다.
"""
from __future__ import annotations

import logging
import re
from typing import Callable, Optional

from backend.schemas.analysis import (
    AnalyzeRequest,
    AnalyzeResponse,
    ExtractedInformation,
    LLMAnalysis,
    SuspiciousFactor,
)
from backend.services import action_plan, extractor, guide, llm, report

log = logging.getLogger(__name__)

# (제목, 패턴, 설명) — 설명의 {q} 에는 입력에서 찾은 표현이 들어간다.
USED_GOODS_RULES: list[tuple[str, re.Pattern[str], str]] = [
    (
        "안전결제 대신 계좌이체 요구",
        re.compile(
            r"안전\s*결제[^.\n]{0,20}(안\s*(?:돼|된|되)|불가|어렵|말고|대신)|직접\s*(?:계좌|이체)"
            # "오류 땜에 번개장터 결제를 확인할 수가 없어서요"처럼 플랫폼 결제가 안 된다는 핑계
            r"|(?:번개장터|번장|당근|중고나라|크림|KREAM|앱|플랫폼|번개)\s*(?:안전\s*)?(?:결제|페이)[^.\n]{0,15}(?:오류|안\s*(?:돼|되)|불가|확인[^.\n]{0,6}(?:없|못|안))"
            r"|(?:오류|에러)[^.\n]{0,15}(?:결제|페이)[^.\n]{0,10}(?:확인|진행)[^.\n]{0,6}(?:없|못|안)"
        ),
        "\"{q}\"라는 표현이 있습니다. 플랫폼의 안전결제를 피해 개인 계좌나 다른 결제 수단으로 돈을 보내게 하는 것은 중고거래 사기에서 자주 보이는 정황입니다.",
    ),
    (
        "선입금 요구",
        re.compile(r"(?:먼저|선)\s*입금|입금\s*(?:하시면|해\s*주시면|부터|먼저)|입금\s*확인\s*(?:후|되면)\s*(?:발송|배송|보내)"),
        "\"{q}\"처럼 물건을 받기 전에 입금을 먼저 요구했습니다. 물품 확인 전 송금은 피해 위험이 큽니다.",
    ),
    (
        "입금 후 연락 두절",
        re.compile(r"답장[이가]?\s*(?:없|끊|안\s*(?:와|옴|오))|연락[이가]?\s*(?:두절|끊|안\s*(?:돼|되|됨|와)|없)|잠수|차단|읽(?:고|음)\s*(?:씹|무시)|이후\s*답장\s*없음"),
        "\"{q}\"라는 내용이 있습니다. 상대방과 연락이 되지 않는지와 그 시점을 확인해 주세요.",
    ),
    (
        "거래 재촉",
        re.compile(r"(?:지금|오늘|빨리|급하게|당장)\s*(?:바로\s*)?(?:입금|송금|결제|보내)|다른\s*(?:분|사람)[이가]?\s*(?:산다|사려|구매)|예약\s*(?:많|대기)"),
        "\"{q}\"처럼 서둘러 송금하도록 재촉한 정황이 있습니다. 판단할 시간을 주지 않는 것은 흔한 수법입니다.",
    ),
    (
        "외부 메신저로 대화 유도",
        re.compile(r"카톡|카카오톡|텔레그램|오픈\s*채팅|라인\s*아이디|문자로\s*(?:연락|얘기)"),
        "\"{q}\" 언급이 있습니다. 플랫폼 밖으로 대화를 옮기면 플랫폼의 보호를 받기 어렵고 기록이 사라질 수 있습니다.",
    ),
    (
        "외부 결제 링크 전달",
        re.compile(
            r"(?:결제|안전\s*거래|송금)\s*(?:링크|주소|URL)|https?://\S+"
            # "결제는 제가 보내는 링크에서 해주셔야 돼요"
            r"|(?:보내(?:는|준|드린|드릴)|드리는|드린|주는)\s*(?:링크|주소|URL)|(?:링크|주소|URL)(?:에서|로|에)\s*(?:결제|구매|입력|송금)"
        ),
        "\"{q}\" 내용이 있습니다. 상대방이 보낸 결제 링크는 가짜 결제 페이지일 수 있으니 주소를 보관하세요.",
    ),
    (
        "카드, 개인 금융정보 입력 요구",
        re.compile(r"(?:카드|계좌|인증|OTP|보안)\s*(?:정보|번호|비밀번호)[을를만]?\s*(?:만\s*)?(?:입력|적어|보내|알려)"),
        "\"{q}\"처럼 카드나 금융 정보를 입력하게 했습니다. 가짜 결제 페이지로 카드 정보를 빼가는 수법일 수 있으니, 이미 입력했다면 카드사에 바로 정지를 요청하세요.",
    ),
    (
        "추가 송금 요구",
        re.compile(r"수수료|추가\s*(?:입금|송금)|다시\s*(?:입금|송금)|재입금|보증금"),
        "\"{q}\"라며 추가 송금을 요구했습니다. 수수료나 재입금 요구는 피해를 키우는 전형적인 수법입니다.",
    ),
    (
        "물품 미발송",
        re.compile(r"(?:물건|물품|택배)[을를이가]?\s*(?:못|안)\s*받|배송[이가]?\s*(?:안|없)|발송[을를]?\s*(?:안|하지\s*않)|송장[을를]?\s*(?:안|못)"),
        "\"{q}\"라는 내용이 있습니다. 물품의 발송과 수령 여부를 확인해 주세요.",
    ),
    (
        "시세보다 지나치게 저렴한 가격",
        # "GS반값택배"(편의점 택배 이름)는 가격 얘기가 아니다
        re.compile(r"(?<!GS)반값(?!\s*택배|\s*[.·]?\s*CU)|급처|시세보다\s*(?:싸|저렴)|너무\s*(?:싸|저렴)|(?:[\d,]+\s*원|[일이삼사오육칠팔구천만]+원)\s*(?:싸게|깎아|할인해)\s*(?:해\s*)?드릴"),
        "\"{q}\" 표현이 있습니다. 시세보다 지나치게 싸게 주거나 깎아 주겠다는 말은 다른 결제 방식으로 끌어들이는 미끼일 수 있습니다.",
    ),
]

BASE_EVIDENCE = [
    "이체확인증 또는 결제 내역",
    "상대방과의 대화 내역 전체 캡처",
    "거래 게시글 캡처 및 URL",
    "상대방 계정 프로필 화면 캡처",
]


def _snippet(text: str, m: re.Match[str], width: int = 12) -> str:
    start, end = max(0, m.start() - width), min(len(text), m.end() + width)
    s = re.sub(r"\s+", " ", text[start:end]).strip()
    return ("…" if start > 0 else "") + s + ("…" if end < len(text) else "")


def rule_suspicious(texts: list[str]) -> list[SuspiciousFactor]:
    """필드별로 따로 검색해 인용이 다른 필드로 넘어가지 않게 하고, 같은 문구가 두 정황에 중복되지 않게 한다."""
    found: list[SuspiciousFactor] = []
    used: list[tuple[int, int, int]] = []  # (필드 번호, 시작, 끝)
    combined=' '.join(texts)
    payment_first=bool(re.search(r'(?:입금|송금|이체).{0,25}(?:뒤|후|다음|이후)',combined))
    for title, pattern, template in USED_GOODS_RULES:
        for i, text in enumerate(texts):
            m = next(
                (m for m in pattern.finditer(text)
                 if not any(j == i and m.start() < e and s < m.end() for j, s, e in used)),
                None,
            )
            if m:
                if title=='입금 후 연락 두절' and re.search(r'(?:연락|답장).{0,20}(?:끊기지|두절되지|유지)',text):
                    continue
                used.append((i, m.start(), m.end()))
                name='연락 상태 확인 필요' if title=='입금 후 연락 두절' and not payment_first else title
                found.append(SuspiciousFactor(title=name, explanation=template.format(q=_snippet(text, m))))
                break
    return found


def rule_missing(req: AnalyzeRequest, info: ExtractedInformation) -> list[str]:
    missing = []
    if req.incident_date is None:
        missing.append("거래일")
    if req.amount is None:
        missing.append("거래 금액")
    if not req.counterparty_info:
        missing.append("상대방 정보(계정명, 연락처)")
    card, bank = action_plan.payment_kind(req, info)
    if bank and not info.account_number and info.transaction_method in (None, "계좌이체"):
        missing.append("상대방 계좌번호(은행명 포함)")
    if card:
        missing.append("링크에 카드 정보를 입력했는지, 카드 승인 내역")
    if not req.chat_history:
        missing.append("상대방과의 대화 내용")
    if not info.platform:
        missing.append("거래 플랫폼")
    if not re.search(r"https?://|게시글\s*(?:주소|URL|링크)", extractor.source_text(req)):
        missing.append("거래 게시글 URL")
    missing.append("입금 시각" if bank else "카드 결제 시각")
    return missing


def rule_evidence(info: ExtractedInformation, text: str) -> list[str]:
    items = list(BASE_EVIDENCE)
    if info.account_number or info.contact:
        items.append("상대방 계좌번호와 연락처 기록")
    if re.search(r"https?://|링크", text):
        items.append("상대방이 보낸 링크 주소와 접속 화면 캡처")
    if action_plan.CARD_PHISHING.search(text):
        items.append("카드사 앱의 승인 내역과 결제 내역 캡처")
    return items


def _summary(req: AnalyzeRequest, info: ExtractedInformation, factors: list[SuspiciousFactor]) -> str:
    where = f"{info.platform} 중고거래" if info.platform else "중고거래"
    how_much = f"{req.amount:,}원" if req.amount is not None else "금액 미확인"
    how = f", {info.transaction_method}" if info.transaction_method else ""
    parts = [f"{where}에서 발생한 피해({how_much}{how})로 정리했습니다."]
    desc = re.sub(r"\s+", " ", req.description)
    parts.append("입력 내용: " + (desc if len(desc) <= 120 else desc[:120] + "…"))
    if factors:
        parts.append("입력에서 확인할 표현: " + ", ".join(f.title for f in factors) + ".")
    else:
        parts.append("입력 내용에서 뚜렷한 의심 정황을 찾지 못했습니다. 대화 내용을 추가하면 더 정확히 정리할 수 있습니다.")
    return " ".join(parts)


def analyze_rule_based(req: AnalyzeRequest) -> tuple[ExtractedInformation, LLMAnalysis]:
    """LLM 결과와 같은 모양(LLMAnalysis)으로 규칙 기반 결과를 만든다."""
    info = extractor.extract(req)
    text = extractor.source_text(req)
    factors = rule_suspicious([x for x in (req.description, req.chat_history or "", req.counterparty_info or "") if x])
    result = LLMAnalysis.model_construct(
        summary=_summary(req, info, factors),
        suspicious_factors=factors,
        extracted_information=None,
        missing_information=rule_missing(req, info),
        evidence_checklist=rule_evidence(info, text),
        additional_steps=[],
        after_payment_situation=None,
    )
    return info, result


def merge_extracted(req: AnalyzeRequest, rule: ExtractedInformation, ai: LLMAnalysis) -> ExtractedInformation:
    """사용자 입력값 > 입력에 실제로 있는 LLM 추출값 > 규칙 추출값 순으로 합친다."""
    text = extractor.source_text(req)
    e = ai.extracted_information

    def verified(value: Optional[str]) -> Optional[str]:
        return value.strip() if value and extractor.appears_in(value.strip(), text) else None

    return ExtractedInformation(
        amount=req.amount,
        transaction_date=rule.transaction_date,
        transaction_method=verified(e.transaction_method) or rule.transaction_method,
        account_number=verified(e.account_number) or rule.account_number,
        counterparty_name=verified(e.counterparty_name) or rule.counterparty_name,
        platform=req.platform or verified(e.platform) or rule.platform,
        contact=verified(e.contact) or rule.contact,
    )


RuleAnalyzer = Callable[[AnalyzeRequest], tuple[ExtractedInformation, LLMAnalysis]]
ANALYZERS: dict[str, RuleAnalyzer] = {"used_goods": analyze_rule_based}


async def analyze(req: AnalyzeRequest, fraud_type_code: str) -> AnalyzeResponse:
    rule_info, rule_result = ANALYZERS[fraud_type_code](req)
    mode, notice = "rule_based", None
    result, info = rule_result, rule_info

    if llm.is_enabled():
        try:
            ai = await llm.analyze_with_llm(req)
            result, info, mode = ai, merge_extracted(req, rule_info, ai), "llm"
            if not result.evidence_checklist:
                result.evidence_checklist = rule_result.evidence_checklist
        except Exception as e:
            log.warning("LLM 분석 실패, 규칙 기반으로 대체: %s", type(e).__name__)
            notice = "AI 분석을 일시적으로 사용할 수 없어 기본 분석 결과를 보여드립니다."

    extra = [(s.title, s.description) for s in result.additional_steps]
    evidence=list(dict.fromkeys(item.strip() for item in result.evidence_checklist if isinstance(item,str) and item.strip()))
    guides = guide.with_extra_steps(fraud_type_code, extra)
    return AnalyzeResponse(
        summary=result.summary,
        suspicious_factors=result.suspicious_factors,
        extracted_information=info,
        missing_information=result.missing_information,
        evidence_checklist=evidence,
        response_guide=guides,
        statement_draft=report.build_statement(req, info, result.after_payment_situation),
        analysis_mode=mode,
        notice=notice,
        action_plan=action_plan.build_action_plan(req, info, guides),
    )
