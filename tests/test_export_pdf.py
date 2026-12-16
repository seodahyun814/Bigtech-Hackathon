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
    # 'report'는 금융기관 상담 참고 자료(5f2765d에서 사건 정리 보고서를 대신함)
    if kind=='report': assert '금융기관 상담 참고 자료' in text and '송금 정보' in text and '150,000원' in text and '14:30' in text and '이체확인증' in text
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


@pytest.mark.parametrize('kind', ['report','statement','evidence'])
def test_sparse_case_does_not_invent_person_or_evidence(kind):
    data={'payload':{'fraud_type':'중고거래 사기','amount':100000,'incident_date':'2026-12-01'},
          'events':[{'event_id':'auto-payment','date':'2026-12-01','time':'14:30','content':'송금','evidence_ids':[]}],
          'result':{},'statement':'2026년 12월 1일 14시 30분에 100,000원을 송금했습니다.','evidence':[]}
    response=client.post('/api/export-pdf',json={'kind':kind,'data':data})
    assert response.status_code==200
    text='\n'.join(p.extract_text() for p in PdfReader(BytesIO(response.content)).pages)
    assert '미입력' not in text and '미상' not in text and '미연결' not in text
    assert '상대방 정보' not in text and '이체확인증' not in text
    if kind=='evidence': assert '0 / 0개 확보' in text and '등록된 증거자료가 없습니다' in text


def _report_text(data):
    response=client.post('/api/export-pdf',json={'kind':'report','data':data})
    assert response.status_code==200
    return '\n'.join(p.extract_text() for p in PdfReader(BytesIO(response.content)).pages)


def test_report_is_bank_consultation_sheet(export_data):
    text=_report_text(export_data)
    for section in ['01 송금 정보','02 상담원에게 설명할 거래 경위','03 상담할 질문','04 준비한 자료']:
        assert section in text
    assert '송금 취소나 반환을 요청할 수 있나요?' in text and '카드사' not in text


# 번개장터 실제 기기 테스트 사건: 송금 없이 가짜 결제 링크에 카드 정보를 넣게 했다
CARD_PAYLOAD={'fraud_type':'중고거래 사기','incident_date':'2026-12-13','amount':50000,'counterparty_info':'번개장터 닉네임: 마네21',
              'description':'번개장터에서 마네21한테 사기당했어요',
              'chat_history':'[상대] 결제는 제가 보내는 링크에서 해주셔야 돼요\n[상대] 링크에 카드 정보만 입력하시면 돼여'}


def test_card_link_report_targets_card_company():
    text=_report_text({'payload':CARD_PAYLOAD,'result':{},'events':[],'evidence':[]})
    assert '01 결제·카드 정보' in text and '송금 정보' not in text
    assert '카드 사용 정지와 재발급' in text and '부정사용 이의제기' in text
    assert '송금 취소나 반환' not in text
    assert '카드 승인 내역' in text and '이체확인증' not in text


def test_card_link_plus_transfer_report_keeps_bank_questions():
    payload={**CARD_PAYLOAD,'chat_history':CARD_PAYLOAD['chat_history']+'\n[나] 50,000원 입금했어요'}
    text=_report_text({'payload':payload,'result':{},'events':[],'evidence':[]})
    assert '01 송금 정보' in text and '카드 정보를 입력하게 함' in text
    assert '카드 사용 정지와 재발급' in text and '송금 취소나 반환' in text


@pytest.mark.parametrize('kind', ['report','statement','evidence'])
def test_demo_pdf_is_explicit_and_type_is_preserved(kind, export_data):
    export_data['is_demo']=True
    export_data['payload']['fraud_type']='전세사기'
    export_data['procedures']=[]
    response=client.post('/api/export-pdf',json={'kind':kind,'data':export_data})
    assert response.status_code==200
    text='\n'.join(p.extract_text() for p in PdfReader(BytesIO(response.content)).pages)
    assert '가상 체험 예시' in text and '전세사기' in text
    assert '05  기관별 대응 절차' not in text

@pytest.mark.parametrize('kind', ['report','statement','evidence'])
def test_simple_pdf_is_labeled(kind, export_data):
    export_data['is_simple']=True
    response=client.post('/api/export-pdf',json={'kind':kind,'data':export_data})
    assert response.status_code==200
    text='\n'.join(p.extract_text() for p in PdfReader(BytesIO(response.content)).pages)
    assert '간이 분석' in text and '공식 대응 안내 아님' in text
