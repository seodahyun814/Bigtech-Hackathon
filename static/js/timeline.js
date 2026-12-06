const KEY='fraud_timeline';
import {API_BASE, USE_MOCK} from './config.js';
const str=v=>typeof v==='string'?v.trim():'';
const node=(tag,cls,value)=>{const x=document.createElement(tag);if(cls)x.className=cls;if(value!==undefined)x.textContent=value;return x};
const event=(id,content='',date='',source='',original='')=>({event_id:id,date,time:'',content,people:'',source,original,status:'NEEDS_VERIFICATION',evidence_ids:[]});

// Only propose an event when the input describes an action; retain the original evidence for review.
const patterns=[
  ['negotiation','거래 협의',/(?:판매|구매|거래|안전결제|가격|물건|상품).{0,30}(?:요청|제안|협의|문의|안\s*된|거부|말했|한다고|하겠다)/],
  ['payment','대금 송금',/(?:입금|송금|이체|결제)(?:했|하였|한\s*(?:뒤|후|다음)|했습니다|완료|보냈|받았|하였다)/],
  ['delivery','물품 미배송',/(?:물건|물품|상품|배송|발송|택배).{0,20}(?:받지\s*못|못\s*받|오지\s*않|안\s*왔|미배송|하지\s*않|안\s*보내|발송하지\s*않)/],
  ['mismatch','상품 설명과 수령 물품 차이',/(?:설명|광고|게시글|사진).{0,60}(?:다른|달랐|다릅|다름|중고\s*(?:제품|물건|상품).{0,8}받)/],
  ['contact','연락 두절',/(?:연락|답장|답변|회신).{0,15}(?:끊|없|두절|되지\s*않|안\s*(?:됨|됐|되)|받지\s*않)/]
];
export function initialTimeline(payload={}){
  const found=new Map();
  for(const [source,value] of [['피해 내용',payload.description],['대화 원문',payload.chat_history]]){
    for(const sentence of str(value).split(/(?<=[.!?。])\s*|\n+/).map(str).filter(Boolean)){
      for(const [id,title,re] of patterns){
        if(!re.test(sentence))continue;
        let item=found.get(id);
        if(!item){item=event(`auto-${id}`,title);item.sources=[];item.excerpts=[];found.set(id,item)}
        if(!item.sources.includes(source))item.sources.push(source);
        if(!item.excerpts.includes(sentence))item.excerpts.push(sentence);
      }
    }
  }
  return [...found.values()].map(item=>{item.source=item.sources.join(', ');item.original=item.excerpts.join('\n');delete item.sources;delete item.excerpts;return item});
}
// Unknown times remain unordered. The display explicitly warns that list placement does not prove sequence.
export function sortTimeline(events){return [...events].sort((a,b)=>{if(!a.date&&!b.date)return 0;if(!a.date)return 1;if(!b.date)return -1;return a.date.localeCompare(b.date)});}
export function makeQuestions(payload={}){const text=[payload.description,payload.chat_history].map(str).join(' ');const q=[];if(!/마지막\s*연락.{0,15}\d/.test(text))q.push({id:'last_contact',title:'판매자에게 마지막으로 연락한 시점은 언제인가요?'});if(!/(?:받지\s*못|못\s*받|배송받았|미배송)/.test(text))q.push({id:'delivery',title:'실제 상품을 배송받았나요?'});if(!/(?:환불|배송).{0,10}요청/.test(text))q.push({id:'request',title:'판매자에게 환불이나 배송을 요청했나요?'});return q}
export function mountTimeline({main,payload,evidence,checked,textarea,mask}){
  let state;try{state=JSON.parse(sessionStorage.getItem(KEY)||'null')}catch{state=null}
  if(!state||!Array.isArray(state.events))state={version:2,events:initialTimeline(payload),answers:{}};
  else if(state.version!==2){
    // Preserve user-created and edited events while replacing old unedited source-based cards.
    const originalById={description:str(payload.description),chat:str(payload.chat_history)};
    const retained=state.events.filter(e=>!['description','chat','transaction'].includes(e.event_id)||((e.event_id==='description'||e.event_id==='chat')&&str(e.content)!==originalById[e.event_id]));
    state.events=[...initialTimeline(payload),...retained];state.version=2;
  }
  state.answers=state.answers&&typeof state.answers==='object'?state.answers:{};
  state.events=state.events.map(e=>({...event(e.event_id),...e,evidence_ids:Array.isArray(e.evidence_ids)?e.evidence_ids:[]}));
  const save=()=>sessionStorage.setItem(KEY,JSON.stringify(state));
  const catalog=evidence.map((name,i)=>({id:`evidence-${i}`,name}));
  const collected=()=>new Set([...checked.querySelectorAll('input:checked')].map(x=>x.value));
  const display=x=>mask(str(x)).replace(/(계좌(?:번호)?\s*[:：]\s*)([\d][\d -]{5,}[\d])/g,(_,prefix,value)=>prefix+value.slice(0,3)+'••••'+value.slice(-2));
  const displayAnswer=(id,value)=>id==='account'&&str(value)?str(value).slice(0,3)+'••••'+str(value).slice(-2):display(value);
  const timeline=node('section','card result-card');timeline.append(node('h2','','사건 경위 타임라인'),node('p','disclaimer','입력 자료에서 찾은 행위를 사건별로 묶은 정리 초안입니다. 내용과 근거를 확인해 수정해 주세요. 날짜 또는 시간이 미상인 사건은 표시 순서가 실제 선후 관계를 뜻하지 않습니다.'));
  const list=node('div','timeline-list'),add=node('button','btn btn-secondary','사건 추가');add.type='button';timeline.append(list,add);
  const links=node('section','card result-card');links.append(node('h2','','증거자료와 사건 연결'),node('p','disclaimer','공통 증거자료 목록에서 각 자료가 관련된 사건을 선택하세요. 확보 여부는 아래 증거자료 체크리스트에서 관리합니다.'));const linkList=node('div','');links.append(linkList);
  const questions=node('section','card result-card');questions.append(node('h2','','AI 추가 확인 질문'),node('p','disclaimer','질문을 요청하면 입력한 사건 정보가 Claude에 전송됩니다. 답변은 선택한 사건에 사용자 진술로 연결되며, 모르면 건너뛸 수 있습니다.'));const qlist=node('div',''),request=node('button','btn btn-secondary','AI 질문 요청'),questionStatus=node('p','disclaimer','');request.type='button';questions.append(request,questionStatus,qlist);
  main.querySelector('.result-card').after(timeline);timeline.after(links);links.after(questions);
  let dirty=typeof state.draft==='string',updating=false;if(dirty)textarea.value=state.draft;
  const note=node('p','disclaimer','타임라인을 변경하면 초안이 갱신됩니다. 초안을 직접 수정한 뒤에는 자동 갱신을 멈춥니다.'),refresh=node('button','btn btn-secondary','타임라인 내용으로 초안 다시 만들기');refresh.type='button';refresh.hidden=!dirty;textarea.before(note);textarea.after(refresh);
  const field=(parent,label,value,onchange,type='text')=>{const wrap=node('label','timeline-field'),input=document.createElement(type==='textarea'?'textarea':'input');if(type!=='textarea')input.type=type;input.value=type==='date'||type==='time'?str(value):display(value);wrap.append(node('span','',label),input);parent.append(wrap);input.addEventListener('change',()=>onchange(input.value));};
  function renderEvents(){list.replaceChildren();const ordered=sortTimeline(state.events);if(!ordered.length)list.append(node('p','disclaimer','정리된 사건이 없습니다. 사건을 직접 추가해 주세요.'));for(const e of ordered){const item=node('article','timeline-item');item.append(node('div','timeline-meta',`${e.date||'날짜 미상'} · ${e.time||'시간 미상'} · ${e.status==='CONFIRMED'?'사용자 확인':'확인 필요'}`));const form=node('div','timeline-form');field(form,'사건 내용',e.content,v=>{e.content=v;change(true)},'textarea');const row=node('div','two-col');field(row,'발생 날짜',e.date,v=>{e.date=v;change(true)},'date');field(row,'발생 시간',e.time,v=>{e.time=v;change(true)},'time');form.append(row);field(form,'관련 인물',e.people,v=>{e.people=v;change()});field(form,'정보 출처',e.source,v=>{e.source=v;change()});const wrap=node('label','timeline-field'),select=document.createElement('select');wrap.append(node('span','','확인 상태'),select);for(const [value,label] of [['NEEDS_VERIFICATION','확인 필요'],['CONFIRMED','사용자 확인']]){const option=node('option','',label);option.value=value;select.append(option)}select.value=e.status==='CONFIRMED'?'CONFIRMED':'NEEDS_VERIFICATION';select.addEventListener('change',()=>{e.status=select.value;change(true)});form.append(wrap);item.append(form);for(const [id,note] of Object.entries(e.answer_notes||{})){item.append(node('p','disclaimer',`추가 답변 · 사용자 진술: ${display(note.question)} — ${displayAnswer(id,note.value)}`))}if(e.original){const details=node('details','');details.append(node('summary','','입력 근거 확인'),node('p','source-text',display(e.original)));item.append(details)}const remove=node('button','btn btn-secondary','사건 삭제');remove.type='button';remove.addEventListener('click',()=>{state.events=state.events.filter(x=>x!==e);for(const a of Object.values(state.answers))if(a.event_id===e.event_id){a.event_id='';a.status='unanswered'}change(true);renderQuestions()});item.append(remove);list.append(item)}}
  function renderLinks(){linkList.replaceChildren();if(!catalog.length)linkList.append(node('p','disclaimer','연결할 증거자료가 없습니다.'));for(const ev of catalog){const group=node('fieldset','evidence-links');group.append(node('legend','',`${ev.name} · ${collected().has(ev.name)?'확보 체크됨':'확보 여부 확인 필요'}`));if(!state.events.length)group.append(node('p','disclaimer','먼저 사건을 추가해 주세요.'));for(const e of sortTimeline(state.events)){const label=node('label','check-item'),box=document.createElement('input');box.type='checkbox';box.checked=e.evidence_ids.includes(ev.id);box.addEventListener('change',()=>{e.evidence_ids=box.checked?[...new Set([...e.evidence_ids,ev.id])]:e.evidence_ids.filter(x=>x!==ev.id);change()});label.append(box,node('span','',`${display(e.content)||'내용 미입력'} · ${e.date||'날짜 미상'}`));group.append(label)}linkList.append(group)}}
  function renderQuestions(){
    qlist.replaceChildren();
    for(const q of Array.isArray(state.questions)?state.questions:[]){
      const current=state.answers[q.id]||{},box=node('div','guide'),label=node('label','form-label',q.title),input=document.createElement(q.id==='account'?'input':'textarea');
      if(q.id==='account'){input.type='password';input.autocomplete='off'}
      input.value=current.value||'';input.placeholder='알고 있는 내용만 입력해 주세요';label.append(input);
      const targetLabel=node('label','timeline-field'),select=document.createElement('select');targetLabel.append(node('span','','관련 사건'),select);
      const empty=node('option','','연결할 사건 선택');empty.value='';select.append(empty);
      for(const e of state.events){const opt=node('option','',display(e.content)||'내용 미입력');opt.value=e.event_id;select.append(opt)}select.value=current.event_id||'';
      const saveButton=node('button','btn btn-secondary','답변 저장'),unknown=node('button','btn btn-secondary','모름'),skip=node('button','btn btn-secondary','건너뛰기'),status=node('p','disclaimer',current.status==='unknown'?'모름':current.status==='skipped'?'건너뜀':current.status==='answered'?'답변 저장됨':'');
      for(const b of [saveButton,unknown,skip])b.type='button';
      const detach=()=>{for(const e of state.events)if(e.answer_notes)delete e.answer_notes[q.id]};
      saveButton.addEventListener('click',()=>{const value=input.value.trim();if(!value||!select.value){status.textContent='답변과 관련 사건을 선택해 주세요.';return}const target=state.events.find(e=>e.event_id===select.value);if(!target){status.textContent='관련 사건을 다시 선택해 주세요.';return}detach();target.answer_notes=target.answer_notes||{};target.answer_notes[q.id]={question:q.title,value};state.answers[q.id]={status:'answered',value,event_id:target.event_id};status.textContent='사용자 진술로 사건에 연결했습니다.';change(true)});
      for(const [button,value,labelText] of [[unknown,'unknown','모름'],[skip,'skipped','건너뜀']])button.addEventListener('click',()=>{detach();state.answers[q.id]={status:value,value:''};input.value='';select.value='';status.textContent=labelText;change(true)});
      box.append(label,targetLabel,saveButton,unknown,skip,status);qlist.append(box);
    }
  }
  request.addEventListener('click',async()=>{
    if(USE_MOCK){questionStatus.textContent='데모 모드에서는 AI 질문을 실행하지 않습니다.';return}
    request.disabled=true;questionStatus.textContent='입력 내용을 확인하고 있습니다.';
    try{const excluded=Object.entries(state.answers).filter(([,a])=>['answered','unknown','skipped'].includes(a.status)).map(([id])=>id).filter(id=>['account','last_contact','delivery','refund_request'].includes(id));
      const response=await fetch(`${API_BASE}/api/followup-questions`,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({case:payload,excluded})});
      const data=await response.json();if(!response.ok)throw new Error(data?.error?.message||'AI 질문 요청에 실패했습니다.');
      state.questions=Array.isArray(data.questions)?data.questions.filter(q=>q&&typeof q.id==='string'&&typeof q.title==='string'):[];
      questionStatus.textContent=state.questions.length?'필요한 질문만 표시합니다.':'추가로 제안할 질문이 없습니다.';save();renderQuestions();
    }catch(error){questionStatus.textContent=error.message||'AI 질문을 불러오지 못했습니다. 다시 시도해 주세요.'}finally{request.disabled=false}
  });
  function generatedDraft(){const selected=collected();const lines=sortTimeline(state.events).map(e=>`• ${e.date||'날짜 미상'} ${e.time||'시간 미상'} | ${display(e.content)||'[내용 미입력]'}\n  관련 인물: ${display(e.people)||'미상'} | 출처: ${display(e.source)||'미상'} | ${e.status==='CONFIRMED'?'사용자 확인':'확인 필요'}${Object.entries(e.answer_notes||{}).map(([id,n])=>`\n  추가 답변 (사용자 진술): ${display(n.question)} — ${displayAnswer(id,n.value)}`).join('')}`);const evidenceLines=catalog.filter(ev=>selected.has(ev.name)||state.events.some(e=>e.evidence_ids.includes(ev.id))).map(ev=>`${ev.name} (${selected.has(ev.name)?'확보 체크':'확보 여부 확인 필요'}) — 관련 사건: ${state.events.filter(e=>e.evidence_ids.includes(ev.id)).map(e=>display(e.content)||'내용 미입력').join(', ')||'미연결'}`);return `A. 사건 경위 (시간 미상 사건의 선후 관계 확인 필요)\n${lines.join('\n\n')||'[사건 미입력]'}\n\nB. 증거자료\n${evidenceLines.join('\n')||'[직접 확인 후 입력해 주세요]'}\n\nC. 추가 확인 답변\n${(state.questions||[]).map(q=>`${q.title}\n${state.answers[q.id]?.status==='answered'?displayAnswer(q.id,state.answers[q.id].value):state.answers[q.id]?.status==='unknown'?'모름':state.answers[q.id]?.status==='skipped'?'건너뜀':'[미입력]'}`).join('\n')||'[없음]'}\n\nD. 원래 입력 내용\n${display(payload.description)||'[미입력]'}\n\n대화 원문\n${display(payload.chat_history)||'[미입력]'}`}
  function sync(){if(dirty){refresh.hidden=false;return}updating=true;textarea.value=generatedDraft();updating=false}
  function change(render=false){save();if(render){renderEvents();renderLinks()}sync()}
  textarea.addEventListener('input',()=>{if(!updating){dirty=true;state.draft=textarea.value;save();refresh.hidden=false}});refresh.addEventListener('click',()=>{if(!confirm('직접 수정한 진술서 내용이 현재 타임라인 내용으로 대체됩니다. 계속할까요?'))return;dirty=false;delete state.draft;save();refresh.hidden=true;sync()});
  add.addEventListener('click',()=>{state.events.push(event(`user-${Date.now()}-${Math.random().toString(36).slice(2,8)}`,'','','사용자 추가'));change(true);renderQuestions()});checked.addEventListener('change',()=>{renderLinks();sync()});renderEvents();renderLinks();renderQuestions();sync();save();
}
