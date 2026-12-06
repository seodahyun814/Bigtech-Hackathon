import assert from 'node:assert/strict';
import {exportSnapshot} from '../static/js/export.js';

const storage={fraud_preparation_fields:JSON.stringify({'입금 시각':'오후 2시'}),fraud_timeline:JSON.stringify({events:[],answers:{}})};
globalThis.sessionStorage={getItem:key=>storage[key]??null};
const result={summary:'사용자 원래 요약',evidence_checklist:['이체확인증']};
const data=exportSnapshot({payload:{description:'사용자 입력'},result,platform:'',checked:{querySelectorAll:()=>[]},textarea:{value:'수정한 진술서'}});
assert.match(data.result.summary,/사용자 추가 입력: 입금 시각: 오후 2시/);
assert.equal(result.summary,'사용자 원래 요약');
assert.equal(data.statement,'수정한 진술서');
assert.deepEqual(data.evidence.map(x=>x.name),['이체확인증']);
console.log('Additional input is exported without changing the original result');
