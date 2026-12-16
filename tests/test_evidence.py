"""안드로이드 앱 증거 추출 API(/api/evidence/extract) 테스트. LLM 호출 없이 실행된다."""
import hashlib
import json
import os

os.environ["LLM_MODE"] = "off"

from fastapi.testclient import TestClient  # noqa: E402

from backend.main import app  # noqa: E402
from backend.schemas.evidence import EvidenceNote, ImageTranscript, LLMExtraction  # noqa: E402
from backend.services import evidence, llm  # noqa: E402

client = TestClient(app)

# 실제 JPEG 머리(FF D8 FF)로 시작하는 작은 가짜 이미지
JPEG = b"\xff\xd8\xff\xe0" + b"fake-jpeg-body" * 10
JPEG2 = b"\xff\xd8\xff\xe0" + b"another-image" * 10


def sha(b: bytes) -> str:
    return hashlib.sha256(b).hexdigest()


def manifest(**over):
    m = {
        "schema_version": 1,
        "case_id": "c_test",
        "voice_note": None,
        "fraud_type": "used_goods",
        "items": [
            {
                "id": "i1",
                "kind": "chat_scroll",
                "source_app": "com.towneers.www",
                "source_label": "당근",
                "images": [{"file": "captures/0001.jpg", "sha256": sha(JPEG)}],
                "chat": {
                    "title": "아이패드 미니 6 팝니다",
                    "counterpart": "판매왕123",
                    "messages": [
                        {"side": "other", "text": "안전결제는 안 돼요. 계좌로 보내주세요", "time_label": "오후 3:12", "date_label": "2026년 12월 5일"},
                        {"side": "other", "text": "국민 123456-01-234567 판매왕 입니다", "time_label": "오후 3:13"},
                        {"side": "me", "text": "45만원 입금했습니다", "time_label": "오후 3:20"},
                        {"side": "me", "text": "언제 보내주시나요?", "time_label": "오후 9:00", "date_label": "2026년 12월 6일"},
                    ],
                },
            },
            {
                "id": "i2",
                "kind": "single_screen",
                "source_app": "com.towneers.www",
                "source_label": "당근",
                "images": [{"file": "captures/0002.jpg", "sha256": sha(JPEG2)}],
                "screen_text": ["판매왕123", "매너온도 36.5"],
            },
        ],
    }
    m.update(over)
    return m


def post(m, files=None):
    files = files if files is not None else [
        ("files", ("captures/0001.jpg", JPEG, "image/jpeg")),
        ("files", ("captures/0002.jpg", JPEG2, "image/jpeg")),
    ]
    return client.post("/api/evidence/extract", data={"manifest": json.dumps(m, ensure_ascii=False)}, files=files)


def test_rule_based_draft_from_collected_chat():
    r = post(manifest())
    assert r.status_code == 200, r.text
    body = r.json()
    d = body["draft"]
    assert body["extraction_mode"] == "rule_based"
    assert d["amount"] == 450000
    assert d["incident_date"] == "2026-12-05"  # 입금 메시지는 날짜 구분선 아래라 앞 날짜를 이어받는다
    assert d["platform"] == "당근마켓"
    assert "당근 닉네임: 판매왕123" in d["counterparty_info"]
    assert "123456-01-234567" in d["counterparty_info"]
    assert "[상대] 안전결제는 안 돼요. 계좌로 보내주세요 (2026년 12월 5일 오후 3:12)" in d["chat_history"]
    assert "[나] 45만원 입금했습니다" in d["chat_history"]
    assert "=== 당근 화면 ===" in d["chat_history"]
    assert body["field_sources"]["amount"] == "i1"
    assert {n["item_id"] for n in body["evidence"]} == {"i1", "i2"}
    assert body["warnings"] == []


def test_draft_goes_straight_into_analyze():
    draft = post(manifest()).json()["draft"]
    r = client.post("/api/analyze", json=draft)
    assert r.status_code == 200, r.text
    plan = r.json()["action_plan"]
    ready = {x["id"] for x in plan["readiness"] if x["status"] == "ready"}
    assert {"amount", "date", "account", "counterparty", "platform", "chat"} <= ready


