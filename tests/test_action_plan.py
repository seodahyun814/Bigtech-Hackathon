"""신고 준비 현황(action_plan) 테스트. LLM 없이 실행된다."""
import os

os.environ["LLM_MODE"] = "off"

from fastapi.testclient import TestClient  # noqa: E402

from backend.main import app  # noqa: E402

client = TestClient(app)

# README 예시와 같은 입력(계좌번호 없음)
SAMPLE = {
    "fraud_type": "중고거래 사기",
    "incident_date": "2026-12-05",
    "amount": 150000,
    "counterparty_info": "판매자 계정: good-deal24 / 연락처: 010-1234-5678",
    "description": "가상마켓에서 판매자가 안전결제가 안 된다며 계좌이체를 요청했습니다. 150,000원을 입금한 뒤 답장이 끊겼습니다.",
    "chat_history": "판매자: 지금 입금하시면 바로 보내드려요.\n나: 150,000원 입금했습니다.\n판매자: (이후 답장 없음)",
}


def _plan(payload):
    r = client.post("/api/analyze", json=payload)
    assert r.status_code == 200
    return r.json()["action_plan"]


def test_readiness_counts_and_missing_account():
    plan = _plan(SAMPLE)
    assert (plan["ready_count"], plan["input_total"]) == (5, 6)
    assert plan["headline"] == "신고에 필요한 정보 6개 중 5개 확인 · 남은 정보: 상대방 수취 계좌번호"
    status = {i["id"]: i["status"] for i in plan["readiness"]}
    assert status["account"] == "missing"
    assert status["transfer_receipt"] == status["id_card"] == "prepare"
    missing = next(i for i in plan["readiness"] if i["id"] == "account")
    assert "이체확인증" in missing["how_to"]


def test_actions_use_case_values_and_are_ordered():
    plan = _plan(SAMPLE)
    whens = [a["when"] for a in plan["next_actions"]]
    assert whens == sorted(whens, key=["지금 바로", "오늘 안에", "신고 후"].index)
    bank = plan["next_actions"][0]
    assert "2026-12-05에 150,000원을 송금한 건" in bank["detail"]
    assert "가상마켓" in plan["next_actions"][1]["title"]
    assert "'good-deal24'" in plan["next_actions"][1]["detail"]
    assert any(a["source_url"] and "ecrm.police.go.kr" in a["source_url"] for a in plan["next_actions"])


def test_sensitive_values_are_masked():
    payload = {**SAMPLE, "counterparty_info": SAMPLE["counterparty_info"] + " / 계좌: 국민 123456-01-234567"}
    plan = _plan(payload)
    body = str(plan)
    assert "123456-01-234567" not in body and "010-1234-5678" not in body
    assert plan["ready_count"] == 6
    account = next(i for i in plan["readiness"] if i["id"] == "account")
    assert account["value"] == "123••••67"


def test_sparse_input_still_gives_concrete_next_steps():
    plan = _plan({"fraud_type": "중고거래 사기", "description": "물건을 못 받았어요"})
    assert plan["ready_count"] == 0
    assert len(plan["next_actions"]) == 5
    assert "이체확인증으로 받는 계좌를 확인" in plan["next_actions"][0]["detail"]


def test_user_entered_platform_is_used():
    payload = {**SAMPLE, "description": "판매자가 계좌이체를 요청해 송금했는데 답장이 끊겼습니다.", "platform": "번개장터"}
    data = client.post("/api/analyze", json=payload).json()
    assert data["extracted_information"]["platform"] == "번개장터"
    assert "번개장터" in data["action_plan"]["next_actions"][1]["title"]


# 번개장터 실제 기기 테스트 대화: 송금 없이 가짜 결제 링크에 카드 정보를 넣게 한 사건
CARD_CASE = {
    "fraud_type": "중고거래 사기",
    "incident_date": "2026-12-13",
    "amount": 50000,
    "counterparty_info": "번개장터 닉네임: 마네21",
    "description": "번개장터에서 마네21한테 사기당했어요",
    "chat_history": "[상대] 넵 근데 결제는 제가 보내는 링크에서 해주셔야 돼요\n[나] 왜요??\n"
                    "[상대] 제가 오류 땜에 번개장터 결제를 확인할 수가 없어서요\n[상대] 링크에 카드 정보만 입력하시면 돼여",
}


def test_card_link_case_tells_to_call_card_company_not_bank():
    plan = _plan(CARD_CASE)
    titles = [a["title"] for a in plan["next_actions"]]
    assert titles[0] == "카드사에 전화해 카드 정지 요청"
    assert "송금한 은행 고객센터에 전화" not in titles
    ids = {i["id"] for i in plan["readiness"]}
    assert {"payment_link", "card_history"} <= ids and not {"account", "transfer_receipt"} & ids
    assert "계좌" not in plan["headline"]
    ecrm = next(a for a in plan["next_actions"] if a["title"].startswith("ECRM"))
    assert "카드 승인 내역" in ecrm["detail"] and ecrm["source_url"]


def test_card_link_plus_transfer_keeps_both_steps():
    plan = _plan({**CARD_CASE, "chat_history": CARD_CASE["chat_history"] + "\n[나] 50,000원 입금했어요"})
    titles = [a["title"] for a in plan["next_actions"]]
    assert titles[:2] == ["카드사에 전화해 카드 정지 요청", "송금한 은행 고객센터에 전화"]
