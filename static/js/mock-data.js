// 데모 모드는 입력을 정리하며 사실을 검증하지 않습니다.
export function makeMockResult(payload, scenario = 'normal') {
  if (scenario === 'error') return {error:{code:'MOCK_ANALYSIS_ERROR',message:'현재 분석 서비스를 일시적으로 이용할 수 없습니다. 잠시 후 다시 시도해 주세요.'}};
  const description = typeof payload.description === 'string' ? payload.description.trim() : '';
  const counterparty = typeof payload.counterparty_info === 'string' ? payload.counterparty_info.trim() : '';
  const chat = typeof payload.chat_history === 'string' ? payload.chat_history.trim() : '';
  const account = counterparty.match(/계좌(?:번호)?\s*[:：]?\s*([0-9][0-9 -]{5,}[0-9])/)?.[1]?.trim();
  const missing = [];
  if (!description) missing.push('피해 내용');
  if (!payload.incident_date) missing.push('거래일');
  if (typeof payload.amount !== 'number') missing.push('거래 금액');
  if (!counterparty) missing.push('상대방 정보');
  if (!chat) missing.push('대화 내용');
  return {summary:description || '피해 내용 미입력',suspicious_factors:[{title:'정황 확인 필요',explanation:'입력한 내용과 대화 원문을 확인해 주세요. 데모 모드는 사기 여부나 정황을 분석하지 않습니다.'}],extracted_information:{amount:typeof payload.amount==='number'?payload.amount:null,transaction_date:payload.incident_date || null,account_number:account || null,transaction_method:null},missing_information:missing,evidence_checklist:['이체확인증 또는 결제 내역','상대방과의 대화 내역','거래 게시글 및 상대방 정보'],response_guide:scenario==='sparse'?[]:[{step:1,title:'금융기관에 즉시 문의하세요',description:'송금한 금융기관에 지급정지 및 피해구제 절차의 적용 가능 여부를 문의하세요.',source:'AI 생성'},{step:2,title:'거래 증거를 보관하세요',description:'대화, 게시글, 이체확인증을 삭제하지 말고 보관하세요.',source:'AI 생성'},{step:3,title:'신고 절차를 확인하세요',description:'경찰청 사이버범죄 신고시스템에서 신고 절차를 확인하세요.',source:'AI 생성',source_url:'https://ecrm.police.go.kr'}],statement_draft:''};
}
