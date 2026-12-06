"""External search does not disclose case data and reports missing or failed services."""
from fastapi.testclient import TestClient
import httpx
import pytest
from backend.main import app
from backend.services import external_verification as service

client = TestClient(app)


def test_external_not_configured(monkeypatch):
    monkeypatch.delenv('TAVILY_API_KEY', raising=False)
    body = client.post('/api/external-verification').json()
    assert body['search_status'] == 'NOT_RUN'
    assert body['verification_status'] == 'NOT_RUN'
    assert not body['sources']


def test_external_search_uses_fixed_query(monkeypatch):
    captured = {}
    class Response:
        def raise_for_status(self): pass
        def json(self):
            return {'results': [{'url': 'https://ecrm.police.go.kr/minwon/main', 'title': '신고 안내', 'content': '공식 안내'}, {'url': 'https://127.0.0.1/private', 'title': 'bad'}]}
    class FakeClient:
        def __init__(self, **kwargs): pass
        async def __aenter__(self): return self
        async def __aexit__(self, *args): pass
        async def post(self, url, **kwargs):
            captured.update(kwargs['json'])
            return Response()
    monkeypatch.setenv('TAVILY_API_KEY', 'test')
    monkeypatch.setattr(service.httpx, 'AsyncClient', FakeClient)
    monkeypatch.setattr(service.llm, 'is_enabled', lambda: False)
    result = client.post('/api/external-verification', json={'description': '개인정보 비밀'}).json()
    assert captured['query'] == service.QUERY
    assert '개인정보 비밀' not in str(captured)
    assert result['search_status'] == 'SUCCESS'
    assert result['verification_status'] == 'NOT_RUN'
    assert len(result['sources']) == 1


def test_guide_is_curated():
    data = client.get('/api/guides').json()
    assert len(data) == 4
    assert data[0]['source'] == '국가법령정보센터'
    assert all('127.0.0.1' not in (x['source_url'] or '') for x in data)


def test_search_failure_is_not_no_results(monkeypatch):
    class FakeClient:
        def __init__(self, **kwargs): pass
        async def __aenter__(self): return self
        async def __aexit__(self, *args): pass
        async def post(self, url, **kwargs):
            raise httpx.ConnectError('unavailable')
    monkeypatch.setenv('TAVILY_API_KEY', 'test')
    monkeypatch.setattr(service.httpx, 'AsyncClient', FakeClient)
    result = client.post('/api/external-verification').json()
    assert result['search_status'] == 'FAILED'
    assert result['verification_status'] == 'NOT_RUN'


@pytest.mark.parametrize('failure', ['401', '429', 'timeout'])
def test_search_auth_rate_limit_and_timeout(monkeypatch, failure):
    class FakeClient:
        def __init__(self, **kwargs): pass
        async def __aenter__(self): return self
        async def __aexit__(self, *args): pass
        async def post(self, url, **kwargs):
            request = httpx.Request('POST', url)
            if failure == 'timeout':
                raise httpx.ReadTimeout('timeout', request=request)
            return httpx.Response(int(failure), request=request)
    monkeypatch.setenv('TAVILY_API_KEY', 'test')
    monkeypatch.setattr(service.httpx, 'AsyncClient', FakeClient)
    result = client.post('/api/external-verification').json()
    assert result['search_status'] == 'FAILED'
    assert result['verification_status'] == 'NOT_RUN'


@pytest.mark.parametrize('empty', [True, False])
def test_no_results_and_claude_failure(monkeypatch, empty):
    class Response:
        def raise_for_status(self): pass
        def json(self):
            return {'results': [] if empty else [{'url': 'https://ecrm.police.go.kr/minwon/main', 'title': '안내', 'content': '공개 자료'}]}
    class FakeClient:
        def __init__(self, **kwargs): pass
        async def __aenter__(self): return self
        async def __aexit__(self, *args): pass
        async def post(self, url, **kwargs): return Response()
    class FailedMessages:
        async def parse(self, **kwargs): raise RuntimeError('simulated')
    class FailedClaude:
        messages = FailedMessages()
    monkeypatch.setenv('TAVILY_API_KEY', 'test')
    monkeypatch.setattr(service.httpx, 'AsyncClient', FakeClient)
    monkeypatch.setattr(service.llm, 'is_enabled', lambda: True)
    monkeypatch.setattr(service.llm, '_get_client', lambda: FailedClaude())
    result = client.post('/api/external-verification').json()
    assert result['search_status'] == ('NO_RESULTS' if empty else 'SUCCESS')
    assert result['verification_status'] == ('NOT_RUN' if empty else 'FAILED')
    assert not result['findings']


