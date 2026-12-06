import {mountEvidenceAttachments} from './evidence-attachments.js';
import {maskSensitive} from './utils.js';
import {platforms} from './institution-data.js';

const el=(tag,cls,text)=>{const n=document.createElement(tag);if(cls)n.className=cls;if(text!==undefined)n.textContent=text;return n};
const link=(title,url)=>{const a=el('a','btn btn-secondary',title);a.href=url;a.target='_blank';a.rel='noopener noreferrer';return a};
const read=(key,fallback)=>{try{return JSON.parse(sessionStorage.getItem(key)||'null')??fallback}catch{return fallback}};
const BANKS=[
 {name:'KB국민은행',number:'1588-9999',url:'https://obank.kbstar.com/quics?page=C019933'},
 {name:'신한은행',number:'1577-8000',url:'https://www.shinhan.com/',info:'신한은행의 비대면 금융사고 책임분담 문진표는 본인의 동의 없이 제3자가 실행한 전자금융거래 사고를 대상으로 합니다. 본인이 직접 신청·계약한 중고거래 사기는 해당 문진표의 제외 항목으로 안내됩니다. 이는 모든 별도 대응이나 보상 가능성을 판정한 결과가 아닙니다.',source:'https://img.shinhan.com/sbank2016/form/20240215000000320004WF00001000000001.PDF?1731943451332=',sourceLabel:'신한은행 비대면 금융사고 문진표'},
 {name:'우리은행',number:'1588-5000',url:'https://svc.wooribank.com/svc/Dream?withyou=SFSBK0002',info:'우리은행이 게시한 소비자경보는 약속한 기한이 지나도록 물품을 보내지 않는 등 사기가 의심되면 경찰에 신속히 신고하도록 안내합니다. 이 자료에서는 은행 자체 보상이나 개별 접수 서류를 확인하지 못했습니다.',source:'https://spot.wooribank.com/pot/Dream?ARTICLE_ID=57746&BOARD_ID=B00375&bbsMode=view&withyou=CQCCS0057',sourceLabel:'우리은행 중고거래 소비자경보 (2024)'},
 {name:'하나은행',number:'1588-1111',url:'https://www.hanabank.com/cont/customer/customer02/index.jsp',info:'하나은행은 중고거래 피해 대응 자료로 게시글·대화 캡처와 이체 내역의 경찰 제출을 안내합니다. 은행 자체 보상 절차나 해당 거래의 지급정지 가능 여부는 이 안내에서 확인되지 않았습니다.',source:'https://blog.hanabank.com/1666',sourceLabel:'하나은행 중고거래 피해 대응 안내 (2022)'},
 {name:'NH농협은행',number:'1661-3000',url:'https://www.nhbank.com/goSubPage.do?srchGb=KO_NHCP_09_05&srchSiteGb=KR',info:'은행 업무 처리에 관한 민원은 홈페이지 고객의 소리, 전화 또는 민원실 방문 경로가 안내되어 있습니다. 민원실 방문 시 본인 신분증과 사실관계 입증 자료 사본이 안내됩니다. 이는 중고거래 피해금 환급 신청이 아닙니다.',source:'https://www.nhbank.com/goSubPage.do?srchGb=KO_NHCP_09_05&srchSiteGb=KR',sourceLabel:'NH농협은행 민원사무편람'},
 {name:'카카오뱅크',number:'1599-3333',url:'https://www.kakaobank.com/view/customer'},
 {name:'토스뱅크',number:'1661-7654',url:'https://www.tossbank.com/customer/counselling',info:'토스뱅크는 자체 중고사기 안심보상제를 안내합니다. 2026년 4월 27일 이후 송금 건은 중고거래 플랫폼 거래가 심사 대상이고 SNS·공동구매·커뮤니티 거래는 제외된다고 공지했습니다. 해당 여부와 보상은 별도 심사이며 자동 지급이 아닙니다.',source:'https://www.tossbank.com/notice/747',sourceLabel:'토스뱅크 보상 대상 변경 공지 (2026.04.24)',extra:'앱 채팅 상담과 전화 상담이 안내됩니다. 중고사기 신청에 필요한 전체 서류는 공개 자료에서 확인하지 못했습니다.'}
];

