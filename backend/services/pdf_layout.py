"""Print-ready layouts using existing case data, without storing documents."""
from datetime import datetime
from html import escape
from io import BytesIO
from pathlib import Path
import re

from reportlab.lib import colors
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.units import mm
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.graphics.shapes import Circle, Drawing, Line, Rect, String
from reportlab.platypus import KeepTogether, LongTable, Paragraph, SimpleDocTemplate, Spacer, Table, TableStyle

from backend.services.action_plan import BANK_TRANSFER, CARD_PHISHING
from backend.services.export_pdf import mask_text

FONT = 'NotoSansKRExport'
BOLD = 'NotoSansKRExportBold'
FONT_DIR = Path(__file__).resolve().parents[2] / 'static/assets'
NAVY = colors.HexColor('#183153')
BLUE = colors.HexColor('#3978D4')
PALE = colors.HexColor('#EAF2FC')
GREEN = colors.HexColor('#27845A')
AMBER = colors.HexColor('#D99A32')
INK = colors.HexColor('#273449')
MUTED = colors.HexColor('#718096')
NOTICE = '신고 준비용 참고 자료이며 공식 신고 접수 문서가 아닙니다.'
W = A4[0] - 40*mm


def _clean(value):
    if value is None:
        return ''
    text = str(value).strip()
    if text.lower() in ('null', 'undefined', 'none', '미입력', '미상', '미연결', '미분류'):
        return ''
    text = re.sub(r'\b(?:null|undefined)\b', '', text, flags=re.IGNORECASE)
    return (text.replace('[미입력]', '[내용 확인 후 작성]')
            .replace('[직접 입력해 주세요]', '[내용 확인 후 작성]')
            .replace('날짜 미상', '날짜 확인 필요')
            .replace('시간 미상', '시간 확인 필요')
            .replace('관련 인물: 미상', '관련 인물: 현재 자료에서 확인되지 않음')
            .replace('출처: 미상', '출처: 현재 자료에서 확인되지 않음')
            .replace('미연결', '관련 증거 확인 필요')
            .replace('미입력', '정보 확인 필요')
            .replace('미상', '현재 자료에서 확인되지 않음'))


