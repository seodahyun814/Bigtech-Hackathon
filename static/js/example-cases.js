// Fictional demonstration records: these are not API analyses or uploaded documents.
const sample=(id,label,description,events,materials)=>({id,label,description,events,materials});
export const EXAMPLE_CASES=[
 sample('used_goods','중고거래 사기','판매자가 안전결제가 어렵다며 계좌이체를 요청했습니다. 150,000원을 송금한 뒤 물품을 받지 못했고 답장이 없습니다.',[['거래 협의','판매자가 계좌이체를 요청했습니다.'],['대금 송금','150,000원을 송금했습니다.'],['물품 미배송','물품을 받지 못했습니다.'],['연락 두절','판매자의 답장이 없습니다.']],[['판매자 대화','대화 텍스트','계좌이체 요청과 발송 관련 대화', [0,3]],['거래 게시글','이미지 설명','판매 게시글과 판매자 계정 화면', [0]],['송금 내역','금융 기록 설명','대금 송금 내역', [1]],['배송 및 환불 대화','대화 텍스트','배송 문의와 환불 요청에 관한 대화', [2,3]]]),
 sample('lease','전세사기','임대차계약이 종료됐지만 보증금을 돌려받지 못했고 임대인에게 반환을 요청한 뒤 답변이 지연되고 있습니다.',[['임대차계약 종료','계약이 종료됐습니다.'],['보증금 반환 요청','임대인에게 보증금 반환을 요청했습니다.'],['반환 지연','보증금을 돌려받지 못했고 답변이 지연되고 있습니다.']],[['임대차계약서','문서 설명','계약기간과 보증금이 기재된 가상 계약서', [0]],['등기부등본','문서 설명','계약 당시 권리관계를 확인할 자료', [0]],['보증금 송금 내역','금융 기록 설명','보증금 지급을 확인할 자료', [0]],['임대인 대화','대화 텍스트','반환 요청과 답변을 확인할 대화', [1,2]]]),
 sample('employment','취업사기','채용 담당자가 취업 연계를 약속하며 교육비를 요구해 송금했으나 이후 채용 일정이 안내되지 않았습니다.',[['채용 안내','채용 담당자가 취업 연계를 안내했습니다.'],['교육비 요구','담당자가 교육비를 요구했습니다.'],['교육비 송금','요구받은 교육비를 송금했습니다.'],['채용 일정 미안내','송금 이후 채용 일정이 안내되지 않았습니다.']],[['채용공고','이미지 설명','채용 내용이 기재된 가상 공고', [0]],['채용 담당자 대화','대화 텍스트','채용 안내와 교육비 요구 메시지', [0,1]],['교육비 송금 내역','금융 기록 설명','교육비 이체 내역', [2]],['채용 안내 문서','문서 설명','채용 조건에 관한 가상 안내문', [0,3]]]),
 sample('investment','투자사기','상대방이 고수익 투자를 권유해 투자금을 송금했으나 이후 출금 요청이 거절됐습니다.',[['투자 권유','상대방이 고수익 투자를 권유했습니다.'],['투자금 송금','투자금을 송금했습니다.'],['출금 거절','출금 요청이 거절됐습니다.']],[['투자 권유 메시지','대화 텍스트','수익을 약속한 메시지', [0]],['투자 안내문','문서 설명','투자 조건에 관한 가상 안내문', [0]],['입금 내역','금융 기록 설명','투자금 송금 기록', [1]],['출금 관련 대화','대화 텍스트','출금 요청과 거절 대화', [2]]]),
 sample('loan','대출사기','대출 상담자가 대출을 실행해 주겠다며 보증료 선입금을 요구해 돈을 송금했습니다.',[['대출 상담','대출 상담을 진행했습니다.'],['보증료 요구','상담자가 대출 실행을 위한 보증료를 요구했습니다.'],['선입금','요구받은 금액을 송금했습니다.']],[['대출 광고','이미지 설명','대출 조건을 알린 가상 광고', [0]],['상담 대화','대화 텍스트','대출 상담과 보증료 요구 메시지', [0,1]],['선입금 내역','금융 기록 설명','보증료 명목 송금 기록', [2]],['대출 안내문','문서 설명','상담자가 보낸 가상 안내문', [0,1]]])
].sort((a,b)=>['used_goods','employment','lease','investment','loan'].indexOf(a.id)-['used_goods','employment','lease','investment','loan'].indexOf(b.id));

export function exampleState(example){
 const payload={fraud_type:example.label,description:example.description,incident_date:null,amount:example.id==='used_goods'?150000:null,counterparty_info:'',chat_history:''};
 const evidence=example.materials.map(([name,type,description])=>({name,type,description,source:'가상 예시 자료'}));
 const events=example.events.map(([title,content],i)=>({event_id:`example-${i}`,title,content,original:content,date:'',time:'',people:'',source:'가상 예시 자료',status:'NEEDS_VERIFICATION',evidence_ids:example.materials.flatMap((m,j)=>m[3].includes(i)?[`evidence-${j}`]:[])}));
 const result={summary:example.description,suspicious_factors:[],extracted_information:{amount:payload.amount,transaction_date:null},missing_information:[],evidence_checklist:evidence.map(e=>e.name),evidence_metadata:evidence,response_guide:[],statement_draft:'',analysis_mode:'demo'};
 return {payload,result,events};
}
