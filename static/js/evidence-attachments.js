import {maskSensitive} from './utils.js';

// Files stay in this page's memory: they are not uploaded or analyzed.
export function mountEvidenceAttachments(container,textarea){
  const records=new Map();
  const make=(tag,cls,text)=>{const n=document.createElement(tag);if(cls)n.className=cls;if(text!==undefined)n.textContent=text;return n};
  function render(){
    for(const card of container.querySelectorAll('.evidence-card')){
      const details=card.querySelector('.evidence-event-details'),id=details?.dataset.id;if(!id)continue;details.hidden=true;
      const old=card.querySelector('.attachment-controls');if(old)old.remove();
      const wrap=make('div','attachment-controls'),input=document.createElement('input'),label=make('label','btn btn-secondary','캡처·파일 선택');
      input.type='file';input.accept='image/*,application/pdf';input.multiple=true;input.hidden=true;label.tabIndex=0;label.setAttribute('role','button');label.addEventListener('keydown',event=>{if(event.key==='Enter'||event.key===' '){event.preventDefault();input.click()}});label.append(input);
      const list=make('ul','attachment-list'),message=make('p','disclaimer','');message.setAttribute('role','status');
      const show=()=>{list.replaceChildren();for(const item of records.get(id)||[]){const li=make('li','attachment-item'),link=make('a','text-link',maskSensitive(item.file.name)),remove=make('button','attachment-remove','삭제');link.href=item.url;link.download=maskSensitive(item.file.name);remove.type='button';remove.setAttribute('aria-label',`${maskSensitive(item.file.name)} 삭제`);remove.addEventListener('click',()=>{URL.revokeObjectURL(item.url);records.set(id,(records.get(id)||[]).filter(x=>x!==item));show()});li.append(link,remove);list.append(li)}};
      input.addEventListener('change',()=>{const files=[...input.files];if(files.some(f=>f.size>10*1024*1024||(!f.type.startsWith('image/')&&f.type!=='application/pdf'))){message.textContent='이미지 또는 PDF 파일만 선택해 주세요. 파일당 최대 10MB입니다.';input.value='';return}const previous=records.get(id)||[];if(previous.length+files.length>5){message.textContent='항목당 최대 5개까지 선택할 수 있습니다.';input.value='';return}records.set(id,[...previous,...files.map(file=>({file,url:URL.createObjectURL(file)}))]);input.value='';message.textContent='파일을 이 화면에 보관했습니다. 필요하면 파일명을 눌러 내려받으세요.';show()});
      wrap.append(label,list,message);card.append(wrap);show();
    }
  }
  container.addEventListener('evidence-rendered',render);render();
  const info=make('p','disclaimer','선택한 파일은 서버로 전송·분석되지 않으며 새로고침하거나 화면을 닫으면 사라집니다. 원본은 기기에 보관하고, 신고할 때 파일을 직접 첨부해 주세요.');container.before(info);
  const add=make('button','btn btn-secondary','선택한 파일 이름을 진술서에 추가');add.type='button';add.addEventListener('click',()=>{const names=[...records.values()].flat().map(x=>maskSensitive(x.file.name));if(!names.length){add.textContent='선택한 파일이 없습니다';return}textarea.value+='\n\n첨부 예정 자료 (내용 직접 확인 필요)\n'+names.map(x=>'• '+x).join('\n');textarea.dispatchEvent(new Event('input',{bubbles:true}));add.textContent='파일 이름을 진술서에 추가했습니다'});textarea.after(add);
}
