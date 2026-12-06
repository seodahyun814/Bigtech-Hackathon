from fastapi.testclient import TestClient
from backend.main import app

client=TestClient(app)

def test_scenarios_and_unmasked_api(monkeypatch):
    monkeypatch.setenv('LLM_MODE','off')
    descriptions=[
        '판매자와 거래를 협의했습니다. 10만원을 송금했습니다. 물품을 받지 못했습니다. 이후 연락이 끊겼습니다.',
        '광고에는 새 제품이라고 했지만 중고 제품을 받았습니다.',
        '물품 배송이 지연되고 있지만 판매자와 연락이 유지됩니다.',
    ]
    for description in descriptions:
        r=client.post('/api/analyze',json={'fraud_type':'중고거래 사기','description':description,'amount':100000,'counterparty_info':'계좌: 123456-01-234567'})
        assert r.status_code==200
        data=r.json()
        assert data['analysis_mode']=='rule_based'
        assert data['extracted_information']['account_number']=='123456-01-234567'
        assert data['summary'] and data['response_guide'] and data['statement_draft']
        if '연락이 유지' in description:
            assert not any(f['title']=='입금 후 연락 두절' for f in data['suspicious_factors'])

def test_endpoint_does_not_persist_case():
    assert client.get('/api/cases').status_code==404
