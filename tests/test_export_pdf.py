from io import BytesIO
import re

import pytest
from fastapi.testclient import TestClient
from pypdf import PdfReader
from backend.services.export_pdf import mask_text

from backend.main import app

client = TestClient(app)


@pytest.fixture
def export_data():
    return {
        'payload': {'fraud_type':'중고거래 사기','incident_date':'2026-12-05','amount':150000,'counterparty_info':'계좌: 123456-01-234567, 연락처: 010-1234-5678'},
        'result': {'summary':'판매자가 물품을 보내지 않았다는 사용자 진술','extracted_information':{'account_number':'123456-01-234567','contact':'010-1234-5678'},'missing_information':['거래 게시글 URL']},
        'platform':'가상마켓',
        'events':[{'event_id':'auto-payment','date':'2026-12-05','time':'14:30','content':'송금했습니다','source':'사용자 진술','status':'CONFIRMED','evidence_ids':['evidence-0']}],
        'evidence':[{'id':'evidence-0','name':'이체확인증','type':'금융 기록','collected':True}],
        'questions':[{'id':'delivery','title':'물품을 받았나요?'}],
        'answers':{'delivery':{'status':'skipped'}},
        'procedures':[{'title':'경찰청','purpose':'신고 안내','steps':['증거를 준비합니다'],'status':'준비 중'}],
        'statement':'직접 수정한 최종 진술입니다.\n상대방 계좌는 123456-01-234567, 전화는 010-1234-5678입니다.',
    }


@pytest.mark.parametrize('kind', ['report','statement','evidence'])
def test_pdf_download_contains_korean_and_masks_sensitive_data(kind, export_data):
    response=client.post('/api/export-pdf',json={'kind':kind,'data':export_data})
    assert response.status_code==200 and response.headers['content-type'].startswith('application/pdf')
    assert response.headers['cache-control']=='no-store'
    pdf=PdfReader(BytesIO(response.content))
    text='\n'.join(page.extract_text() for page in pdf.pages)
    assert '신고 준비용 참고 자료이며 공식 신고 접수 문서가 아닙니다.' in text
    assert re.search(r'생성일: \d{4}-\d{2}-\d{2} \d{2}:\d{2}', text)
    assert '123456-01-234567' not in text and '010-1234-5678' not in text
    if kind=='statement': assert '직접 수정한 최종 진술입니다' in text and '150,000원' in text and '14:30' in text
    if kind=='report': assert '사건 경위 타임라인' in text and '판매자가 물품을 보내지' in text and '경찰청' in text
    if kind=='evidence': assert '이체확인증' in text and '송금했습니다' in text


def test_long_statement_flows_across_pages(export_data):
    export_data['statement']='\n'.join(f'{i}번째 행: 사용자가 직접 작성한 신고 준비 내용입니다.' for i in range(180))
    response=client.post('/api/export-pdf',json={'kind':'statement','data':export_data})
    assert response.status_code==200
    pdf=PdfReader(BytesIO(response.content))
    assert len(pdf.pages)>2
    text='\n'.join(p.extract_text() for p in pdf.pages)
    assert '0번째 행' in text and '179번째 행' in text


def test_single_long_paragraph_splits(export_data):
    export_data['statement']='긴문장으로작성한진술내용입니다. ' * 1200
    response=client.post('/api/export-pdf',json={'kind':'statement','data':export_data})
    assert response.status_code==200 and len(PdfReader(BytesIO(response.content)).pages)>2


def test_invalid_kind_rejected():
    assert client.post('/api/export-pdf',json={'kind':'other','data':{}}).status_code==422


def test_date_and_time_not_mistaken_for_sensitive_numbers():
    assert mask_text('생성일: 2026-12-06 17:55', []) == '생성일: 2026-12-06 17:55'
    assert mask_text('계좌 123456-01-234567', []) != '계좌 123456-01-234567'


def test_export_humanizes_placeholders(export_data):
    export_data['events'][0].update(date='',time='',source='미상')
    export_data['evidence'][0].update(type='미분류',collected=False)
    export_data['statement']='날짜 미상\n[미입력]\n관련 사건: 미연결\nundefined'
    for kind in ['report','statement','evidence']:
        response=client.post('/api/export-pdf',json={'kind':kind,'data':export_data})
        assert response.status_code==200
        text='\n'.join(p.extract_text() for p in PdfReader(BytesIO(response.content)).pages)
        assert '미입력' not in text and '미상' not in text and '미연결' not in text and 'undefined' not in text


def test_long_timeline_and_evidence_can_span_pages(export_data):
    export_data['events'][0]['content']='길고 상세한 사건 경위입니다. ' * 300
    export_data['evidence'][0]['description']='이체 자료를 확인하고 보관합니다. ' * 200
    for kind in ['report','evidence']:
        response=client.post('/api/export-pdf',json={'kind':kind,'data':export_data})
        assert response.status_code==200
        assert len(PdfReader(BytesIO(response.content)).pages)>1
