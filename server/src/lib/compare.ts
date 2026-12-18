// 오늘 탭 타임라인의 계획·실행 나란히 보기: 높이 계산. 폰 TimelineList.kt 의 CompareTimeline 과 같은 규칙.
//
// 시간에 비례해 높이를 주지 않는다. 카드가 시작·끝나는 시각의 정시에만 눈금(숫자)이 있고, 정시끼리는 HOUR_GAP 만 띄운다
// (수면처럼 긴 블록도 안 길어지고 계획·실행의 차이만 보임). 같은 쪽에서 위 카드와 아래 카드가 모자라게 붙는 곳만
// 그 사이 눈금 간격을 고르게 늘린다. 앞 카드 끝 시각과 뒤 카드 시작 시각이 같으면 그 시각에서 끝 위치와 시작 위치를 떼어 놓는다.

export type Lane = "PLAN" | "DONE";

export interface LCell {
  lane: Lane;
  start: number; // 분
  end: number; // 분 (끝이 없으면 start+10, 최소 start+1)
  hasEnd: boolean;
  h: number; // 카드 높이(px)
  cat?: boolean; // 카테고리 카드: 점 아래로 카드 바닥이 더 내려오므로 다음 카드와의 간격을 CAT_EXTRA 만큼 더 둠
}

export const HOUR_GAP = 16; // 이웃한 정시 숫자 사이 기본 간격
export const CARD_TOP_OFF = 21; // 카드 맨 위는 시작 점보다 이만큼 위
export const AXIS_PAD = 10; // 시간 줄 위·아래 여유 (점 반지름 + 번짐)
export const CARD_GAP_V = 8; // 같은 쪽 위아래 카드 사이 최소 간격
export const MIN_LINE = 16; // 시간이 짧아도 시작 점과 끝 점 사이는 이만큼
export const LABEL_GAP = 28; // 앞 카드 끝 점과 뒤 카드 시작 점 사이 최소 간격
export const CAT_EXTRA = 8; // 카테고리 카드 아래 추가 간격
export const CONN_PAD = 8; // 끝 점·시작 점에서 점선이 시작·끝나기까지

export interface Placed {
  cy: number; // 시작 점의 y
  ye: number; // 끝 점의 y (끝이 없으면 cy 와 같음, 있으면 최소 MIN_LINE 아래)
  next: number; // 점선으로 이을 같은 쪽 다음 카드의 인덱스 (없으면 -1)
}

export interface Layout {
  cells: Placed[];
  hours: { h: number; y: number }[]; // 눈금 숫자(정시)와 y
  height: number; // 카드·시간 줄·숫자가 다 들어가는 높이
}

