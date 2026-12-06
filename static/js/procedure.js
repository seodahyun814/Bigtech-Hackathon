import {institutions,platforms} from './institution-data.js';
import {toast} from './utils.js';
const KEY='fraud_response_progress',statuses=[['not_started','준비 전'],['preparing','준비 중'],['ready','준비 완료'],['submitted','접수 완료']];
const el=(tag,cls,text)=>{const x=document.createElement(tag);if(cls)x.className=cls;if(text!==undefined)x.textContent=text;return x};
function link(label,url){const a=el('a','text-link',label);a.href=url;a.target='_blank';a.rel='noopener noreferrer';return a}
export function mountProcedures({main,checks,evidenceCard,draftCard,payload={},platform=''}){
 let progress={};try{progress=JSON.parse(sessionStorage.getItem(KEY)||'{}')||{}}catch{}
 evidenceCard.id='evidence-checklist';draftCard.id='police-statement';
 const section=el('section','card result-card procedures');section.append(el('h2','','기관별 피해 대응 안내'),el('p','disclaimer','상태는 이 화면에만 기록됩니다. 실제 신고나 신청은 각 기관에서 직접 진행해야 합니다.'));
 const priority=el('div','institution-grid'),details=document.createElement('details'),extra=el('div','institution-grid');details.append(el('summary','support-summary','추가 참고 기관'),extra);section.append(el('h3','group-title','우선 진행 기관'),priority,details);
 const text=[payload.description,payload.chat_history].filter(x=>typeof x==='string').join(' ');
 const statusLabels={verified:'공식 출처와 내용 확인',partial:'일부 내용 확인 필요',unavailable:'공식 자료 확인 불가',failed:'출처 확인 요청 실패',not_run:'출처 확인 미실행'};
 for(const item of institutions){
  if(item.group==='conditional'&&!/스미싱|피싱|개인정보|악성앱/.test(text))continue;
  const article=el('article','institution-card'),head=el('div','institution-head'),icon=document.createElement('img');icon.className='institution-icon';icon.src=`/assets/lucide/${item.icon}.svg`;icon.alt='';head.append(icon,el('h3','',item.title));article.append(head,el('p','',item.purpose),el('p','recommendation',item.reason),el('strong','','할 수 있는 조치'));
  const list=el('ol','procedure-steps');item.steps.forEach(step=>list.append(el('li','',step)));article.append(list);
  if(item.materials)article.append(el('strong','','준비 자료'),el('p','',item.materials));
  if(item.inquiry){const facts=[payload.incident_date?`거래일: ${payload.incident_date}`:'',Number.isFinite(payload.amount)?`금액: ${payload.amount.toLocaleString('ko-KR')}원`:''].filter(Boolean);const msg=el('p','inquiry-example',item.inquiry+(facts.length?' '+facts.join(', ')+'.':''));const b=el('button','btn btn-secondary','문의 문구 복사');b.type='button';b.addEventListener('click',async()=>{try{await navigator.clipboard.writeText(msg.textContent);toast('문의 문구를 복사했습니다.')}catch{toast('문구를 직접 선택해 복사해 주세요.')}});article.append(el('strong','','문의 문구 예시'),msg,b)}
  if(item.note)article.append(el('p','disclaimer',item.note));
  const target=item.id==='platform'?platforms[platform.trim()]:null;if(target)article.append(link(target.label,target.url));else if(item.url)article.append(link('공식 홈페이지 또는 안내',item.url));else if(item.id==='platform')article.append(el('p','disclaimer','이용한 플랫폼의 공식 고객센터를 직접 확인하세요.'));
  const source=item.source;article.append(el('p','disclaimer',`출처: ${source.agency} · ${source.title} · ${statusLabels[source.status]}${source.checked?' · 확인일 '+source.checked:''}`));if(source.url)article.append(link('출처 자료 보기',source.url));
  {const label=el('label','form-label','진행 상태'),select=document.createElement('select'),status=el('span','institution-status');for(const [value,name] of statuses){const option=el('option','',name);option.value=value;select.append(option)}select.value=statuses.some(([value])=>progress[item.id]===value)?progress[item.id]:'not_started';const update=()=>{status.textContent=statuses.find(([value])=>value===select.value)[1];status.dataset.status=select.value};update();head.append(status);select.addEventListener('change',()=>{progress[item.id]=select.value;sessionStorage.setItem(KEY,JSON.stringify(progress));update()});label.append(select);article.append(label,el('p','disclaimer','준비 완료는 자료 준비 상태입니다. 실제 접수 후 직접 접수 완료로 변경하세요.'))}
  const detail=document.createElement('details'),summary=el('summary','institution-summary'),body=el('div','institution-body');
  const label=item.id==='financial'?'우선 진행 · 1':item.id==='police'?'우선 진행 · 2':item.id==='platform'?'추가 확인 · 3':'선택 참고';
  const purpose=article.children[1];summary.append(el('span','badge',label),head,purpose);
  while(article.firstChild)body.append(article.firstChild);detail.append(summary,body);article.append(detail);
  (item.group==='priority'?priority:extra).append(article);
 }
 const guide=[...main.querySelectorAll('.result-card')].find(x=>x.querySelector('h2')?.textContent==='대응 가이드');if(guide)guide.after(section);else draftCard.before(section);
}
