// 결과 화면 구조 정리 (result.js 가 카드를 그린 뒤 실행된다)
//  - 맨 위 요약 대시보드: 준비율 게이지, 핵심 수치, 할 일 3단계 흐름
//  - 카드 14개를 4개 그룹(준비 → 분석 → 증거·대응 → 신고 서류)으로 묶고 번호 머리글을 붙인다
//  - 왼쪽에 고정 목차(현재 위치 표시), 모바일은 상단 칩 목차
// 카드 요소 자체는 옮기기만 하므로 각 카드의 기능(체크, 편집, 내보내기)은 그대로 동작한다.
import { gauge, PHASES, laneId } from './action-plan.js';

const el = (tag, cls, text) => { const x = document.createElement(tag); if (cls) x.className = cls; if (text !== undefined) x.textContent = text; return x; };

// 카드 제목으로 그룹을 정한다. 팀원 작업으로 바뀐 제목(괄호 뒤쪽)도 함께 둔다.
const GROUPS = [
  { id: 'group-ready', title: '신고 준비', desc: '무엇이 준비됐고, 지금 무엇을 해야 하는지', cards: ['신고 준비 현황', '신고와 문의 준비', '상대방 신고 이력 확인'] },
  { id: 'group-analysis', title: '사건 분석', desc: '입력한 대화에서 찾은 정황과 거래 정보', cards: ['피해 상황 요약', '의심 정황', '외부 참고 근거', '2차 참고 검토 결과', '핵심 거래 정보', '누락 정보', '사건 경위 타임라인', 'AI 추가 확인 질문'] },
  { id: 'group-response', title: '증거와 대응', desc: '확보할 증거와 기관별 대응 절차', cards: ['증거자료 관리', '증거자료 준비', '대응 가이드', '기관별 피해 대응 안내'] },
  { id: 'group-docs', title: '신고 서류', desc: '경찰서에 가져갈 초안과 정리 자료', cards: ['진술서 초안', '경찰 신고 참고 초안', '사건 정리 자료 저장', '신고·상담 준비 자료 저장'] },
];

const MODE_LABEL = { llm: 'AI 분석', rule_based: '기본 분석', simple: '간이 분석' };

function readCase() {
  try { return JSON.parse(sessionStorage.getItem('fraud_case') || 'null') || null; } catch { return null; }
}

function titleOf(card) {
  const h = card.querySelector(':scope > h2');
  return h ? h.textContent.trim() : '';
}

function buildOverview(stored) {
  const payload = stored?.payload && typeof stored.payload === 'object' ? stored.payload : {};
  const result = stored?.result && typeof stored.result === 'object' ? stored.result : {};
  const plan = result.action_plan;
  const box = el('section', 'overview');
  box.setAttribute('aria-label', '분석 결과 한눈에 보기');

  const head = el('div', 'overview-head');
  if (plan && Array.isArray(plan.readiness)) {
    const total = Number(plan.input_total) || 0, ready = Number(plan.ready_count) || 0;
    box.append(gauge(ready, total, `신고에 필요한 정보 ${total}개 중 ${ready}개 확인`));
    head.append(el('h2', '', ready === total ? '신고에 필요한 정보가 모두 확인됐어요' : `신고 전에 ${total - ready}가지 정보를 더 확인하세요`));
    head.append(el('p', '', typeof plan.headline === 'string' ? plan.headline : ''));
  } else {
    head.append(el('h2', '', '분석 결과 한눈에 보기'));
    head.append(el('p', '', '아래 순서대로 사건 분석, 증거와 대응, 신고 서류를 확인하세요.'));
  }

  const suspicious = Array.isArray(result.suspicious_factors) ? result.suspicious_factors.length : 0;
  const mode = stored?.analysis_mode === 'DEMO' ? '예시 사례' : (MODE_LABEL[result.analysis_mode] || '분석');
  const kpis = el('div', 'kpis');
  [
    ['피해 금액', Number.isFinite(payload.amount) ? `${payload.amount.toLocaleString('ko-KR')}원` : '미입력'],
    ['거래일', payload.incident_date || '미입력'],
    ['의심 정황', `${suspicious}개`],
    ['분석 방식', mode],
  ].forEach(([k, v]) => { const d = el('div', 'kpi'); d.append(el('b', '', k), el('span', '', v)); kpis.append(d); });
  head.append(kpis);
  box.append(head);

  if (plan && Array.isArray(plan.next_actions) && plan.next_actions.length) {
    const flow = el('ol', 'phase-flow');
    flow.setAttribute('aria-label', '할 일 순서');
    PHASES.forEach((when, i) => {
      const items = plan.next_actions.filter((a) => a.when === when);
      if (!items.length) return;
      const li = el('li');
      const a = el('a');
      a.href = `#${laneId(when)}`;
      const txt = el('span');
      txt.append(el('small', '', `${when} (${items.length}개)`), el('strong', '', items[0].title || ''));
      a.append(el('span', 'phase-num', String(i + 1)), txt);
      li.append(a);
      flow.append(li);
    });
    box.append(flow);
  }
  return box;
}