def make_pdf(kind, data):
    if FONT not in pdfmetrics.getRegisteredFontNames():
        pdfmetrics.registerFont(TTFont(FONT, str(FONT_DIR / 'NotoSansKR-Regular.ttf')))
    if BOLD not in pdfmetrics.getRegisteredFontNames():
        pdfmetrics.registerFont(TTFont(BOLD, str(FONT_DIR / 'NotoSansKR-Bold.ttf')))
    payload, result = data.get('payload') or {}, data.get('result') or {}
    info = result.get('extracted_information') or {}
    answers = data.get('answers') or {}
    secrets = [str(info.get('account_number') or ''), str(info.get('contact') or ''), str((answers.get('account') or {}).get('value') or '')]
    events = [x for x in (data.get('events') or []) if isinstance(x, dict)]
    evidence = [x for x in (data.get('evidence') or []) if isinstance(x, dict)]
    styles = {
        'brand': ParagraphStyle('brand',fontName=BOLD,fontSize=10,leading=15,textColor=BLUE,spaceAfter=7,wordWrap='CJK'),
        'title': ParagraphStyle('title',fontName=BOLD,fontSize=23,leading=32,textColor=NAVY,spaceAfter=5,wordWrap='CJK'),
        'meta': ParagraphStyle('meta',fontName=FONT,fontSize=8.5,leading=14,textColor=MUTED,spaceAfter=10,wordWrap='CJK'),
        'heading': ParagraphStyle('heading',fontName=BOLD,fontSize=14,leading=21,textColor=NAVY,spaceBefore=15,spaceAfter=7,wordWrap='CJK',keepWithNext=True),
        'body': ParagraphStyle('body',fontName=FONT,fontSize=9.5,leading=16,textColor=INK,spaceAfter=4,wordWrap='CJK',splitLongWords=True),
        'institution': ParagraphStyle('institution',fontName=BOLD,fontSize=9.5,leading=16,textColor=INK,wordWrap='CJK'),
        'small': ParagraphStyle('small',fontName=FONT,fontSize=8,leading=13,textColor=MUTED,wordWrap='CJK',splitLongWords=True),
        'table': ParagraphStyle('table',fontName=FONT,fontSize=8.5,leading=14,textColor=INK,wordWrap='CJK',splitLongWords=True),
        'tablehead': ParagraphStyle('tablehead',fontName=BOLD,fontSize=8.2,leading=13,textColor=colors.white,wordWrap='CJK'),
        'green': ParagraphStyle('green',fontName=BOLD,fontSize=8.5,leading=14,textColor=GREEN,wordWrap='CJK'),
        'amber': ParagraphStyle('amber',fontName=BOLD,fontSize=8.5,leading=14,textColor=AMBER,wordWrap='CJK'),
        'summary': ParagraphStyle('summary',fontName=FONT,fontSize=10.5,leading=18,textColor=NAVY,backColor=PALE,borderPadding=12,spaceAfter=8,wordWrap='CJK',splitLongWords=True),
        'consult_summary': ParagraphStyle('consult_summary',fontName=FONT,fontSize=10.5,leading=19,textColor=NAVY,wordWrap='CJK',splitLongWords=True),
        'attention': ParagraphStyle('attention',fontName=FONT,fontSize=9.3,leading=16,textColor=INK,backColor=colors.HexColor('#FFF5E2'),borderPadding=9,spaceAfter=5,wordWrap='CJK',splitLongWords=True),
        'statement_title': ParagraphStyle('statement_title',fontName=BOLD,fontSize=19,leading=30,textColor=NAVY,alignment=1,spaceBefore=14,spaceAfter=8,wordWrap='CJK'),
        'statement_body': ParagraphStyle('statement_body',fontName=FONT,fontSize=10,leading=17,textColor=INK,spaceAfter=5,wordWrap='CJK',splitLongWords=True),
        'white': ParagraphStyle('white',fontName=BOLD,fontSize=9,leading=15,textColor=colors.white,wordWrap='CJK'),
        'rightmeta': ParagraphStyle('rightmeta',fontName=FONT,fontSize=8,leading=13,textColor=MUTED,alignment=2,wordWrap='CJK'),
    }
    def safe(value): return mask_text(_clean(value), secrets)
    def P(value, style='body'):
        return Paragraph(escape(safe(value)).replace('\n','<br/>') or ' ', styles[style])
    story=[]
    def add(value, style='body'):
        if _clean(value): story.append(P(value,style))
    def heading(value): add(value,'heading')
    def evidence_links(event):
        return [safe(e.get('name')) for e in evidence if e.get('id') in (event.get('evidence_ids') or []) and _clean(e.get('name'))]
    def event_names(item):
        return [safe(e.get('title') or e.get('content')) for e in events if item.get('id') in (e.get('evidence_ids') or []) and _clean(e.get('title') or e.get('content'))]
    def grid(rows, widths, header=True, timeline=False):
        if not rows: return
        body=[]
        for i,row in enumerate(rows):
            cells=[]
            for j,v in enumerate(row):
                if i>0 and v in ('확보 완료','확인 필요'):
                    active=v=='확보 완료';color=GREEN if active else AMBER;box=Drawing(12,12)
                    box.add(Rect(1,2,8,8,strokeColor=color,fillColor=colors.white,strokeWidth=0.9))
                    if active:
                        box.add(Line(2.5,6,4.5,4,strokeColor=color,strokeWidth=1.2));box.add(Line(4.5,4,8,8.5,strokeColor=color,strokeWidth=1.2))
                    inner=Table([[box,P(v,'green' if active else 'amber')]],colWidths=[12,widths[j]-26])
                    inner.setStyle(TableStyle([('VALIGN',(0,0),(-1,-1),'TOP'),('LEFTPADDING',(0,0),(-1,-1),0),('RIGHTPADDING',(0,0),(-1,-1),0),('TOPPADDING',(0,0),(-1,-1),0),('BOTTOMPADDING',(0,0),(-1,-1),0)]))
                    cells.append(inner)
                else:
                    cells.append(P(v,'tablehead' if header and i==0 else 'table'))
            body.append(cells)
        table=LongTable(body,colWidths=widths,repeatRows=1 if header else 0,splitByRow=1,splitInRow=1,hAlign='LEFT')
        commands=[('VALIGN',(0,0),(-1,-1),'TOP'),('LEFTPADDING',(0,0),(-1,-1),7),('RIGHTPADDING',(0,0),(-1,-1),7),('TOPPADDING',(0,0),(-1,-1),7),('BOTTOMPADDING',(0,0),(-1,-1),7),('LINEBELOW',(0,0),(-1,-1),0.35,colors.HexColor('#DCE5F0'))]
        if header: commands.extend([('BACKGROUND',(0,0),(-1,0),NAVY),('ROWBACKGROUNDS',(0,1),(-1,-1),[colors.white,colors.HexColor('#F7FAFE')])])
        else: commands.append(('ROWBACKGROUNDS',(0,0),(-1,-1),[colors.HexColor('#F7FAFE'),colors.white]))
        if timeline: commands.append(('LINEAFTER',(0,0),(0,-1),1,colors.HexColor('#A8C7EE')))
        table.setStyle(TableStyle(commands));story.append(table)
    def evidence_table(detailed=False):
        if detailed:
            named=[e for e in evidence if _clean(e.get('name'))]
            total=len(named); count=sum(bool(e.get('collected')) for e in named)
            percent=round(count*100/total) if total else 0
            story.append(Spacer(1,18));add(f'전체 증거 확보 현황  |  {count} / {total}개 확보  ·  {percent}%','summary')
            if not named:
                add('등록된 증거자료가 없습니다. 필요한 자료가 있다면 화면에서 확인해 주세요.','attention'); return
            rows=[[P('증거 항목 및 관련 정보','tablehead'),P('확보 상태','tablehead')]]
            for e in named:
                details=[P(e['name'],'body')]
                linked=event_names(e)
                if linked: details.append(P('관련 사건: '+', '.join(linked),'small'))
                if _clean(e.get('type')): details.append(P('유형: '+str(e['type']),'small'))
                if _clean(e.get('description')): details.append(P(e['description'],'small'))
                done=bool(e.get('collected'));label='확보 완료' if done else '확인 필요'
                check=Drawing(12,12);color=GREEN if done else AMBER
                check.add(Rect(1,2,8,8,strokeColor=color,fillColor=colors.white,strokeWidth=.9))
                if done:
                    check.add(Line(2.5,6,4.5,4,strokeColor=color,strokeWidth=1.2));check.add(Line(4.5,4,8,8.5,strokeColor=color,strokeWidth=1.2))
                badge=Table([[check,P(label,'green' if done else 'amber')]],colWidths=[12,W*.20-26])
                badge.setStyle(TableStyle([('BACKGROUND',(0,0),(-1,-1),colors.HexColor('#E4F4EA') if done else colors.HexColor('#FFF2DF')),('TOPPADDING',(0,0),(-1,-1),5),('BOTTOMPADDING',(0,0),(-1,-1),5)]))
                rows.append([details,badge])
            table=LongTable(rows,colWidths=[W*.80,W*.20],repeatRows=1,splitByRow=1,splitInRow=1,hAlign='LEFT')
            table.setStyle(TableStyle([('BACKGROUND',(0,0),(-1,0),NAVY),('ROWBACKGROUNDS',(0,1),(-1,-1),[colors.white,colors.HexColor('#F7FAFE')]),('VALIGN',(0,0),(-1,-1),'TOP'),('LEFTPADDING',(0,0),(-1,-1),7),('RIGHTPADDING',(0,0),(-1,-1),7),('TOPPADDING',(0,0),(-1,-1),7),('BOTTOMPADDING',(0,0),(-1,-1),7),('LINEBELOW',(0,0),(-1,-1),.35,colors.HexColor('#DCE5F0'))]))
            story.append(table)
            return
        rows=[['증거자료','유형','관련 사건','확보 상태','확인 내용'] if detailed else ['증거자료','관련 사건','확보 상태','확인 내용']]
        for e in evidence:
            name=_clean(e.get('name'))
            if not name: continue
            linked=event_names(e)
            note=_clean(e.get('description'))
            typ=_clean(e.get('type'))
            desc=note or '자료 내용을 확인해 주세요'
            status='확보 완료' if e.get('collected') else '확인 필요'
            related=', '.join(linked) if linked else '연결된 사건 없음'
            rows.append([name,typ or '유형 확인 필요',related,status,desc] if detailed else [name,related,status,desc])
        if len(rows)==1: add('아직 정리된 증거자료가 없습니다. 자료를 확인한 뒤 추가해 주세요.');return
        grid(rows,[W*.23,W*.15,W*.22,W*.20,W*.20] if detailed else [W*.27,W*.25,W*.19,W*.29])
        if detailed:
            count=sum(bool(e.get('collected')) for e in evidence if _clean(e.get('name')))
            total=sum(bool(_clean(e.get('name'))) for e in evidence)
            story.append(Spacer(1,8)); add(f'확보 표시 {count}개   ·   확보 여부 확인 필요 {total-count}개','summary')
            if total-count: add('확보 여부가 확인되지 않은 자료를 확인하고 필요한 자료를 보관해 주세요.','attention')
    def footer(canvas, doc):
        canvas.saveState();canvas.setStrokeColor(colors.HexColor('#DCE5F0'));canvas.line(20*mm,16*mm,A4[0]-20*mm,16*mm)
        canvas.setFont(FONT,7.5);canvas.setFillColor(MUTED);canvas.drawString(20*mm,11*mm,'싹다정리  |  '+NOTICE);canvas.drawRightString(A4[0]-20*mm,11*mm,str(doc.page));canvas.restoreState()
    title={'report':'금융기관 상담 참고 자료','statement':'경찰 신고 참고 초안','evidence':'증거자료 체크리스트'}[kind]
    mark=Drawing(16,16)
    mark.add(Circle(8,8,7,fillColor=BLUE,strokeColor=BLUE))
    mark.add(Line(5,8,11,8,strokeColor=colors.white,strokeWidth=1.2))
    mark.add(Line(8,5,8,11,strokeColor=colors.white,strokeWidth=1.2))
    headinfo=[]
    if kind=='report':
        headinfo=[datetime.now().strftime('%Y-%m-%d %H:%M'),_clean(payload.get('fraud_type'))]
        if isinstance(payload.get('amount'),int): headinfo.append(f"{payload['amount']:,}원")
    brand=Table([[mark,P('싹다정리  /  신고 준비 자료','brand'),P('  ·  '.join(x for x in headinfo if x),'rightmeta')]],colWidths=[20,W*.52,W-20-W*.52],hAlign='LEFT')
    brand.setStyle(TableStyle([('VALIGN',(0,0),(-1,-1),'MIDDLE'),('LEFTPADDING',(0,0),(-1,-1),0),('RIGHTPADDING',(0,0),(-1,-1),0),('TOPPADDING',(0,0),(-1,-1),0),('BOTTOMPADDING',(0,0),(-1,-1),3)]));story.append(brand)
    add(title,'statement_title' if kind=='statement' else 'title')
    if data.get('is_demo'):
        add('가상 체험 예시 · 실제 피해 기록이나 AI 분석 결과가 아닙니다.','attention')
    if data.get('is_simple'):
        add('간이 분석 · 참고용 · 공식 대응 안내 아님','attention')
    if kind=='evidence' and _clean(payload.get('fraud_type')):
        add('피해 유형: '+str(payload['fraud_type']),'meta')
    add(f"생성일: {datetime.now().strftime('%Y-%m-%d %H:%M')}  ·  {NOTICE}",'meta')
    add('이 문서는 사용자가 입력한 진술과 참고 정보를 정리한 자료이며 사건의 사실이나 사기 여부를 확정하지 않습니다.','small')
    if kind=='statement':
        heading('사건 개요')
        payment=next((x for x in events if x.get('event_id')=='auto-payment'),{})
        fields=[('사건 유형',payload.get('fraud_type')),('거래일',payload.get('incident_date')),('송금 시간',payment.get('time')),('거래 금액',f"{payload['amount']:,}원" if isinstance(payload.get('amount'),int) else ''),('상대방 정보',payload.get('counterparty_info')),('거래 플랫폼',data.get('platform'))]
        rows=[[k,v] for k,v in fields if _clean(v)]
        if rows: grid(rows,[W*.25,W*.75],False)
        else: add('사건 개요에 필요한 정보를 확인해 주세요.','attention')
        heading('신고서 작성 참고 메모')
        add('아래 메모를 확인하고 경찰 신고서나 공식 서식에 필요한 내용을 옮겨 적으세요.','small')
        lines=str(data.get('statement') or '').replace('\r\n','\n').split('\n')
        if not any(_clean(line) for line in lines): add('피해 경위와 이후 조치를 직접 작성해 주세요.','attention')
        groups=[];group=[];size=0
        for line in lines:
            is_heading=bool(re.match(r'^\s*(?:[A-D][.]\s|\d+[.]\s)',line))
            if is_heading and group: groups.append((group,size));group=[];size=0
            group.append(P(line,'heading' if is_heading else 'statement_body') if _clean(line) else Spacer(1,4));size+=len(line)
        if group: groups.append((group,size))
        for group,size in groups:
            if len(group)>1 and size<=1800: story.append(KeepTogether(group))
            else: story.extend(group)
    else:
        if kind=='report':
            payment=next((x for x in events if x.get('event_id')=='auto-payment'),{})
            account=(answers.get('account') or {}).get('value') or info.get('account_number')
            # 가짜 결제 링크에 카드 정보를 넣게 한 사건이면 은행 송금 대신 카드사 상담에 맞춘다(분석 화면의 대응 순서와 같은 판단)
            text='\n'.join(str(payload.get(k) or '') for k in ('description','counterparty_info','chat_history'))
            card=bool(CARD_PHISHING.search(text))
            bank=bool(account or BANK_TRANSFER.search(text)) or not card
            amount=f"{payload['amount']:,}원" if isinstance(payload.get('amount'),int) else ''
            if bank:
                heading('01  송금 정보')
                fields=[('송금일',payload.get('incident_date')),('송금 시간',payment.get('time')),('송금 금액',amount),('상대방 계좌',account),('거래 상대방',payload.get('counterparty_info')),('거래 플랫폼',data.get('platform'))]
                if card: fields.append(('결제 방식','송금 외에 상대방이 보낸 링크에 카드 정보를 입력하게 함'))
            else:
                heading('01  결제·카드 정보')
                fields=[('거래일',payload.get('incident_date')),('거래 금액',amount),('결제 방식','상대방이 보낸 링크에 카드 정보를 입력하게 함'),('거래 상대방',payload.get('counterparty_info')),('거래 플랫폼',data.get('platform'))]
            rows=[[k,v] for k,v in fields if _clean(v)]
            if rows: grid(rows,[W*.27,W*.73],False)
            else: add('송금 정보를 확인한 뒤 상담에 활용해 주세요.','attention')
            heading('02  상담원에게 설명할 거래 경위')
            description=_clean(payload.get('description'))
            if description:
                box=LongTable([[P(description,'consult_summary')]],colWidths=[W],splitByRow=1,splitInRow=1,hAlign='LEFT')
                box.setStyle(TableStyle([('BACKGROUND',(0,0),(-1,-1),PALE),('VALIGN',(0,0),(-1,-1),'TOP'),('LEFTPADDING',(0,0),(-1,-1),14),('RIGHTPADDING',(0,0),(-1,-1),14),('TOPPADDING',(0,0),(-1,-1),15),('BOTTOMPADDING',(0,0),(-1,-1),15)]))
                story.append(Spacer(1,5));story.append(box);story.append(Spacer(1,12))
            else: add('거래 및 송금 후 경위를 직접 정리해 주세요.' if bank else '거래 경위와 링크에 카드 정보를 입력한 경위를 직접 정리해 주세요.','attention')
            if events:
                add('사용자가 정리한 사건','small')
                for e in events:
                    when=' '.join(x for x in [_clean(e.get('date')),_clean(e.get('time'))] if x)
                    content=_clean(e.get('content'))
                    title=_clean(e.get('title'))
                    line=' · '.join(x for x in [when,title,content if content != title else ''] if x)
                    if line: add('•  '+line)
            heading('03  상담할 질문')
            questions=[]
            if card: questions+=['카드사: 카드 사용 정지와 재발급을 바로 할 수 있나요?', '카드사: 모르는 승인·결제가 있으면 부정사용 이의제기(결제 취소)를 어떻게 신청하나요?']
            if bank: questions+=['송금 취소나 반환을 요청할 수 있나요?', '이 거래에서 은행이 확인할 수 있는 조치와 신청 절차는 무엇인가요?']
            questions.append('문의나 신청에 필요한 자료와 접수 경로는 무엇인가요?')
            for question in questions:
                add('□  '+question)
            heading('04  준비한 자료')
            named=[e for e in evidence if _clean(e.get('name')) and e.get('collected')]
            if named:
                for e in named: add('•  '+str(e['name']))
            # 확보한 자료가 없을 때는 갖고 있지 않은 자료 이름을 꺼내지 않고, 어떤 자료를 챙기면 되는지만 안내한다
            elif card and not bank: add('카드 승인 내역, 상대방이 보낸 결제 링크 주소, 대화 내역 등 확보한 자료를 확인해 주세요.','small')
            else: add('송금 내역과 대화 내역 등 확보한 자료를 확인해 주세요.','small')
            add('상담 메모: _________________________________________________','body')
            add('계좌번호와 연락처는 보호를 위해 가려져 있습니다. 상담 시 필요한 원본 정보는 직접 확인해 주세요.','small')
        else:
            heading('증거자료 및 확보 상태');add('화면에 정리된 목록입니다. 확인이 필요한 제안 자료를 포함할 수 있습니다.','small');evidence_table(True)
            heading('추가로 확인할 사항')
            missing=[_clean(x) for x in (result.get('missing_information') or []) if _clean(x)]
            if missing:
                for item in missing: add('•  '+item)
            else: add('자료의 원본과 촬영 일시를 확인하고 필요한 경우 추가 자료를 준비하세요.')
    buf=BytesIO()
    SimpleDocTemplate(buf,pagesize=A4,leftMargin=20*mm,rightMargin=20*mm,topMargin=17*mm,bottomMargin=22*mm,title=title).build(story,onFirstPage=footer,onLaterPages=footer)
    return buf.getvalue()
