"""Question generation excludes known, answered, and irrelevant topics."""
from types import SimpleNamespace

from fastapi.testclient import TestClient

from backend.main import app
from backend.schemas.analysis import FollowupSelection
from backend.services import followup

client = TestClient(app)


def test_question_filters_and_uses_anthropic(monkeypatch):
    sent = {}
    class Messages:
        async def parse(self, **kwargs):
            sent.update(kwargs)
            return SimpleNamespace(stop_reason='end_turn', parsed_output=FollowupSelection(topics=['account', 'delivery', 'last_contact', 'last_contact']))
    monkeypatch.setattr(followup.llm, 'is_enabled', lambda: True)
    monkeypatch.setattr(followup.llm, '_get_client', lambda: SimpleNamespace(messages=Messages()))
    body={'case': {'description':'계좌이체로 송금했습니다. 물건을 받지 못했습니다.', 'counterparty_info':'계좌: 123456-01-234567'}, 'excluded': []}
    r=client.post('/api/followup-questions', json=body)
    assert r.status_code == 200
    assert [q['id'] for q in r.json()['questions']] == ['last_contact']
    assert sent['output_format'] is FollowupSelection


def test_no_repeat_on_skip_or_no_payment(monkeypatch):
    class Messages:
        async def parse(self, **kwargs):
            return SimpleNamespace(stop_reason='end_turn', parsed_output=FollowupSelection(topics=['account', 'last_contact', 'refund_request']))
    monkeypatch.setattr(followup.llm, 'is_enabled', lambda: True)
    monkeypatch.setattr(followup.llm, '_get_client', lambda: SimpleNamespace(messages=Messages()))
    r=client.post('/api/followup-questions', json={'case': {'description':'판매자와 거래에 대해 문의했습니다.'}, 'excluded':['last_contact']})
    assert r.status_code == 200
    assert [q['id'] for q in r.json()['questions']] == ['refund_request']


def test_missing_key_and_failed_request(monkeypatch):
    monkeypatch.setattr(followup.llm, 'is_enabled', lambda: False)
    body={'case': {'description':'상품을 주문했습니다.'}}
    assert client.post('/api/followup-questions', json=body).status_code == 503
    class Messages:
        async def parse(self, **kwargs): raise RuntimeError('failed')
    monkeypatch.setattr(followup.llm, 'is_enabled', lambda: True)
    monkeypatch.setattr(followup.llm, '_get_client', lambda: SimpleNamespace(messages=Messages()))
    assert client.post('/api/followup-questions', json=body).json()['error']['code']=='LLM_FAILED'
