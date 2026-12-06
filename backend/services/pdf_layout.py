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
from reportlab.graphics.shapes import Circle, Drawing, Line, Rect
from reportlab.platypus import KeepTogether, LongTable, Paragraph, SimpleDocTemplate, Spacer, Table, TableStyle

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
        'small': ParagraphStyle('small',fontName=FONT,fontSize=8,leading=13,textColor=MUTED,wordWrap='CJK',splitLongWords=True),
        'table': ParagraphStyle('table',fontName=FONT,fontSize=8.5,leading=14,textColor=INK,wordWrap='CJK',splitLongWords=True),
        'tablehead': ParagraphStyle('tablehead',fontName=BOLD,fontSize=8.2,leading=13,textColor=colors.white,wordWrap='CJK'),
        'green': ParagraphStyle('green',fontName=BOLD,fontSize=8.5,leading=14,textColor=GREEN,wordWrap='CJK'),
        'amber': ParagraphStyle('amber',fontName=BOLD,fontSize=8.5,leading=14,textColor=AMBER,wordWrap='CJK'),
        'summary': ParagraphStyle('summary',fontName=FONT,fontSize=10.5,leading=18,textColor=NAVY,backColor=PALE,borderPadding=12,spaceAfter=8,wordWrap='CJK',splitLongWords=True),
        'attention': ParagraphStyle('attention',fontName=FONT,fontSize=9.3,leading=16,textColor=INK,backColor=colors.HexColor('#FFF5E2'),borderPadding=9,spaceAfter=5,wordWrap='CJK',splitLongWords=True),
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
        return [safe(e.get('content')) for e in events if item.get('id') in (e.get('evidence_ids') or []) and _clean(e.get('content'))]
    def grid(rows, widths, header=True, timeline=False):
        if not rows: return
        body=[]
        for i,row in enumerate(rows):
            cells=[]
            for j,v in enumerate(row):
                if i>0 and v in ('확보 표시','확보 여부 확인 필요'):
                    active=v=='확보 표시';color=GREEN if active else AMBER;box=Drawing(12,12)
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
        rows=[['증거자료','유형','관련 사건','확보 상태','확인 내용'] if detailed else ['증거자료','관련 사건','확보 상태','확인 내용']]
        for e in evidence:
            name=_clean(e.get('name'))
            if not name: continue
            linked=event_names(e)
            note=_clean(e.get('description'))
            typ=_clean(e.get('type'))
            desc=note or '자료 내용을 확인해 주세요'
            status='확보 표시' if e.get('collected') else '확보 여부 확인 필요'
            related=', '.join(linked) if linked else '관련 증거 확인 필요'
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
        canvas.setFont(FONT,7.5);canvas.setFillColor(MUTED);canvas.drawString(20*mm,11*mm,'리포트핏  |  '+NOTICE);canvas.drawRightString(A4[0]-20*mm,11*mm,str(doc.page));canvas.restoreState()
    title={'report':'사건 정리 보고서','statement':'신고용 진술서','evidence':'증거자료 체크리스트'}[kind]
    mark=Drawing(16,16)
    mark.add(Circle(8,8,7,fillColor=BLUE,strokeColor=BLUE))
    mark.add(Line(5,8,11,8,strokeColor=colors.white,strokeWidth=1.2))
    mark.add(Line(8,5,8,11,strokeColor=colors.white,strokeWidth=1.2))
    brand=Table([[mark,P('리포트핏  /  신고 준비 자료','brand')]],colWidths=[20,W-20],hAlign='LEFT')
    brand.setStyle(TableStyle([('VALIGN',(0,0),(-1,-1),'MIDDLE'),('LEFTPADDING',(0,0),(-1,-1),0),('RIGHTPADDING',(0,0),(-1,-1),0),('TOPPADDING',(0,0),(-1,-1),0),('BOTTOMPADDING',(0,0),(-1,-1),3)]));story.append(brand)
    add(title,'title')
    add(f"생성일: {datetime.now().strftime('%Y-%m-%d %H:%M')}  ·  {NOTICE}",'meta')
    add('이 문서는 사용자가 입력한 진술과 참고 정보를 정리한 자료이며 사건의 사실이나 사기 여부를 확정하지 않습니다.','small')
    if kind=='statement':
        heading('01  사건 개요')
        payment=next((x for x in events if x.get('event_id')=='auto-payment'),{})
        fields=[('거래 유형',payload.get('fraud_type')),('거래일',payload.get('incident_date')),('송금 시간',payment.get('time')),('거래 금액',f"{payload['amount']:,}원" if isinstance(payload.get('amount'),int) else ''),('상대방 정보',payload.get('counterparty_info'))]
        rows=[[k,v] for k,v in fields if _clean(v)]
        if rows: grid(rows,[W*.25,W*.75],False)
        else: add('사건 개요에 필요한 정보를 확인해 주세요.','attention')
        heading('02  피해 경위 및 이후 상황')
        add('아래는 사용자가 작성하거나 수정한 최종 진술입니다. 내용을 확인한 후 활용해 주세요.','small')
        lines=str(data.get('statement') or '').replace('\r\n','\n').split('\n')
        if not any(_clean(line) for line in lines): add('피해 경위와 이후 조치를 직접 작성해 주세요.','attention')
        groups=[];group=[];size=0
        for line in lines:
            is_heading=bool(re.match(r'^\s*(?:[A-D][.]\s|\d+[.]\s)',line))
            if is_heading and group: groups.append((group,size));group=[];size=0
            group.append(P(line,'heading' if is_heading else 'body') if _clean(line) else Spacer(1,4));size+=len(line)
        if group: groups.append((group,size))
        for group,size in groups:
            if len(group)>1 and size<=1800: story.append(KeepTogether(group))
            else: story.extend(group)
    else:
        if kind=='report':
            summary=_clean(result.get('summary'))
            if summary: heading('핵심 피해 내용');add(summary,'summary')
            heading('01  사건 개요')
            fields=[('거래 유형',payload.get('fraud_type')),('거래 플랫폼',data.get('platform')),('거래일',payload.get('incident_date')),('거래 금액',f"{payload['amount']:,}원" if isinstance(payload.get('amount'),int) else ''),('거래 상대방',payload.get('counterparty_info'))]
            rows=[[k,v] for k,v in fields if _clean(v)]
            if rows: grid(rows,[W*.27,W*.73],False)
            else: add('입력된 거래 정보가 없습니다. 사건 내용을 확인해 주세요.','attention')
            heading('02  사건 경위 타임라인')
            add('날짜나 시간의 선후 관계가 불분명한 사건은 표시 순서만으로 발생 순서를 확정할 수 없습니다.','small')
            if not events: add('정리된 사건이 없습니다. 사건 경위를 확인해 주세요.','attention')
            for i,e in enumerate(events,1):
                when=' '.join(x for x in [_clean(e.get('date')),_clean(e.get('time'))] if x) or '날짜 확인 필요'
                state='사용자 확인' if e.get('status')=='CONFIRMED' else '사용자 진술 · 추가 확인 필요'
                linked=evidence_links(e)
                text=f"{i:02d}   {when}  |  {state}\n{_clean(e.get('content')) or '사건 내용을 확인해 주세요.'}"
                if _clean(e.get('original')): text+='\n입력 근거: '+_clean(e.get('original'))
                if linked: text+='\n관련 증거: '+', '.join(linked)
                # Each timeline item is a one-row table. Long content may split between pages.
                grid([['●',text]],[W*.07,W*.93],False,True)
            external=result.get('external_verification') or {}
            verified=external.get('confirmed_facts') if external.get('verification_status') in ('SUCCESS','SUCCEEDED','PARTIAL') else []
            if verified:
                heading('자료로 확인된 사실')
                for fact in verified:
                    if _clean(fact): add('•  '+str(fact))
            heading('03  증거자료 현황');evidence_table()
            heading('04  추가 확인 사항')
            missing=[_clean(x) for x in (result.get('missing_information') or []) if _clean(x)]
            for q in data.get('questions') or []:
                if not isinstance(q,dict):continue
                if (answers.get(q.get('id')) or {}).get('status')!='answered' and _clean(q.get('title')):missing.append(_clean(q.get('title')))
            if missing:
                for item in dict.fromkeys(missing): add('확인할 내용  ·  '+item,'attention')
            else: add('입력한 자료와 증거가 정확한지 신고 전에 다시 확인해 주세요.','attention')
            heading('05  기관별 대응 절차')
            for item in data.get('procedures') or []:
                if not isinstance(item,dict) or not _clean(item.get('title')): continue
                parts=[P(f"{item['title']}  ·  {_clean(item.get('status')) or '진행 상황 확인 필요'}")]
                for step in item.get('steps') or []:
                    if _clean(step): parts.append(P('•  '+str(step),'small'))
                story.append(KeepTogether(parts))
        else:
            heading('증거자료 및 확보 상태');evidence_table(True)
            heading('추가로 확인할 사항')
            missing=[_clean(x) for x in (result.get('missing_information') or []) if _clean(x)]
            if missing:
                for item in missing: add('•  '+item)
            else: add('자료의 원본과 촬영 일시를 확인하고 필요한 경우 추가 자료를 준비하세요.')
    buf=BytesIO()
    SimpleDocTemplate(buf,pagesize=A4,leftMargin=20*mm,rightMargin=20*mm,topMargin=17*mm,bottomMargin=22*mm,title=title).build(story,onFirstPage=footer,onLaterPages=footer)
    return buf.getvalue()