// cells 는 시작 시각순(같으면 끝 시각순)이어야 함. y0 는 맨 위 카드의 시작 점이 놓일 y
export function layoutCompare(cells: LCell[], y0: number): Layout {
  const n = cells.length;
  if (n === 0) return { cells: [], hours: [], height: 0 };

  const chipSet = new Set<number>();
  for (const c of cells) {
    chipSet.add(Math.floor(c.start / 60));
    if (c.hasEnd) chipSet.add(Math.floor(c.end / 60));
  }
  const chipHours = [...chipSet].sort((a, b) => a - b);
  const nodeSet = new Set<number>(chipHours.map((h) => h * 60));
  for (const c of cells) {
    nodeSet.add(c.start);
    if (c.hasEnd) nodeSet.add(c.end);
  }
  const nodes = [...nodeSet].sort((a, b) => a - b);
  const nn = nodes.length;
  const idx = new Map(nodes.map((m, i) => [m, i]));

  // 기본 간격: 이웃한 정시 사이가 HOUR_GAP, 그 사이 시각은 시간 비례로 나눔. 마지막 정시 아래는 1시간 = HOUR_GAP
  const gapAfter = new Array<number>(nn).fill(0);
  const jump = new Array<number>(nn).fill(0);
  let prevChip = -1;
  for (let k = 0; k < nn; k++) {
    if (nodes[k] % 60 !== 0) continue;
    if (prevChip >= 0) for (let q = prevChip; q < k; q++) gapAfter[q] = (HOUR_GAP * (nodes[q + 1] - nodes[q])) / (nodes[k] - nodes[prevChip]);
    prevChip = k;
  }
  if (prevChip >= 0) for (let q = prevChip; q < nn - 1; q++) gapAfter[q] = (HOUR_GAP * (nodes[q + 1] - nodes[q])) / 60;

  const sIdx = cells.map((c) => idx.get(c.start)!);
  const eIdx = cells.map((c, i) => (c.hasEnd ? idx.get(c.end)! : sIdx[i]));
  const ps = new Array<number>(nn).fill(0); // k 시각에 시작하는 카드의 높이
  const pe = new Array<number>(nn).fill(0); // k 시각에 끝나는 카드의 높이 (jump 만큼 위)
  const solve = () => {
    let p = 0;
    for (let k = 0; k < nn; k++) {
      pe[k] = p;
      ps[k] = p + jump[k];
      p = ps[k] + gapAfter[k];
    }
  };
  // from 시각 ~ to 시각 사이 눈금 간격들에 v 를 고르게 나눠 늘림 (같은 시각이면 그 시각의 jump)
  const spread = (from: number, to: number, v: number) => {
    if (to <= from) {
      jump[to] += v;
    } else {
      const d = v / (to - from);
      for (let k = from; k < to; k++) gapAfter[k] += d;
    }
  };
  const lineEnd = (i: number) => {
    const y = ps[sIdx[i]];
    return !cells[i].hasEnd ? y : Math.max(pe[eIdx[i]], y + MIN_LINE);
  };

  const lanes: Lane[] = ["PLAN", "DONE"];
  // 앞 카드 끝 시각과 뒤 카드 시작 시각이 같은 곳은 처음부터 점 사이를 띄움
  for (const lane of lanes) {
    let a = -1;
    for (let i = 0; i < n; i++) {
      if (cells[i].lane !== lane) continue;
      if (a >= 0 && cells[a].hasEnd && cells[a].end === cells[i].start) jump[sIdx[i]] = Math.max(jump[sIdx[i]], LABEL_GAP + (cells[a].cat ? CAT_EXTRA : 0));
      a = i;
    }
  }
  solve();
  let guard = 0;
  let changed = true;
  while (changed && guard++ < 400) {
    changed = false;
    // 시작 점과 끝 점 사이는 기본적으로 카드 길이만큼 (위쪽 리본 가운데 ↔ 아래쪽 같은 높이). 시간이 짧아 모자라면 그 구간 눈금 간격을 늘림
    for (let i = 0; i < n; i++) {
      if (!cells[i].hasEnd || sIdx[i] >= eIdx[i]) continue;
      const lenNeed = cells[i].h - 2 * CARD_TOP_OFF - (pe[eIdx[i]] - ps[sIdx[i]]);
      if (lenNeed > 0.5) {
        spread(sIdx[i], eIdx[i], lenNeed);
        solve();
        changed = true;
      }
    }
    for (const lane of lanes) {
      let a = -1;
      for (let i = 0; i < n; i++) {
        if (cells[i].lane !== lane) continue;
        if (a >= 0) {
          if (cells[a].hasEnd && cells[a].end <= cells[i].start) {
            const labNeed = LABEL_GAP + (cells[a].cat ? CAT_EXTRA : 0) - (ps[sIdx[i]] - lineEnd(a));
            if (labNeed > 0.5) {
              const endDecides = pe[eIdx[a]] >= ps[sIdx[a]] + MIN_LINE;
              spread(endDecides ? eIdx[a] : sIdx[a], sIdx[i], labNeed);
              solve();
              changed = true;
            }
          }
          const stepNeed = cells[a].h + CARD_GAP_V - (ps[sIdx[i]] - ps[sIdx[a]]); // 위 카드 높이만큼 아래로
          // 같은 쪽에서 시작 시각이 똑같은 카드 둘은 간격으로 못 떼어 놓음 (벌려도 같이 밀려 끝나지 않음) → 건너뜀
          if (stepNeed > 0.5 && sIdx[a] !== sIdx[i]) {
            spread(sIdx[a], sIdx[i], stepNeed);
            solve();
            changed = true;
          }
        }
        a = i;
      }
    }
  }

  const off = y0 - ps[sIdx[0]];
  const placed: Placed[] = cells.map((_, i) => ({ cy: off + ps[sIdx[i]], ye: off + lineEnd(i), next: -1 }));
  for (const lane of lanes) {
    const mine = cells.map((_, i) => i).filter((i) => cells[i].lane === lane);
    mine.forEach((i, k) => {
      const j = mine[k + 1];
      if (j === undefined) return;
      // 다음 카드가 이 카드가 끝나기 전에 시작하면(겹침) 끝 줄을 다음 카드 시작 점 위에서 자름
      if (cells[j].start < cells[i].end) placed[i].ye = Math.max(placed[i].cy, Math.min(placed[i].ye, off + ps[sIdx[j]] - LABEL_GAP));
      if (cells[i].hasEnd && cells[j].start >= cells[i].end) placed[i].next = j;
    });
  }
  const hours = chipHours.map((h) => ({ h, y: off + ps[idx.get(h * 60)!] }));
  let height = 0;
  placed.forEach((p, i) => {
    height = Math.max(height, p.cy - CARD_TOP_OFF + cells[i].h, p.ye + AXIS_PAD);
  });
  for (const hr of hours) height = Math.max(height, hr.y + 10);
  return { cells: placed, hours, height };
}