// 공식 자료에서 확인한 서식의 용도만 표시한다. 은행 민원과 피해금 환급은 별도 절차다.
const BANK_FORMS={
 'KB국민은행':{detail:'은행 업무 관련 민원에 사용하는 서식과 제출 방법을 안내합니다. 중고거래 피해금 환급 신청서로 확인된 서식은 아닙니다.',label:'KB국민은행 민원 서식·제출 안내',url:'https://obank.kbstar.com/quics?page=C019843'},
 '신한은행':{detail:'공개된 금융사고 문진표는 무단 전자금융거래 등에 관한 서식이며, 본인이 직접 송금한 중고거래 사기에 그대로 사용할 수 있다고 확인되지 않았습니다.',label:'신한은행 금융사고 문진표 원본',url:'https://img.shinhan.com/sbank2016/form/20240215000000320004WF00001000000001.PDF?1731943451332='},
 '우리은행':{detail:'은행 업무 관련 민원 서식을 제공합니다. 중고거래 피해금 환급 신청서로 확인된 서식은 아닙니다.',label:'우리은행 민원사무편람·서식',url:'https://spot.wooribank.com/pot/Dream?withyou=CQCSD0009'},
 '하나은행':{detail:'확인한 공식 자료에서는 일반 중고거래 사기 피해에 적용되는 개별 신청서 원본을 찾지 못했습니다.'},
 'NH농협은행':{detail:'민원사무편람은 은행 업무 관련 민원 절차를 안내합니다. 중고거래 피해금 환급 신청서로 확인된 서식은 아닙니다.',label:'NH농협은행 민원사무편람',url:'https://www.nhbank.com/goSubPage.do?srchGb=KO_NHCP_09_05&srchSiteGb=KR'},
 '카카오뱅크':{detail:'공식 피해구제·이의제기 서식은 전기통신금융사기 관련 절차용입니다. 일반 중고거래 피해에 자동으로 적용되지 않습니다. 공식 안내에는 앱 서류신청 경로가 안내되어 있습니다.',label:'카카오뱅크 금융사기 피해신고 서식',url:'https://www.kakaobank.com/Help/FinanceFraud/DamageReportDocuments/view/12974'},
 '토스뱅크':{detail:'중고사기 안심보상제의 조건 변경 공지는 확인했지만, 공개된 신청서 원본과 전체 제출 서류 목록은 확인하지 못했습니다. 적용 여부는 개별 심사 대상입니다.',label:'토스뱅크 안심보상제 대상 변경 안내',url:'https://www.tossbank.com/notice/747'}
};

