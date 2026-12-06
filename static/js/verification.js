// Search and verification are independent optional server capabilities.
const str=x=>typeof x==='string'?x.trim():'';
const arr=x=>Array.isArray(x)?x:[];
const strings=x=>arr(x).filter(v=>typeof v==='string').map(str).filter(Boolean);
const code=x=>str(x).toUpperCase();
function safeUrl(value){try{const u=new URL(value);return u.protocol==='https:'&&!u.username&&!u.password&&!['localhost','127.0.0.1','::1','[::1]'].includes(u.hostname)?u.href:''}catch{return ''}}
function el(tag,cls,text){const x=document.createElement(tag);if(cls)x.className=cls;if(text!==undefined)x.textContent=text;return x}
export function normalizeVerification(raw,isMock=false){
  const v=raw&&typeof raw==='object'&&!Array.isArray(raw)?raw:{};
  const sources=arr(v.sources).filter(x=>x&&typeof x==='object').map(x=>({id:str(x.id),title:str(x.title),publisher:str(x.publisher||x.organization),url:safeUrl(x.url),published_at:str(x.published_at),purpose:str(x.purpose||x.use_purpose),stage:x.stage==='followup'?'followup':'initial'})).filter(x=>x.id&&x.title&&x.url);
  const seen=new Set(),unique=sources.filter(x=>{if(seen.has(x.id))return false;seen.add(x.id);return true}),ids=new Set(unique.map(x=>x.id));
  const findings=arr(v.findings).filter(x=>x&&typeof x==='object').map(x=>({title:str(x.title),explanation:str(x.explanation),comparison:str(x.comparison),source_ids:strings(x.source_ids).filter(id=>ids.has(id)),open_questions:strings(x.open_questions)})).filter(x=>x.title||x.explanation||x.comparison);
  const searchCode=code(v.search_status),verifyCode=code(v.verification_status);
  let search='not_run';
  if(['SUCCESS','SUCCEEDED'].includes(searchCode))search=unique.length?'success':'partial';
  else if(searchCode==='PARTIAL')search='partial';
  else if(['NO_RESULTS','NO_RELIABLE_RESULTS'].includes(searchCode))search='no_results';
  else if(['FAILED','ERROR'].includes(searchCode))search='failed';
  let verification='not_run';
  if(['SUCCESS','SUCCEEDED'].includes(verifyCode))verification='success';
  else if(verifyCode==='PARTIAL')verification='partial';
  else if(['FAILED','ERROR'].includes(verifyCode))verification='failed';
  if(isMock){search='not_run';verification='not_run'}
  // Never expose verification findings as results unless the server says verification ran.
  const resultFindings=verification==='success'||verification==='partial'?findings:[];
  let status=isMock?'DEMO':code(v.status)||'PARTIAL';
  if(status==='COMPLETED'&&!(search==='success'&&verification==='success'&&unique.length&&resultFindings.length&&resultFindings.every(x=>x.source_ids.length)))status='PARTIAL';
  const followup=code(v.followup_search_status);return {status,search_status:search,verification_status:verification,followup_search_status:isMock?'NOT_RUN':['SUCCESS','NO_RESULTS','FAILED','NOT_RUN'].includes(followup)?followup:'NOT_RUN',sources:isMock?[]:unique,findings:resultFindings,confirmed_facts:verification==='success'||verification==='partial'?strings(v.confirmed_facts):[],open_questions:verification==='success'||verification==='partial'?strings(v.open_questions):[],limitations:strings(v.limitations)};
}
const searchText={not_run:'외부 자료 검색이 실행되지 않았습니다.',success:'외부 자료 검색을 완료했습니다.',partial:'외부 자료 검색이 부분적으로 완료됐습니다. 누락되거나 확인되지 않은 자료가 있을 수 있습니다.',no_results:'검색은 완료됐지만 관련 자료를 찾지 못했습니다.',failed:'외부 자료 검색에 실패했습니다. 연결 상태를 확인하고 다시 시도해 주세요.'};
const verifyText={not_run:'2차 검증이 실행되지 않았습니다.',success:'2차 검증이 완료됐습니다. 사건 사실이나 사기 여부가 확정된 것은 아닙니다.',partial:'2차 검증이 부분적으로 완료됐습니다. 확인되지 않은 사항이 남아 있습니다.',failed:'2차 검증에 실패했습니다. 관련 자료를 직접 확인해 주세요.'};
export function mountSimpleSources(main,raw){
  const data=raw&&typeof raw==='object'?raw:{},section=el('section','card result-card verification');
  section.append(el('h2','','외부 참고 자료'));
  const message={not_run:'외부 검색이 설정되지 않아 실행되지 않았습니다.',failed:'외부 자료 검색에 실패했습니다.',no_results:'관련 근거를 확인하지 못했습니다.',success:'검색된 공식 기관 자료입니다. 원문과 적용 여부를 직접 확인해 주세요.'};
  section.append(el('p','disclaimer',message[data.status]||message.not_run));
  if(data.status==='success')for(const source of arr(data.sources).slice(0,3)){const url=safeUrl(source.url);if(!url||!str(source.title))continue;const p=el('p',''),a=el('a','text-link',str(source.title));a.href=url;a.target='_blank';a.rel='noopener noreferrer';p.append(a,document.createTextNode(` · ${str(source.publisher)||'기관 확인 필요'}${str(source.published_at)?' · '+str(source.published_at):''}`));section.append(p)}
  section.append(el('p','disclaimer','검색 결과는 개별 사건의 사실이나 법적 판단을 입증하지 않습니다.'));
  const target=[...main.querySelectorAll('.result-card')].find(x=>x.querySelector('h2')?.textContent==='의심 정황');if(target)target.after(section);else main.append(section);
}
export function mountVerification(main,raw,isMock,mask=x=>x,options={}){
  const search=el('section','card result-card verification'),verification=el('section','card result-card verification');
  const suspicious=[...main.querySelectorAll('.result-card')].find(x=>x.querySelector('h2')?.textContent==='의심 정황');if(suspicious){suspicious.after(search);search.after(verification)}else{main.prepend(verification);main.prepend(search)}
  function render(value){
    const v=normalizeVerification(value,isMock);search.replaceChildren();verification.replaceChildren();
    search.append(el('h2','','외부 참고 근거'),el('p','notice',searchText[v.search_status]),el('p','disclaimer','외부 자료는 일반적인 참고 자료이며 이 사건의 피해나 사기 사실을 입증하지 않습니다.'));
    if(v.search_status==='no_results')search.append(el('p','','검색어와 자료 범위를 확인하거나 관련 기관의 공식 안내를 직접 찾아보세요.'));
    if(v.search_status==='not_run')search.append(el('p','badge','선택 기능'),el('p','',isMock?'데모 모드에서는 외부 검색과 참고 검토를 실행하지 않습니다.':'아직 검색을 실행하지 않아 Claude 참고 검토도 수행되지 않았습니다. 공식 자료 검색은 선택 사항입니다.'),el('p','disclaimer','사건 원문과 개인정보를 제외한 일반 검색어를 사용합니다.'));
    if(v.search_status==='not_run'&&v.limitations.length)search.append(el('p','notice',v.limitations.map(mask).join(' · ')));
    if(!isMock&&['not_run','success','failed','partial','no_results'].includes(v.search_status)&&typeof options.retry==='function'){
      const button=el('button','btn btn-secondary',v.search_status==='not_run'?'외부 자료 검색하기':'외부 검색 다시 시도');
      button.type='button';
      const message=el('p','disclaimer','검색 요약은 2차 비교를 위해 설정된 AI 서비스에 전송될 수 있습니다.');
      button.addEventListener('click',async()=>{button.disabled=true;message.textContent='검색 및 비교를 요청하고 있습니다.';try{render(await options.retry())}catch{message.textContent='요청하지 못했습니다. 서버 연결 상태를 확인해 주세요.';button.disabled=false}});
      search.append(button,message);
    }
    if(['success','partial'].includes(v.search_status))for(const source of v.sources){const item=el('article','guide');item.append(el('h3','',mask(source.title)),el('p','disclaimer',source.stage==='followup'?'추가 검색 자료 · Claude 검토 후 검색':'초기 검색 자료'),el('p','',`기관명: ${mask(source.publisher)||'미제공'}`),el('p','',`작성일: ${mask(source.published_at)||'미확인'}`),el('p','',`활용 목적: ${mask(source.purpose)||'미제공 · 자료 내용을 직접 확인해 주세요.'}`));const a=el('a','text-link',source.url);a.href=source.url;a.target='_blank';a.rel='noopener noreferrer';item.append(a);search.append(item)}
    if(v.search_status==='partial'&&!v.sources.length)search.append(el('p','','표시할 수 있는 자료가 없습니다. 검색 상태와 자료 URL을 확인해 주세요.'));
    verification.hidden=v.search_status==='not_run'&&v.verification_status==='not_run';
    verification.append(el('h2','','2차 참고 검토 결과'),el('p','notice',verifyText[v.verification_status]));
    if(v.verification_status==='not_run'&&v.search_status!=='not_run')verification.append(el('p','disclaimer',v.limitations.length?v.limitations.map(mask).join(' · '):v.search_status==='failed'?'외부 검색이 실패해 참고 검토를 실행하지 못했습니다.':v.search_status==='no_results'?'검색된 자료가 없어 참고 검토를 실행하지 못했습니다.':'Claude 설정 또는 검색 결과를 확인해 주세요.'));
    const followupText={NOT_RUN:'추가 근거 검색은 실행되지 않았습니다.',SUCCESS:'Claude가 선택한 주제로 추가 검색해 새 참고자료를 찾았습니다.',NO_RESULTS:'추가 검색을 마쳤지만 새로운 관련 자료는 찾지 못했습니다.',FAILED:'추가 검색에 실패했습니다. 기존 검색과 검토 결과는 유지됩니다.'};
    verification.append(el('p','disclaimer',followupText[v.followup_search_status]));
    if(v.followup_search_status==='SUCCESS')verification.append(el('p','disclaimer','추가 검색 자료는 Claude의 앞선 비교 이후에 검색되었으며, 그 비교에서 검토된 자료가 아닙니다.'));
    const statements=[str(options.payload?.description),str(options.payload?.chat_history)].filter(Boolean);
    const sections=[['사용자 진술',statements],['자료로 확인된 사실',v.confirmed_facts],['외부 참고 근거',v.findings.map(f=>[f.title,f.explanation||f.comparison].filter(Boolean).join(' · '))],['추가 확인 필요 사항',[...v.open_questions,...v.findings.flatMap(f=>f.open_questions)]]];
    for(const [title,items] of sections){const block=el('div','guide');block.append(el('h3','',title));if(items.length){const list=el('ul','');for(const text of items)list.append(el('li','',mask(text)));block.append(list)}else block.append(el('p','disclaimer',title==='사용자 진술'?'입력된 진술이 없습니다.':v.verification_status==='not_run'?'검증 미실행으로 제공된 내용이 없습니다.':'제공된 내용이 없습니다. 관련 자료를 직접 확인해 주세요.'));verification.append(block)}
    if(v.limitations.length)verification.append(el('p','disclaimer',`한계: ${v.limitations.map(mask).join(' · ')}`));
  }
  render(raw);
}
