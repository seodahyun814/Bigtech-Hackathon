import assert from 'node:assert/strict';
import {initialTimeline} from '../static/js/timeline.js';

const mismatch=initialTimeline({description:'판매 게시글에는 새 제품이라고 설명되어 120000원을 송금했습니다. 수령한 물건은 사용 흔적이 있는 중고 제품이라 설명과 달랐습니다. 판매자에게 환불을 요청했습니다.'});
assert.deepEqual(mismatch.map(e=>e.title),['대금 송금','상품 설명과 수령 물품 차이','환불 요청']);
assert.match(mismatch[0].content,/120000원을 송금/);
const delay=initialTimeline({description:'배송이 지연되고 있지만 판매자는 계속 연락하고 있습니다. 아직 상품을 받지 못했습니다.'});
assert.ok(!delay.some(e=>e.title==='연락 두절'));
console.log('Timeline refund and ongoing-contact cases passed');