export function mountCaseWorkflow({main,evidenceCard,checks,textarea,payload,platform,missing=[]}){
  if(payload.fraud_type!=='중고거래 사기'&&payload.fraud_type!=='used_goods')return;
  for(const section of main.querySelectorAll('.result-card')){
    const title=section.querySelector('h2')?.textContent;
    if(['피해 상황 요약','누락 정보','사건 경위 타임라인','AI 추가 확인 질문','의심 정황','기관별 피해 대응 안내','대응 가이드'].includes(title)||section.classList.contains('verification'))section.hidden=true;
  }
  evidenceCard.querySelector('h2').textContent='증거자료 준비';
  evidenceCard.insertBefore(el('p','disclaimer','준비한 자료를 체크하고 각 항목 옆에서 캡처나 파일을 선택하세요. 체크 여부와 파일 선택은 각각 직접 관리합니다.'),evidenceCard.children[1]);
  main.prepend(evidenceCard);mountEvidenceAttachments(checks,textarea);

  const guide=el('section','card result-card workflow-guide');guide.append(el('h2','','신고와 문의 준비'),el('p','disclaimer','아래에서 준비 상태를 체크하고, 빠진 내용을 입력해 진술서를 완성하세요.'));
  const police=el('article','workflow-step');police.append(el('h3','','1. 경찰 신고 준비 체크리스트'));
  const readyItems=[['identity','신고인 정보와 신분증'],['details','상대방 정보, 피해 일시·장소·경위'],['transfer','수취계좌가 나온 이체확인서'],['messages','게시글·채팅·문자 원본과 캡처'],['aftermath','피해 이후 상황과 신고 이유']];
  const checked=read('fraud_police_ready',{});
  for(const [id,label] of readyItems){const row=el('label','prep-check'),box=document.createElement('input');box.type='checkbox';box.checked=!!checked[id];box.addEventListener('change',()=>{checked[id]=box.checked;sessionStorage.setItem('fraud_police_ready',JSON.stringify(checked))});row.append(box,el('span','',label));police.append(row)}
  police.append(el('p','disclaimer','체크는 준비 상태만 표시하며 경찰에 접수하지 않습니다.'),link('경찰청 준비 자료 안내','https://minwon24.police.go.kr/cvlcpt/cvlcptGdInfo.do?cvlcptId=MW-701'));

  const names=[...new Set(missing.filter(x=>typeof x==='string'&&x.trim()).map(x=>x.trim()))];
  if(names.length){
    const fields=el('div','missing-fields');fields.append(el('h4','','빠진 정보 직접 입력'),el('p','disclaimer','아는 내용만 입력하세요. 이 탭에 저장해 진술서에 반영하며, 계좌번호와 연락처는 가려집니다. 원본 정보가 필요하면 신고 화면에 직접 입력하세요.'));
    const saved=read('fraud_preparation_fields',{}),start='[추가 확인 정보]',end='[추가 확인 정보 끝]';
    const sync=()=>{const values=names.filter(n=>typeof saved[n]==='string'&&saved[n].trim()).map(n=>`${maskSensitive(n)}: ${maskSensitive(saved[n].trim())}`);const current=textarea.value;const from=current.indexOf(start),to=current.indexOf(end,from);let base=from>=0&&to>=from?(current.slice(0,from)+current.slice(to+end.length)).trimEnd():current.trimEnd();textarea.value=base+(values.length?'\n\n'+start+'\n'+values.join('\n')+'\n'+end:'');textarea.dispatchEvent(new Event('input',{bubbles:true}))};
    for(const name of names){const label=el('label','prep-field'),title=el('span','',maskSensitive(name)),input=document.createElement('input');input.type=/계좌|연락처|전화번호/.test(name)?'password':'text';input.autocomplete='off';input.placeholder='알고 있다면 입력';input.value=typeof saved[name]==='string'?saved[name]:'';input.addEventListener('input',()=>{saved[name]=input.value;sessionStorage.setItem('fraud_preparation_fields',JSON.stringify(saved));sync()});label.append(title,input);fields.append(label)}
    police.append(fields);
  }
  const pathways=el('div','police-pathways');pathways.append(el('h4','','경찰 사이트에서 무엇을 선택할까요?'));
  for(const [title,description,url] of [
    ['신고하기','범죄 피해에 대한 수사를 요청할 때 선택합니다. 온라인 작성 후 방문·진술이 필요할 수 있습니다.','https://minwon24.police.go.kr/cvlcpt/cvlcptGdInfo.do?cvlcptId=MW-701'],
    ['상담하기','사이버범죄와 관련해 상담을 원할 때 선택합니다. 상담은 신고 접수와 별개입니다.','https://minwon24.police.go.kr/cvlcpt/cvlcptGdInfo.do?cvlcptId=MW-702'],
    ['자주 묻는 질문','신고 대상과 절차에 관한 경찰청의 안내를 미리 확인합니다.','https://ecrm.police.go.kr/minwon/crs/quick/qna']
  ]){const card=el('div','pathway');card.append(el('strong','',title),el('p','disclaimer',description),link(title+' 안내',url));pathways.append(card)}
  pathways.append(el('p','disclaimer','경찰 신고시스템에는 챗봇 실행 버튼이 있습니다. 챗봇의 세부 답변과 이용 범위는 공식 화면에서 직접 확인해 주세요. 챗봇 이용이 신고 접수를 뜻하지는 않습니다.'),link('경찰 신고시스템·챗봇 열기','https://ecrm.police.go.kr/minwon/main'));
  police.append(pathways);

  const bank=el('article','workflow-step');bank.append(el('h3','','2. 송금한 금융기관 확인'),el('p','disclaimer','중고거래 물품 피해에 보이스피싱 환급제도가 자동으로 적용되지는 않습니다. 취소·환급 가능 여부와 접수 서류는 상황에 따라 다릅니다. 전기통신금융사기 피해구제신청서는 해당 제도 대상인 경우에만 쓰는 별도 공식 서식입니다.'));
  const bankLabel=el('label','prep-field'),select=document.createElement('select');bankLabel.append(el('span','','송금한 금융기관'),select);select.setAttribute('aria-label','송금한 금융기관');
  for(const [value,name] of [['','선택해 주세요'],...BANKS.map(x=>[x.name,x.name]),['other','다른 금융기관']]){const opt=el('option','',name);opt.value=value;select.append(opt)}
  const remembered=read('fraud_preparation_bank','');select.value=[...select.options].some(x=>x.value===remembered)?remembered:'';
  const target=el('div','bank-target');const updateBank=()=>{sessionStorage.setItem('fraud_preparation_bank',JSON.stringify(select.value));target.replaceChildren();const item=BANKS.find(x=>x.name===select.value);if(item){const phone=el('a','btn btn-secondary',`${item.number} 전화하기`);phone.href='tel:'+item.number;target.append(phone,link(item.name+' 공식 고객센터',item.url));if(item.info){target.append(el('p','bank-fact',item.info));if(item.extra)target.append(el('p','disclaimer',item.extra));target.append(link(item.sourceLabel,item.source))}else target.append(el('p','disclaimer','공식 고객센터 연락처는 확인했습니다. 중고거래 피해 전용 보상 여부와 필수 서류는 공개 공식 자료에서 확인하지 못했습니다.'))}else if(select.value==='other')target.append(el('p','disclaimer','선택한 금융기관의 개별 자료는 아직 등록되지 않았습니다. 공식 앱 또는 카드 뒷면의 고객센터를 확인해 주세요.'))};select.addEventListener('change',updateBank);updateBank();bank.append(bankLabel,target,el('p','disclaimer','신고 준비용으로 이체확인증, 송금 일시·금액, 수취 계좌와 대화 내용을 정리해 두세요. 실제 접수 요건과 추가 서류는 금융기관마다 다릅니다.'));

  const formInfo=el('div','bank-target');
  const updateForm=()=>{formInfo.replaceChildren();const form=BANK_FORMS[select.value];if(!form)return;formInfo.append(el('strong','','공식 서식 확인 결과'),el('p','disclaimer',form.detail));if(form.url)formInfo.append(link(form.label,form.url));formInfo.append(el('p','disclaimer','확인일: 2026년 12월 7일. 공개 자료 기준이며, 서식이 해당 사건에 적용되는지는 제출 전 확인이 필요합니다.'))};
  select.addEventListener('change',updateForm);updateForm();bank.append(formInfo);
  bank.append(link('전기통신금융사기 피해구제신청서 원본 · 해당 여부 확인','https://www.law.go.kr/LSW/flDownload.do?bylClsCd=110202&flSeq=170198407'));
  const shop=el('article','workflow-step');shop.append(el('h3','','3. 거래 플랫폼'),el('p','disclaimer','판매자 신고, 게시글·거래 기록 보존, 취소·환불 가능 여부를 확인하세요.'));const targetPlatform=platforms[platform?.trim()];if(targetPlatform)shop.append(link(targetPlatform.label,targetPlatform.url));else shop.append(el('p','disclaimer',platform?`${maskSensitive(platform)} 공식 고객센터를 확인하세요.`:'이용한 플랫폼의 공식 고객센터를 확인하세요.'));
  guide.append(police,bank,shop);evidenceCard.after(guide);

  const lookup=el('section','card result-card lookup-card');lookup.append(el('h2','','상대방 신고 이력 확인'),el('p','disclaimer','계좌번호나 연락처를 각 서비스에서 직접 입력합니다. 이 사이트는 정보를 자동으로 전송하지 않습니다.'),link('경찰청 신고 이력 조회','https://minwon24.police.go.kr/cvlcpt/cvlcptGdInfo.do?cvlcptId=MW-806'),link('더치트 피해사례 조회','https://thecheat.co.kr/'),el('p','disclaimer','경찰청은 공식 신고 이력, 더치트는 민간 등록 사례를 제공합니다. 결과가 없어도 안전하다는 뜻은 아닙니다.'));
  guide.after(lookup);
  const draft=[...main.querySelectorAll('.result-card')].find(x=>x.querySelector('h2')?.textContent==='진술서 초안');
  if(draft){draft.querySelector('h2').textContent='경찰 신고 참고 초안';draft.prepend(el('p','notice','육하원칙과 거래내역, 사건 경위를 정리해 신고서에 옮겨 적을 때 참고하는 메모입니다. 경기남부경찰청 간이진술서 원본은 자필 작성을 안내합니다. 선택한 이미지·PDF 내용은 자동으로 읽지 않습니다.'),link('경찰 공식 간이진술서 원본 (HWP)','https://www.ggpolice.go.kr/include/main/files/minwon013.hwp'))}
}
