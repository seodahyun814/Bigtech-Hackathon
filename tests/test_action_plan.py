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
