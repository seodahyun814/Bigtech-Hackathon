// 결과 화면 맨 위의 '신고 준비 현황' 카드. 서버 응답의 action_plan 을 도식으로 보여 준다.
//  ① 원형 게이지 + 한 줄 결론  ② 준비 항목 타일(확인됨/확인 필요/직접 준비)  ③ 할 일 3단계 레인
// 기관·절차 문구는 서버가 공식 가이드를 근거로 규칙으로 만든 것이며, AI가 생성하지 않는다.
const el = (tag, cls, text) => { const x = document.createElement(tag); if (cls) x.className = cls; if (text !== undefined) x.textContent = text; return x; };
const STATUS = {
  ready: { label: '확인됨', icon: '✓' },
  missing: { label: '확인 필요', icon: '!' },
  prepare: { label: '직접 준비', icon: '▤' },
};
export const PHASES = ['지금 바로', '오늘 안에', '신고 후'];
export const laneId = (when) => `lane-${PHASES.indexOf(when) + 1}`;

function validPlan(plan) {
  return plan && typeof plan === 'object' && Array.isArray(plan.readiness) && Array.isArray(plan.next_actions);
}

export function gauge(ready, total, label) {
  const percent = total ? Math.round((ready / total) * 100) : 0;
  const g = el('div', 'gauge');
  g.style.setProperty('--p', String(percent));
  g.setAttribute('role', 'img');
  g.setAttribute('aria-label', label || `${total}개 중 ${ready}개 확인`);
  const value = el('span', '', String(ready));
  value.append(el('small', '', ` / ${total}`));
  g.append(value);
  return g;
}

function readinessTile(item) {
  const st = STATUS[item.status] ? item.status : 'missing';
  const li = el('li', `r-tile ${st}`);
  const ico = el('span', 'r-ico', STATUS[st].icon);
  ico.setAttribute('aria-hidden', 'true');
  const body = el('div');
  const title = el('b', '', item.label || '');
  const sr = el('span', 'sr-only', ` (${STATUS[st].label})`);
  title.append(sr);
  body.append(title);
  if (st === 'ready' && item.value) body.append(el('span', 'r-val', item.value));
  if (st !== 'ready' && item.how_to) body.append(el('span', 'r-how', item.how_to));
  li.append(ico, body);
  return li;
}

function taskCard(action, n) {
  const card = el('article', 'task');
  const title = el('h4', 'task-title');
  title.append(el('span', 'n', String(n)), el('span', '', action.title || ''));
  card.append(title, el('p', '', action.detail || ''));
  const where = el('div', 'where');
  where.append(el('span', '', `📍 ${action.where || '-'}`));
  if (action.source_url) {
    const a = el('a', '', '바로가기');
    a.href = action.source_url; a.target = '_blank'; a.rel = 'noopener noreferrer';
    a.setAttribute('aria-label', `${action.where || action.title} 바로가기 (새 창)`);
    where.append(a);
  }
  card.append(where);
  return card;
}

export function mountActionPlan(main, plan) {
  if (!main || !validPlan(plan)) return null;
  const card = el('section', 'card result-card action-plan');
  card.id = 'action-plan';
  card.append(el('h2', '', '신고 준비 현황'));
  const body = el('div', 'ap-body');

  // ① 결론 한 줄
  const total = Number(plan.input_total) || 0, ready = Number(plan.ready_count) || 0;
  const counts = { ready: 0, missing: 0, prepare: 0 };
  plan.readiness.forEach((r) => { if (r.status in counts) counts[r.status] += 1; });
  const summary = el('div', 'ap-summary');
  const text = el('div');
  text.append(el('p', 'headline', typeof plan.headline === 'string' ? plan.headline : ''));
  const legend = el('div', 'legend');
  legend.append(
    el('span', 'status-chip status-ready', `✓ 확인됨 ${counts.ready}`),
    el('span', 'status-chip status-missing', `! 확인 필요 ${counts.missing}`),
    el('span', 'status-chip status-prepare', `▤ 직접 준비 ${counts.prepare}`),
  );
  text.append(legend);
  summary.append(gauge(ready, total, `신고에 필요한 정보 ${total}개 중 ${ready}개 확인`), text);
  body.append(summary);

  // ② 준비 항목 — 확인 필요를 먼저 보여 준다
  const order = { missing: 0, ready: 1, prepare: 2 };
  const sub1 = el('h3', 'ap-subtitle', '신고에 필요한 것');
  sub1.append(el('small', '', '빨간 항목부터 채워 주세요'));
  const grid = el('ul', 'readiness-grid');
  [...plan.readiness].sort((a, b) => (order[a.status] ?? 0) - (order[b.status] ?? 0)).forEach((r) => grid.append(readinessTile(r)));
  body.append(sub1, grid);

  // ③ 할 일 레인
  const sub2 = el('h3', 'ap-subtitle', '지금 할 일');
  sub2.append(el('small', '', '1번부터 순서대로 진행하세요'));
  const lanes = el('div', 'lanes');
  let n = 0;
  for (const when of PHASES) {
    const items = plan.next_actions.filter((a) => a.when === when);
    if (!items.length) continue;
    const lane = el('section', 'lane');
    lane.dataset.when = when;
    lane.id = laneId(when);
    const head = el('h4', 'lane-head', when);
    head.append(el('span', 'count', `${items.length}개`));
    lane.append(head);
    items.forEach((a) => lane.append(taskCard(a, ++n)));
    lanes.append(lane);
  }
  body.append(sub2, lanes);
  body.append(el('p', 'disclaimer ap-foot', '공식 안내(경찰청, 국가법령정보센터)를 근거로 정리한 순서입니다. 실제 신고와 신청은 각 기관에서 직접 진행해 주세요.'));

  card.append(body);
  main.prepend(card);
  return card;
}
