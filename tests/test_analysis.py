"""API 테스트. LLM 호출 없이 실행된다(LLM_MODE=off, LLM 경로는 가짜 응답으로 대체).

실행(레포 루트):  python -m pytest -q
"""
import os

os.environ["LLM_MODE"] = "off"

import pytest  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402

from backend.main import app  # noqa: E402
from backend.schemas.analysis import LLMAnalysis, LLMExtracted, LLMExtraStep, SuspiciousFactor  # noqa: E402
from backend.services import llm  # noqa: E402

client = TestClient(app)

SAMPLE = {
    "fraud_type": "중고거래 사기",
    "incident_date": "2026-12-05",
    "amount": 150000,
    "counterparty_info": "판매자 계정: good-deal24 / 연락처: 010-1234-5678 / 계좌: 국민 123456-01-234567",
    "description": "가상마켓에서 판매자가 안전결제가 안 된다며 계좌이체를 요청했습니다. 150,000원을 입금한 뒤 답장이 끊겼습니다.",
    "chat_history": "판매자: 지금 입금하시면 바로 보내드려요.\n나: 150,000원 입금했습니다.\n판매자: (이후 답장 없음)",
}

FRONT_KEYS = {
    "summary", "suspicious_factors", "extracted_information", "missing_information",
    "evidence_checklist", "response_guide", "statement_draft",
}


def test_health():
    r = client.get("/health")
    assert r.status_code == 200 and r.json()["status"] == "ok"


@pytest.mark.parametrize("path", ["/", "/input", "/result", "/js/api.js", "/css/base.css"])
def test_pages_served(path):
    assert client.get(path).status_code == 200


def test_analyze_normal_case():
    r = client.post("/api/analyze", json=SAMPLE)
    assert r.status_code == 200
    data = r.json()
    assert FRONT_KEYS <= data.keys()
    assert data["analysis_mode"] == "rule_based"

    titles = {f["title"] for f in data["suspicious_factors"]}
    assert {"안전결제 대신 계좌이체 요구", "선입금 요구", "입금 후 연락 두절"} <= titles
    for f in data["suspicious_factors"]:
        assert f["explanation"]

    info = data["extracted_information"]
    assert info["amount"] == 150000
    assert info["transaction_date"] == "2026-12-05"
    assert info["transaction_method"] == "계좌이체"
    assert info["account_number"] == "123456-01-234567"
    assert info["contact"] == "010-1234-5678"
    assert info["counterparty_name"] == "good-deal24"
    assert info["platform"] == "가상마켓"

    guides = data["response_guide"]
    assert [g["step"] for g in guides] == list(range(1, len(guides) + 1))
    assert all({"step", "title", "description", "source"} <= g.keys() for g in guides)
    assert any(g["source"] != "AI 생성" for g in guides)

    assert "150,000원" in data["statement_draft"]
    assert data["evidence_checklist"]


def test_analyze_sparse_case_marks_missing_and_nulls():
    r = client.post("/api/analyze", json={"fraud_type": "중고거래 사기", "description": "물건을 못 받았어요"})
    assert r.status_code == 200
    data = r.json()
    info = data["extracted_information"]
    assert info["amount"] is None and info["account_number"] is None and info["contact"] is None
    missing = data["missing_information"]
    for item in ("거래일", "거래 금액", "상대방 정보(계정명, 연락처)", "상대방과의 대화 내용"):
        assert item in missing
    assert "[직접 입력해 주세요]" in data["statement_draft"]


def test_missing_payment_is_not_invented_and_contact_still_active():
    data=client.post('/api/analyze',json={'description':'물건을 못 받았어요. 판매자와 연락이 끊겼습니다.'}).json()
    titles=[x['title'] for x in data['suspicious_factors']]
    assert '입금 후 연락 두절' not in titles
    assert all('대금을 보냈지만' not in x['explanation'] for x in data['suspicious_factors'])
    active=client.post('/api/analyze',json={'description':'배송이 지연되고 있지만 연락은 끊기지 않고 유지됩니다.'}).json()
    assert not any('연락 두절' in x['title'] for x in active['suspicious_factors'])


def test_missing_description_returns_error_format():
    r = client.post("/api/analyze", json={**SAMPLE, "description": "   "})
    assert r.status_code == 422
    err = r.json()["error"]
    assert err["code"] == "INVALID_INPUT" and "피해 내용" in err["message"]


def test_invalid_amount():
    r = client.post("/api/analyze", json={**SAMPLE, "amount": -5})
    assert r.status_code == 422 and "거래 금액" in r.json()["error"]["message"]


def test_unsupported_fraud_type():
    r = client.post("/api/analyze", json={**SAMPLE, "fraud_type": "알 수 없는 유형"})
    assert r.status_code == 400
    assert r.json()["error"]["code"] == "UNKNOWN_FRAUD_TYPE"


def test_fraud_type_code_alias():
    assert client.post("/api/analyze", json={**SAMPLE, "fraud_type": "used_goods"}).status_code == 200