def test_excluded_items_and_their_files_are_ignored():
    m = manifest()
    m["items"][1]["excluded"] = True
    body = post(m).json()
    assert "당근 화면" not in body["draft"]["chat_history"]
    assert {n["item_id"] for n in body["evidence"]} == {"i1"}
    assert any("송금 화면 캡처가 없어요" in w for w in body["warnings"])


def test_hash_mismatch_missing_and_fake_image_warn():
    m = manifest()
    m["items"][0]["images"][0]["sha256"] = "0" * 64
    files = [("files", ("captures/0002.jpg", b"not an image", "image/jpeg"))]
    body = post(m, files).json()
    text = " ".join(body["warnings"])
    assert "0001.jpg 이(가) 전송되지 않았어요" in text
    assert "0002.jpg 은(는) 이미지 파일이 아니어서" in text

    m = manifest()
    m["items"][0]["images"][0]["sha256"] = "0" * 64
    assert any("해시가 수집 기록과 달라요" in w for w in post(m).json()["warnings"])


def test_capture_blocked_screen_is_reported():
    m = manifest()
    m["items"][1]["images"][0]["capture_blocked"] = True
    assert any("캡처할 수 없었어요" in w for w in post(m).json()["warnings"])


def test_kakao_export_mobile_and_pc_formats():
    mobile = (
        "판매왕123 님과 카카오톡 대화\n저장한 날짜 : 2026-12-07 09:20:11\n\n"
        "2026년 12월 5일 오후 3:12\n"
        "2026년 12월 5일 오후 3:12, 판매왕123 : 선입금 해주시면 바로 보내요\n"
        "2026년 12월 5일 오후 3:20, 나 : 450,000원 송금했어요\n둘째 줄\n"
    )
    lines = evidence.parse_kakao_export(mobile)
    assert [(x.sender, x.date_label, x.time_label) for x in lines] == [
        ("판매왕123", "2026년 12월 5일", "오후 3:12"),
        ("나", "2026년 12월 5일", "오후 3:20"),
    ]
    assert lines[1].text == "450,000원 송금했어요\n둘째 줄"

    pc = "--------------- 2026년 12월 5일 금요일 ---------------\n[판매왕123] [오후 3:12] 계좌로 보내주세요\n"
    assert [(x.sender, x.text, x.date_label) for x in evidence.parse_kakao_export(pc)] == [("판매왕123", "계좌로 보내주세요", "2026년 12월 5일")]

    raw = mobile.encode("utf-8")
    m = manifest(items=[{"id": "k1", "kind": "kakao_export", "file": "imports/kakao.txt", "sha256": sha(raw)}])
    body = post(m, [("files", ("imports/kakao.txt", raw, "text/plain"))]).json()
    assert body["draft"]["amount"] == 450000
    assert body["draft"]["incident_date"] == "2026-12-05"
    assert "[판매왕123] 선입금 해주시면 바로 보내요 (2026년 12월 5일 오후 3:12)" in body["draft"]["chat_history"]


def test_long_chat_is_cut_in_the_middle_with_warning():
    msgs = [{"side": "other", "text": f"메시지 {i} " + "가" * 50} for i in range(600)]
    m = manifest(items=[{"id": "i1", "kind": "chat_scroll", "chat": {"messages": msgs}}])
    body = post(m, []).json()
    assert len(body["draft"]["chat_history"]) <= 20000
    assert "중간 생략" in body["draft"]["chat_history"]
    assert "메시지 599" in body["draft"]["chat_history"]
    assert any("대화가 길어" in w for w in body["warnings"])