function groupCards(main) {
  const cards = [...main.querySelectorAll(':scope > section.card')];
  const groupOf = new Map();
  let last = GROUPS[1];
  for (const card of cards) {
    const t = titleOf(card);
    const g = GROUPS.find((x) => x.cards.includes(t)) || last;
    groupOf.set(card, g);
    last = g;
  }
  const rank = (card) => { const g = groupOf.get(card); const i = g.cards.indexOf(titleOf(card)); return i < 0 ? 99 : i; };
  const nav = [];
  let n = 0;
  for (const g of GROUPS) {
    const members = cards.filter((c) => groupOf.get(c) === g).sort((a, b) => rank(a) - rank(b));
    if (!members.length) continue;
    n += 1;
    const header = el('div', 'section-group');
    header.id = g.id;
    const text = el('div');
    text.append(el('h2', '', g.title), el('p', '', g.desc));
    header.append(el('span', 'group-index', String(n).padStart(2, '0')), text);
    main.append(header);
    const links = [];
    members.forEach((card, i) => {
      if (!card.id) card.id = `${g.id}-${i + 1}`;
      main.append(card);
      if (!card.hidden && card.getBoundingClientRect().height > 0) links.push({ id: card.id, title: titleOf(card) });
    });
    nav.push({ ...g, n, links });
  }
  return nav;
}

function buildNav(nav) {
  const box = el('nav', 'result-nav');
  box.setAttribute('aria-label', '결과 목차');
  box.append(el('h2', '', '목차'));
  const ol = el('ol');
  for (const g of nav) {
    ol.append(el('li', 'nav-group', `${String(g.n).padStart(2, '0')} ${g.title}`));
    for (const l of g.links) {
      const li = el('li'), a = el('a', '', l.title);
      a.href = `#${l.id}`; a.dataset.target = l.id;
      li.append(a); ol.append(li);
    }
  }
  box.append(ol);
  return box;
}

function buildChipNav(nav) {
  const box = el('nav', 'chip-nav');
  box.setAttribute('aria-label', '결과 그룹 바로가기');
  for (const g of nav) {
    const a = el('a', '', `${String(g.n).padStart(2, '0')} ${g.title}`);
    a.href = `#${g.id}`; a.dataset.group = g.id;
    box.append(a);
  }
  return box;
}

function wrapSource(side) {
  const details = el('details', 'case-source');
  const summary = el('summary', '', '입력한 원문 보기');
  details.append(summary);
  [...side.childNodes].forEach((node) => details.append(node));
  if (window.matchMedia('(max-width: 700px)').matches) details.open = true;
  side.append(details);
}

function spy(main, nav, sideNav, chipNav) {
  if (!('IntersectionObserver' in window)) return;
  const links = new Map([...sideNav.querySelectorAll('a[data-target]')].map((a) => [a.dataset.target, a]));
  const chips = [...chipNav.querySelectorAll('a')];
  const groupOfCard = new Map();
  nav.forEach((g) => g.links.forEach((l) => groupOfCard.set(l.id, g.id)));
  const visible = new Set();
  const io = new IntersectionObserver((entries) => {
    entries.forEach((e) => (e.isIntersecting ? visible.add(e.target.id) : visible.delete(e.target.id)));
    const order = [...links.keys()];
    const current = order.find((id) => visible.has(id));
    if (!current) return;
    links.forEach((a, id) => a.classList.toggle('active', id === current));
    chips.forEach((c) => c.classList.toggle('active', c.dataset.group === groupOfCard.get(current)));
  }, { rootMargin: '-90px 0px -55% 0px' });
  links.forEach((_, id) => { const t = document.getElementById(id); if (t) io.observe(t); });
}

function enhance() {
  const root = document.getElementById('result-root');
  const main = root?.querySelector('.result-main');
  const side = root?.querySelector('.case-panel');
  if (!root || !main || !side || root.dataset.enhanced) return false;
  root.dataset.enhanced = '1';
  const stored = readCase();
  root.before(buildOverview(stored));
  // 요약 대시보드가 같은 게이지·결론을 보여 주므로 카드 안의 중복 요약은 뺀다.
  if (stored?.result?.action_plan) main.querySelector('#action-plan .ap-summary')?.remove();
  const nav = groupCards(main);
  wrapSource(side);
  const sideNav = buildNav(nav);
  side.prepend(sideNav);
  const chipNav = buildChipNav(nav);
  main.prepend(chipNav);
  spy(main, nav, sideNav, chipNav);
  return true;
}

if (!enhance()) {
  // result.js 가 비동기로 그리는 경우를 대비해 한 번 더 기다린다.
  const mo = new MutationObserver(() => { if (enhance()) mo.disconnect(); });
  const target = document.getElementById('result-root');
  if (target) mo.observe(target, { childList: true, subtree: true });
}