def test_irrelevant_results_and_second_search(monkeypatch):
    from types import SimpleNamespace
    requests = []
    first = [
        {'url':'https://ecrm.police.go.kr/minwon/main', 'title':'사이버범죄 신고', 'content':'온라인 신고'},
        {'url':'https://www.law.go.kr/precInfoP.do?id=1', 'title':'뇌물 공여 관련 판례', 'content':'형사 사건 판결'},
        {'url':'https://evil.example/data', 'title':'중고거래 사기 신고', 'content':'중고거래 사기 신고'},
    ]
    second = [
        {'url':'https://ecrm.police.go.kr/minwon/main', 'title':'사이버범죄 신고', 'content':'온라인 신고'},
        {'url':'https://www.police.go.kr/a;jsessionid=test?item=1', 'title':'중고거래 사기 신고 증거', 'content':'거래 피해 신고 증거'},
        {'url':'https://www.law.go.kr/precInfoP.do?id=2', 'title':'뇌물 판결', 'content':'뇌물 관련'},
    ]
    class Response:
        def __init__(self, rows): self.rows=rows
        def raise_for_status(self): pass
        def json(self): return {'results':self.rows}
    class FakeClient:
        def __init__(self, **kwargs): pass
        async def __aenter__(self): return self
        async def __aexit__(self, *args): pass
        async def post(self, url, **kwargs):
            requests.append(kwargs['json'])
            return Response(first if len(requests)==1 else second)
    class Messages:
        async def parse(self, **kwargs):
            comparison = service.Comparison(findings=[service.Finding(title='검토',explanation='참고',source_ids=['s1'],open_questions=[])], followup_topic='evidence')
            return SimpleNamespace(stop_reason='end_turn', parsed_output=comparison)
    monkeypatch.setenv('TAVILY_API_KEY', 'test')
    monkeypatch.setattr(service.httpx, 'AsyncClient', FakeClient)
    monkeypatch.setattr(service.llm, 'is_enabled', lambda: True)
    monkeypatch.setattr(service.llm, '_get_client', lambda: SimpleNamespace(messages=Messages()))
    result = client.post('/api/external-verification', json={'description':'민감정보를 검색어로 보내지 않음'}).json()
    assert [r['query'] for r in requests]==[service.QUERY,service.FOLLOWUP_QUERIES['evidence']]
    assert '민감정보' not in str(requests)
    assert result['search_status']=='SUCCESS' and result['followup_search_status']=='SUCCESS'
    assert len(result['sources'])==2
    assert result['sources'][1]['stage']=='followup'
    assert ';jsessionid' not in result['sources'][1]['url']
    assert result['findings'][0]['source_ids']==['s1']


def test_second_search_failure_preserves_first_results(monkeypatch):
    from types import SimpleNamespace
    class Response:
        def raise_for_status(self): pass
        def json(self): return {'results':[{'url':'https://ecrm.police.go.kr/minwon/main','title':'신고 안내','content':'안내'}]}
    class FakeClient:
        calls=0
        def __init__(self, **kwargs): pass
        async def __aenter__(self): return self
        async def __aexit__(self, *args): pass
        async def post(self, url, **kwargs):
            FakeClient.calls+=1
            if FakeClient.calls==2: raise httpx.ReadTimeout('timeout')
            return Response()
    class Messages:
        async def parse(self, **kwargs):
            return SimpleNamespace(stop_reason='end_turn',parsed_output=service.Comparison(findings=[service.Finding(title='검토',explanation='참고',source_ids=['s1'],open_questions=[])],followup_topic='report'))
    monkeypatch.setenv('TAVILY_API_KEY', 'test')
    monkeypatch.setattr(service.httpx, 'AsyncClient', FakeClient)
    monkeypatch.setattr(service.llm, 'is_enabled', lambda: True)
    monkeypatch.setattr(service.llm, '_get_client', lambda: SimpleNamespace(messages=Messages()))
    result=client.post('/api/external-verification').json()
    assert result['search_status']=='SUCCESS' and result['followup_search_status']=='FAILED'
    assert result['verification_status']=='PARTIAL' and len(result['sources'])==1 and len(result['findings'])==1