def test_invalid_manifest_and_limits():
    r = client.post("/api/evidence/extract", data={"manifest": "{not json"})
    assert r.status_code == 422 and r.json()["error"]["code"] == "INVALID_MANIFEST"
    r = client.post("/api/evidence/extract", data={"manifest": json.dumps({"schema_version": 1, "case_id": "x", "items": []})})
    assert r.status_code == 422
    many = [("files", (f"f{i}.jpg", JPEG, "image/jpeg")) for i in range(41)]
    r = post(manifest(), many)
    assert r.status_code == 413 and r.json()["error"]["code"] == "PAYLOAD_TOO_LARGE"
    big = [("files", ("captures/0001.jpg", b"\xff\xd8\xff" + b"0" * (2 * 1024 * 1024), "image/jpeg"))]
    assert post(manifest(), big).status_code == 413


def test_llm_values_are_verified_against_collected_text(monkeypatch):
    seen = {}

    async def fake(m, c):
        seen["images"] = [x[1] for x in c.llm_images]
        return LLMExtraction(
            description="판매자가 안전결제를 거부하고 계좌이체를 요구해 45만원을 보냈으나 이후 연락이 없습니다.",
            incident_date="2026-12-09",  # 자료에 없는 날짜 → 버림
            amount_won=990000,  # 자료에 없는 금액 → 버림
            counterparty_info="가짜닉네임",
            platform="번개장터",  # 자료에 없는 플랫폼 → 무시 (규칙값 유지)
            image_transcripts=[ImageTranscript(item_id="g1", file="captures/0003.jpg", lines=["[상대] 택배는 내일 보낼게요"])],
            evidence=[EvidenceNote(item_id="i1", label="판매자와의 당근 채팅", why="계좌이체 요구가 담김"), EvidenceNote(item_id="zz", label="없는 항목", why="-")],
        )

    monkeypatch.setattr(llm, "is_enabled", lambda: True)
    monkeypatch.setattr(evidence, "llm_extract", fake)
    m = manifest()
    m["items"].append({"id": "g1", "kind": "gallery_image", "images": [{"file": "captures/0003.jpg"}]})
    files = [
        ("files", ("captures/0001.jpg", JPEG, "image/jpeg")),
        ("files", ("captures/0002.jpg", JPEG2, "image/jpeg")),
        ("files", ("captures/0003.jpg", JPEG + b"3", "image/jpeg")),
    ]
    body = post(m, files).json()
    d = body["draft"]
    assert body["extraction_mode"] == "llm"
    assert seen["images"] == ["captures/0003.jpg"]  # 글자를 읽은 캡처는 AI에 보내지 않는다
    assert d["amount"] == 450000 and d["incident_date"] == "2026-12-05" and d["platform"] == "당근마켓"
    assert "가짜닉네임" not in d["counterparty_info"]
    assert d["description"].startswith("판매자가 안전결제를 거부")
    assert "이미지에서 읽은 내용 (g1 captures/0003.jpg)" in d["chat_history"]
    labels = {n["item_id"]: n["label"] for n in body["evidence"]}
    assert labels["i1"] == "판매자와의 당근 채팅" and "zz" not in labels


def test_llm_failure_falls_back_to_rule_based(monkeypatch):
    async def boom(m, c):
        raise llm.LLMError("timeout")

    monkeypatch.setattr(llm, "is_enabled", lambda: True)
    monkeypatch.setattr(evidence, "llm_extract", boom)
    body = post(manifest()).json()
    assert body["extraction_mode"] == "rule_based"
    assert body["draft"]["amount"] == 450000
    assert any("AI 정리를 일시적으로" in w for w in body["warnings"])


def test_screen_text_drops_app_buttons():
    """당근 프로필 화면에 함께 읽힌 버튼 이름·구분점은 신고 자료에 넣지 않는다."""
    m = manifest()
    m["items"][1]["screen_text"] = ["미용실머핀왕자", "·", "매너온도", "36.5°C", "위로 이동", "프로필", "공유하기", "판매물품 1"]
    chat = post(m).json()["draft"]["chat_history"]
    screen = chat.split("=== 당근 화면 ===")[1]
    assert "미용실머핀왕자" in screen and "36.5°C" in screen and "판매물품 1" in screen
    for junk in ("위로 이동", "공유하기", "\n·\n", "\n프로필"):
        assert junk not in screen