def test_guides_endpoint():
    r = client.get("/api/guides", params={"fraud_type": "used_goods"})
    assert r.status_code == 200 and len(r.json()) >= 3
    assert client.get("/api/guides", params={"fraud_type": "jeonse"}).status_code == 400


# ---- LLM 경로 (실제 API 호출 없이 가짜 응답) ----

def _fake_llm_result(account="999999-99-999999"):
    return LLMAnalysis(
        summary="안전결제 대신 계좌이체로 15만원을 보낸 뒤 연락이 끊긴 상황입니다.",
        suspicious_factors=[SuspiciousFactor(title="선입금 요구", explanation="'지금 입금하시면' 표현")],
        extracted_information=LLMExtracted(
            transaction_method="계좌이체",
            account_number=account,  # 입력에 없는 번호 → 버려져야 함
            counterparty_name="good-deal24",
            platform="가상마켓",
            contact=None,
            transaction_item=None,
        ),
        missing_information=["입금 시각"],
        evidence_checklist=["이체확인증"],
        additional_steps=[LLMExtraStep(title="플랫폼에 신고", description="가상마켓 고객센터에 계정을 신고하세요.")],
        after_payment_situation="입금 후 판매자의 답장이 없습니다.",
    )


def test_llm_path_merges_and_drops_hallucinated_values(monkeypatch):
    async def fake(_req):
        return _fake_llm_result()

    monkeypatch.setattr(llm, "is_enabled", lambda: True)
    monkeypatch.setattr(llm, "analyze_with_llm", fake)
    data = client.post("/api/analyze", json=SAMPLE).json()
    assert data["analysis_mode"] == "llm"
    # 입력에 없는 계좌번호는 버리고, 규칙 추출값(입력에 실제 있는 값)을 쓴다
    assert data["extracted_information"]["account_number"] == "123456-01-234567"
    assert data["extracted_information"]["contact"] == "010-1234-5678"
    assert all(step["source"] != "AI 생성" for step in data["response_guide"])
    assert "[사용자 진술을 참고하여 직접 입력해 주세요]" in data["statement_draft"]


def test_llm_failure_falls_back_to_rule_based(monkeypatch):
    async def boom(_req):
        raise llm.LLMError("timeout")

    monkeypatch.setattr(llm, "is_enabled", lambda: True)
    monkeypatch.setattr(llm, "analyze_with_llm", boom)
    r = client.post("/api/analyze", json=SAMPLE)
    assert r.status_code == 200
    data = r.json()
    assert data["analysis_mode"] == "rule_based" and data["notice"]


def test_llm_duplicate_evidence_and_unfounded_method_are_removed(monkeypatch):
    async def fake(_req):
        result=_fake_llm_result()
        result.evidence_checklist=['대화 내역','대화 내역',' 이체확인증 ','']
        return result
    monkeypatch.setattr(llm,'is_enabled',lambda:True)
    monkeypatch.setattr(llm,'analyze_with_llm',fake)
    data=client.post('/api/analyze',json={'description':'판매자와 거래를 문의했습니다.'}).json()
    assert data['evidence_checklist']==['대화 내역','이체확인증']
    assert data['extracted_information']['transaction_method'] is None


def test_bunjang_phishing_link_chat_flags_real_signals_not_shipping_name():
    """번개장터 실제 기기 테스트 대화: 외부 결제 링크·카드 정보 입력·플랫폼 결제 오류 핑계·할인 미끼를 잡고, 'GS반값택배'는 가격으로 보지 않는다."""
    from backend.services.analyzer import rule_suspicious
    chat = (
        "∙ 거래방법:\n  ∙ GS반값.CU알뜰택배 1,800원\n"
        "넵 근데 결제는 제가 보내는 링크에서 해주셔야 돼요\n왜요??\n"
        "제가 오류 땜에 번개장터 결제를 확인할 수가 없어서요ㅜㅠ\n"
        "링크에 카드 정보만 입력하시면 돼여\n오천원 싸게 해드릴게여"
    )
    found = {f.title: f.explanation for f in rule_suspicious([chat])}
    assert {"외부 결제 링크 전달", "카드, 개인 금융정보 입력 요구", "안전결제 대신 계좌이체 요구"} <= set(found)
    assert "반값" not in found.get("시세보다 지나치게 저렴한 가격", "")
    assert "반값" not in " ".join(found.values())
    assert rule_suspicious(["GS반값택배로 보내드릴게요"]) == []


def test_method_card_link_not_mistaken_for_cash_by_listing_text():
    """번개장터 상품 카드의 '직거래 가능'은 결제 방식이 아니다. 링크에 카드 정보를 넣게 했으면 그것을 결제 방식으로 본다."""
    from backend.services.extractor import find_method
    listing = "∙ 거래방법:\n  ∙ 일반택배 2,000원\n  ∙ 직거래 가능\n"
    assert find_method(listing + "넵 근데 결제는 제가 보내는 링크에서 해주셔야 돼요\n링크에 카드 정보만 입력하시면 돼여") == "결제 링크(카드 정보 입력)"
    assert find_method(listing) is None
    assert find_method("역삼역에서 직거래로 만나서 현금 드렸어요") == "현금(직거래)"
