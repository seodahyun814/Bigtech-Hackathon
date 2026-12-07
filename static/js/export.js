import {API_BASE} from './config.js';
import {institutions} from './institution-data.js';

const text=v=>typeof v==='string'?v:'';
const read=(key,fallback)=>{try{return JSON.parse(sessionStorage.getItem(key)||'null')??fallback}catch{return fallback}};
const el=(tag,cls,label)=>{const x=document.createElement(tag);if(cls)x.className=cls;if(label!==undefined)x.textContent=label;return x};
const statuses={not_started:'준비 전',preparing:'준비 중',ready:'준비 완료',submitted:'접수 완료'};
const csvCell=value=>{let s=String(value??'');if(/^[\s\u0000-\u001f]*[=+\-@]/.test(s))s="'"+s;return '"'+s.replace(/"/g,'""')+'"'};

export function exportSnapshot({payload,result,platform,checked,textarea,isDemo=false,isSimple=false}){
  const timeline=read('fraud_timeline',{}),events=Array.isArray(timeline.events)?timeline.events:[],answers=timeline.answers||{},progress=read('fraud_response_progress',{}),selected=new Set([...checked.querySelectorAll('input[data-evidence]:checked')].map(x=>x.value));
  const evidence=(Array.isArray(result.evidence_checklist)?result.evidence_checklist:[]).map((name,i)=>({id:`evidence-${i}`,name:String(name),type:result.evidence_metadata?.[i]?.type||'미분류',description:result.evidence_metadata?.[i]?.description||'',source:result.evidence_metadata?.[i]?.source||'',collected:selected.has(String(name))}));
  const extra=read('fraud_preparation_fields',{}),additional=Object.entries(extra&&typeof extra==='object'?extra:{}).filter(([,v])=>typeof v==='string'&&v.trim()).map(([k,v])=>`${k}: ${v.trim()}`);
  const exportResult=additional.length?{...result,summary:[text(result?.summary),'사용자 추가 입력: '+additional.join(' / ')].filter(Boolean).join('\n')}:result;
  const procedures=isDemo||isSimple?[]:institutions.filter(x=>x.id==='financial').map(x=>({title:x.title,group:x.group,purpose:x.purpose,steps:x.steps,status:statuses[progress[x.id]]||'준비 전'}));
  return {payload,result:exportResult,platform,events,answers,questions:timeline.questions||[],evidence,procedures,statement:textarea.value,is_demo:isDemo,is_simple:isSimple};
}

function mask(value,secrets){
  let s=String(value??'');
  for(const secret of secrets.filter(Boolean).sort((a,b)=>b.length-a.length)){
    const digits=secret.replace(/\D/g,'');
    if(digits.length>=8){const pattern=digits.split('').join('[\\s.\\-]*');s=s.replace(new RegExp(`(?<!\\d)${pattern}(?!\\d)`,'g'),'[민감정보 가림]')}
    else s=s.split(secret).join('[민감정보 가림]');
  }
  return s.replace(/(?<!\d)01[016789][\s.\-]?\d{3,4}[\s.\-]?\d{4}(?!\d)/g,'[연락처 가림]').replace(/(계좌(?:번호)?\s*[:：]?\s*(?:[가-힣A-Za-z]{2,8}\s*)?)(\d[\d\s-]{6,}\d)/g,'$1[계좌번호 가림]').replace(/(?<![\d-])(?!\d{4}-\d{2}-\d{2}(?!\d))\d{2,6}[- ]\d{2,6}[- ]\d{2,8}(?:[- ]\d{1,6})?(?![\d-])/g,'[번호 가림]').replace(/(?<!\d)\d{10,20}(?!\d)/g,'[번호 가림]');
}
export function timelineCsv(data){
  const secrets=[text(data.result?.extracted_information?.account_number),text(data.result?.extracted_information?.contact),text(data.answers?.account?.value)];
  const rows=[[data.is_demo?'발생 일시 (가상 예시)':data.is_simple?'발생 일시 (간이 분석 참고용)':'발생 일시','사건 내용','정보 출처','확인 상태','관련 증거']];
  for(const event of data.events){const related=data.evidence.filter(x=>(event.evidence_ids||[]).includes(x.id)).map(x=>x.name).join(', ');rows.push([`${event.date||'날짜 미상'} ${event.time||'시간 미상'}`,event.content||'미입력',event.source||'미상',event.status==='CONFIRMED'?'사용자 확인':'확인 필요',related||'미연결'].map(x=>mask(x,secrets)))}
  return '\ufeff'+rows.map(row=>row.map(csvCell).join(',')).join('\r\n')+'\r\n';
}
function download(blob,name){const url=URL.createObjectURL(blob),a=document.createElement('a');a.href=url;a.download=name;document.body.append(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),30000)}

export function mountExports({main,payload,result,platform,checked,textarea,isDemo=false,isSimple=false}){
  const section=el('section','card result-card');section.append(el('h2','','신고·상담 준비 자료 저장'),el('p','disclaimer','금융기관 상담용: 송금 일시·금액·계좌와 경위를 정리하고, 상담 시 궁금한 점을 메모하는 참고 자료입니다.'),el('p','disclaimer','경찰 신고용: 육하원칙과 거래내역, 사건 경위를 한눈에 보고 신고서에 옮겨 적는 메모지·참고 초안입니다.'),el('p','disclaimer','공식 원본 서식이나 접수 완료 문서는 아닙니다. 계좌번호·연락처는 기본적으로 가려지며, 선택한 파일은 별도 첨부해야 합니다.'));
  const actions=el('div','hero-actions'),message=el('p','disclaimer','');message.setAttribute('role','status');
  for(const [kind,label,name] of [['report','금융기관 상담 참고 자료 PDF','금융기관-상담-참고자료.pdf'],['statement','경찰 신고 참고 초안 PDF','경찰-신고-참고초안.pdf']]){
    const button=el('button','btn btn-secondary',label);button.type='button';button.addEventListener('click',async()=>{button.disabled=true;message.textContent='파일을 준비하고 있습니다.';try{const data=exportSnapshot({payload,result,platform,checked,textarea,isDemo,isSimple});if(kind==='csv')download(new Blob([timelineCsv(data)],{type:'text/csv;charset=utf-8'}),isDemo?'가상-예시-'+name:name);else{const response=await fetch(`${API_BASE}/api/export-pdf`,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({kind,data})});if(!response.ok){let message='PDF를 만들지 못했습니다. 잠시 후 다시 시도해 주세요.';try{const body=await response.json();message=body?.error?.message||message}catch{}throw new Error(message)}download(await response.blob(),isDemo?'가상-예시-'+name:name)}message.textContent='파일 다운로드를 시작했습니다.'}catch(error){message.textContent=error.message||'파일을 만들지 못했습니다.'}finally{button.disabled=false}});actions.append(button)
  }
  const police=el('a','text-link','경찰청 사이버범죄 신고시스템으로 이동');police.href='https://ecrm.police.go.kr/minwon/main';police.target='_blank';police.rel='noopener noreferrer';section.append(actions,message,police);main.append(section);
}
