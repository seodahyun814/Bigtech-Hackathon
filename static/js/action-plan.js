// 결과 화면 맨 위의 '신고 준비 현황' 카드. 서버 응답의 action_plan 을 그대로 보여 준다.
// 기관·절차 문구는 서버가 공식 가이드를 근거로 규칙으로 만든 것이며, AI가 생성하지 않는다.
const el = (tag, cls, text) => { const x = document.createElement(tag); if (cls) x.className = cls; if (text !== undefined) x.textContent = text; return x; };
const STATUS = { ready: ['확인됨', 'status-ready'], missing: ['확인 필요', 'status-missing'], prepare: ['직접 준비', 'status-prepare'] };
const WHEN_ORDER = ['지금 바로', '오늘 안에', '신고 후'];

function validPlan(plan) {
  return plan && typeof plan === 'object' && Array.isArray(plan.readiness) && Array.isArray(plan.next_actions);
}

export function mountActionPlan(main, plan) {
  if (!main || !validPlan(plan)) return null;
  const card = el('section', 'card result-card action-plan');
  card.id = 'action-plan';
  card.append(el('h2', '', '신고 준비 현황'));

  const total = Number(plan.input_total) || 0, ready = Number(plan.ready_count) || 0;
  const percent = total ? Math.round((ready / total) * 100) : 0;
  const score = el('div', 'readiness-score');
  score.append(el('strong', '', `${ready} / ${total}`), el('span', '', typeof plan.headline === 'string' ? plan.headline : ''));
  const bar = el('div', 'progress'), fill = el('span');
  fill.style.width = `${percent}%`;
  bar.append(fill);
  bar.setAttribute('role', 'progressbar');
  bar.setAttribute('aria-valuenow', String(percent));
  bar.setAttribute('aria-valuemin', '0');
  bar.setAttribute('aria-valuemax', '100');
  card.append(score, bar);

  const list = el('ul', 'readiness-list');
  for (const item of plan.readiness) {
    const [label, cls] = STATUS[item.status] || STATUS.missing;
    const li = el('li', 'readiness-item');
    const head = el('div', 'readiness-head');
    head.append(el('span', `status-chip ${cls}`, label), el('b', '', item.label || ''));
    if (item.value) head.append(el('span', 'readiness-value', item.value));
    li.append(head);
    if (item.status !== 'ready' && item.how_to) li.append(el('p', 'readiness-how', item.how_to));
    list.append(li);
  }
  card.append(list);

  card.append(el('h3', 'group-title', '지금 할 일'));
  const actions = [...plan.next_actions].sort((a, b) => WHEN_ORDER.indexOf(a.when) - WHEN_ORDER.indexOf(b.when));
  const ol = el('ol', 'action-list');
  for (const a of actions) {
    const li = el('li', 'action-item');
    const head = el('div', 'action-head');
    head.append(el('span', 'when-chip', a.when || ''), el('strong', '', a.title || ''));
    li.append(head, el('p', '', a.detail || ''));
    const where = el('p', 'action-where', `어디서: ${a.where || '-'}`);
    if (a.source_url) {
      const link = el('a', 'text-link', ' 바로가기');
      link.href = a.source_url; link.target = '_blank'; link.rel = 'noopener noreferrer';
      where.append(link);
    }
    li.append(where);
    ol.append(li);
  }
  card.append(ol, el('p', 'disclaimer', '공식 안내(경찰청·국가법령정보센터)를 근거로 정리한 순서입니다. 실제 신고와 신청은 각 기관에서 직접 진행해 주세요.'));

  main.prepend(card);
  return card;
}
