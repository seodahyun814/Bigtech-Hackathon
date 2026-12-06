import assert from 'node:assert/strict';
import {EXAMPLE_CASES,exampleState} from '../static/js/example-cases.js';

assert.equal(EXAMPLE_CASES.length,5);
assert.equal(new Set(EXAMPLE_CASES.map(x=>x.id)).size,5);
for(const example of EXAMPLE_CASES){
 const {payload,result,events}=exampleState(example);
 assert.equal(payload.fraud_type,example.label);
 assert.equal(result.analysis_mode,'demo');
 assert.ok(events.length&&result.evidence_metadata.length);
 for(const event of events){assert.equal(event.date,'');assert.equal(event.source,'가상 예시 자료');for(const id of event.evidence_ids)assert.ok(Number(id.split('-')[1])<result.evidence_checklist.length)}
 assert.ok(result.evidence_metadata.every(e=>e.source==='가상 예시 자료'&&e.type&&e.description));
}
console.log('Five explicitly fictional example cases and evidence links passed');
