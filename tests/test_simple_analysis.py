from types import SimpleNamespace
import pytest
from fastapi.testclient import TestClient
from backend.main import app
from backend.services import simple_analysis as service

client=TestClient(app)

@pytest.mark.parametrize('label,code,text',[
 ('전세사기','jeonse','임대인에게 보증금 반환을 요청했습니다.'),
 ('취업사기','employment','교육비를 요구받고 송금했습니다.'),
 ('투자사기','investment','투자금을 송금한 뒤 출금을 요청했습니다.'),
 ('로맨스스캠','romance','온라인 상대방이 돈을 요청했습니다.'),
 ('대출사기','loan','대출 보증료를 송금했습니다.'),
])
def test_simple_types_use_fixed_checklist_and_one_llm(monkeypatch,label,code,text):
    calls=[]
    class Messages:
        async def parse(self,**kwargs):
            calls.append(kwargs)
            result=service.SimpleOutput(events=[service.Event(quote=text,date=''),service.Event(quote='입력에 없는 사건',date='')],evidence=[service.EvidenceJudgment(index=0,status='collected',quote='입력에 없는 확보 증거')],questions=['언제 발생했나요?'])
            return SimpleNamespace(stop_reason='end_turn',parsed_output=result)
    monkeypatch.setattr(service.llm,'is_enabled',lambda:True)
    monkeypatch.setattr(service.llm,'_get_client',lambda:SimpleNamespace(messages=Messages()))
    monkeypatch.delenv('TAVILY_API_KEY',raising=False)
    response=client.post('/api/analyze',json={'fraud_type':label,'description':text})
    assert response.status_code==200
    data=response.json()
    assert data['analysis_mode']=='simple' and data['evidence_checklist']==service.CHECKLISTS[code]
    assert len(calls)==1 and len(data['simple_analysis']['events'])==1
    assert data['simple_analysis']['events'][0]['content']==text
    assert all(x['status']=='unknown' for x in data['simple_analysis']['evidence'])
    assert len(data['missing_information'])<=3 and not data['response_guide']
    assert data['simple_analysis']['external']['status']=='not_run'

def test_simple_failure_does_not_fabricate_result(monkeypatch):
    monkeypatch.setattr(service.llm,'is_enabled',lambda:False)
    response=client.post('/api/analyze',json={'fraud_type':'대출사기','description':'선입금을 요청받았습니다.'})
    assert response.status_code==503

def test_search_failure_and_empty_are_distinct(monkeypatch):
    sent=[]
    class FakeResponse:
        def raise_for_status(self): pass
        def json(self): return {'results':[]}
    class FakeClient:
        def __init__(self,**kwargs): pass
        async def __aenter__(self): return self
        async def __aexit__(self,*args): pass
        async def post(self,*args,**kwargs): sent.append(kwargs['json']); return FakeResponse()
    monkeypatch.setenv('TAVILY_API_KEY','test')
    monkeypatch.setattr(service.httpx,'AsyncClient',FakeClient)
    import asyncio
    assert asyncio.run(service.official_sources('jeonse'))['status']=='no_results'
    assert sent[0]['query']==service.QUERIES['jeonse'] and '사건 원문' not in str(sent)
    async def fail(*args,**kwargs): raise service.httpx.ConnectError('fail')
    monkeypatch.setattr(FakeClient,'post',fail)
    assert asyncio.run(service.official_sources('jeonse'))['status']=='failed'

def test_evidence_status_requires_matching_item_and_explicit_status(monkeypatch):
    text='임대차계약서를 보관하고 있습니다. 등기부등본은 없습니다.'
    class Messages:
        async def parse(self,**kwargs):
            return SimpleNamespace(stop_reason='end_turn',parsed_output=service.SimpleOutput(events=[],questions=[],evidence=[
                service.EvidenceJudgment(index=0,status='collected',quote='임대차계약서를 보관하고 있습니다.'),
                service.EvidenceJudgment(index=1,status='collected',quote='임대차계약서를 보관하고 있습니다.'),
                service.EvidenceJudgment(index=2,status='missing',quote='등기부등본은 없습니다.'),
            ]))
    monkeypatch.setattr(service.llm,'is_enabled',lambda:True)
    monkeypatch.setattr(service.llm,'_get_client',lambda:SimpleNamespace(messages=Messages()))
    monkeypatch.delenv('TAVILY_API_KEY',raising=False)
    data=client.post('/api/analyze',json={'fraud_type':'전세사기','description':text}).json()
    assert [x['status'] for x in data['simple_analysis']['evidence'][:3]]==['collected','unknown','missing']

def test_repeated_quotes_and_questions_are_not_repeated(monkeypatch):
    text='임대인에게 보증금 반환을 요청했습니다.'
    class Messages:
        async def parse(self,**kwargs):
            return SimpleNamespace(stop_reason='end_turn',parsed_output=service.SimpleOutput(events=[service.Event(quote=text,date=''),service.Event(quote='보증금 반환을 요청했습니다.',date='')],evidence=[],questions=['보증금 금액은 얼마인가요?','보증금 금액은 얼마인가요 ?', '계약 종료일은 언제인가요?']))
    monkeypatch.setattr(service.llm,'is_enabled',lambda:True)
    monkeypatch.setattr(service.llm,'_get_client',lambda:SimpleNamespace(messages=Messages()))
    monkeypatch.delenv('TAVILY_API_KEY',raising=False)
    data=client.post('/api/analyze',json={'fraud_type':'전세사기','description':text,'amount':1000000}).json()
    assert len(data['simple_analysis']['events'])==1
    assert len(data['missing_information'])==1 and '금액' not in data['missing_information'][0]
