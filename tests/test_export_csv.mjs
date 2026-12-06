import assert from 'node:assert/strict';
import {timelineCsv} from '../static/js/export.js';

const output=timelineCsv({
  result:{extracted_information:{account_number:'123456-01-234567',contact:'010-1234-5678'}},
  answers:{},evidence:[{id:'evidence-0',name:'이체, 확인증'}],
  events:[{date:'2026-12-05',time:'',content:'=123456-01-234567 송금',source:'010-1234-5678',status:'CONFIRMED',evidence_ids:['evidence-0']}]
});
assert.ok(output.startsWith('\ufeff'));
assert.ok(output.includes('2026-12-05 시간 미상'));
assert.ok(output.includes('사용자 확인'));
assert.ok(output.includes('이체, 확인증'));
assert.ok(output.includes('"\'=') && !output.includes('123456-01-234567') && !output.includes('010-1234-5678'));
console.log('CSV encoding, links, masking and spreadsheet formula checks passed');
