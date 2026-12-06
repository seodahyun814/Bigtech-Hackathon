// 입력 화면 오른쪽 '신고 준비 미리보기'. 입력할 때마다 6가지 항목이 채워지는 모습을 보여 준다.
// 입력 여부만 가볍게 확인하며, 실제 판정은 서버 분석(action_plan)이 한다.
const $ = (s) => document.querySelector(s);
const val = (s) => ($(s)?.value || '').trim();
const PHONE = /01[016789][\s.-]?\d{3,4}[\s.-]?\d{4}/;
const ACCOUNT = /(?<![\d-])\d{2,6}-\d{2,6}-\d{2,8}(?![\d-])|계좌(?:번호)?\s*[:：]?\s*(?:[가-힣A-Za-z]{2,6}\s*)?\d[\d\s-]{6,}\d/;
const PLATFORM = /당근|중고나라|번개장터|번장|헬로마켓|마켓/;

function state() {
  const desc = val('#description'), cp = val('#counterparty_info'), chat = val('#chat_history');
  const text = [desc, cp, chat].join('\n');
  const accountText = text.replace(new RegExp(PHONE.source, 'g'), '');
  return {
    amount: !!val('#amount'),
    date: !!val('#incident_date'),
    account: ACCOUNT.test(accountText),
    counterparty: !!cp,
    platform: !!val('#platform') || PLATFORM.test(desc),
    chat: !!chat,
  };
}

function render() {
  const s = state();
  const items = [...document.querySelectorAll('#live-list li')];
  let on = 0;
  items.forEach((li) => { const ok = !!s[li.dataset.key]; li.classList.toggle('on', ok); if (ok) on += 1; });
  const total = items.length;
  const g = $('#live-gauge');
  if (g) g.style.setProperty('--p', String(total ? Math.round((on / total) * 100) : 0));
  const count = $('#live-count');
  if (count) { count.textContent = String(on); const small = document.createElement('small'); small.textContent = ` / ${total}`; count.append(small); }
  const text = $('#live-text');
  if (text) text.textContent = on === 0 ? '아직 확인된 정보가 없어요' : on === total ? '신고에 필요한 정보가 다 모였어요' : `${total - on}가지가 더 필요해요`;
}

const form = $('#case-form');
if (form) {
  ['input', 'change'].forEach((t) => form.addEventListener(t, render));
  // '예시로 채우기'·가상 사례 버튼은 값을 코드로 넣으므로 클릭 뒤에도 다시 그린다.
  document.addEventListener('click', () => setTimeout(render, 0));
  render();
}
