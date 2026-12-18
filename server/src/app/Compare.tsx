"use client";

import { useCallback, useEffect, useLayoutEffect, useRef, useState, type CSSProperties, type ReactNode } from "react";
import { AXIS_PAD, CARD_TOP_OFF, CONN_PAD, layoutCompare, type Lane } from "@/lib/compare";
import { I, Svg, toClock } from "./ui";

// 오늘 탭 타임라인: 가운데에 시간 숫자만 있는 띠, 왼쪽이 계획, 오른쪽이 실행. 카드마다 자기 시간 줄(점·선)이 띠 쪽에 붙음.
// 위 토글로 한쪽을 넓게 보고 다른 쪽은 같은 크기 카드를 잘라 리본만 보여 줌. 높이 규칙은 lib/compare.ts (폰과 같음)

const HR_W = 26; // 가운데 시간 숫자 열
const AXIS_W = 20; // 카드 옆 시간 줄 열
const LANE_GAP = 6; // 카드 영역과 시간 줄 열 사이
const NARROW_W = 56; // 안 고른 쪽 카드 영역 (리본이 보일 만큼만)
const ALLDAY_GAP = 8;
const ALLDAY_BELOW = 12;
const GUESS_H = 104; // 카드 높이를 재기 전 임시 값
const CAT_LAYOUT_H = 52; // 레이아웃 계산에서 카테고리 카드 높이로 보는 값 (44px 카드가 점 아래로 31px 내려오는 것까지 포함)
const CAT_H = 44; // 카테고리 카드의 최소 높이 (자기 크기가 따로 없어 시간 줄 길이에 맞춰 그림)
const CAT_PAD = 6; // 카테고리 카드가 시간 줄 위·아래 점 바깥으로 나오는 길이

export interface CmpCell {
  key: string;
  lane: Lane;
  start: number;
  end: number; // 끝이 없으면 start+10
  hasEnd: boolean;
  color: string;
  dim: boolean; // 계획인데 실행에서 같은 것을 함
  live: boolean; // 지금 시간에 걸침
  cat?: boolean; // 카테고리만으로 칠한 카드: 높이를 시간 줄 길이에 맞추고 줄과 세로 가운데 정렬
  card: (onRibbon: () => void) => ReactNode;
}
export interface CmpTop { key: string; card: ReactNode }

// 카드를 감싸고 높이를 재서 알려 줌 (메모·세부할일을 펴면 높이가 바뀜)
function Measured({ k, onH, style, cat, children }: { k: string; onH: (k: string, h: number) => void; style: CSSProperties; cat?: boolean; children: ReactNode }) {
  const ref = useRef<HTMLDivElement>(null);
  useLayoutEffect(() => {
    const el = ref.current;
    if (!el) return;
    onH(k, el.offsetHeight);
    const ro = new ResizeObserver(() => onH(k, el.offsetHeight));
    ro.observe(el);
    return () => ro.disconnect();
  }, [k, onH]);
  return <div ref={ref} className={`cc${cat ? " cat" : ""}`} style={style}>{children}</div>;
}

export function CompareTimeline({ cells, top }: { cells: CmpCell[]; top: CmpTop[] }) {
  const [side, setSide] = useState<Lane>("PLAN");
  const [sel, setSel] = useState<string | null>(null);
  const [heights, setHeights] = useState<Record<string, number>>({});
  const [cw, setCw] = useState(556);
  const wrap = useRef<HTMLDivElement>(null);
  const onH = useCallback((k: string, h: number) => setHeights((p) => (p[k] === h ? p : { ...p, [k]: h })), []);
  useLayoutEffect(() => {
    const el = wrap.current;
    if (!el) return;
    setCw(el.clientWidth);
    const ro = new ResizeObserver(() => setCw(el.clientWidth));
    ro.observe(el);
    return () => ro.disconnect();
  }, []);
  useEffect(() => {
    if (sel && !cells.some((c) => c.key === sel)) setSel(null);
  }, [cells, sel]);

  const tot = Math.max(0, cw - HR_W - 2 * AXIS_W - 2 * LANE_GAP);
  const narrow = Math.min(NARROW_W, Math.floor(tot / 2));
  const wide = tot - narrow;
  const planR = side === "PLAN" ? wide : narrow;
  const doneR = tot - planR;
  const planAxisX = planR + LANE_GAP;
  const hrX = planAxisX + AXIS_W;
  const doneAxisX = hrX + HR_W;
  const doneX = doneAxisX + AXIS_W + LANE_GAP;

  // 하루종일·기간: 맨 위에 쌓음 (양쪽 똑같이)
  let allY = 0;
  const topYs = top.map((t) => {
    const y = allY;
    allY += (heights[`t:${t.key}`] ?? GUESS_H) + ALLDAY_GAP;
    return y;
  });
  const allEnd = top.length ? allY - ALLDAY_GAP : 0;
  const timedTop = top.length ? allEnd + ALLDAY_BELOW : 0;
  const lay = layoutCompare(cells.map((c) => ({ lane: c.lane, start: c.start, end: c.end, hasEnd: c.hasEnd, cat: c.cat, h: c.cat ? CAT_LAYOUT_H : (heights[c.key] ?? GUESS_H) })), timedTop + CARD_TOP_OFF);
  // 카테고리 카드: 시작 점~끝 점 줄의 가운데에 카드 가운데를 맞추고, 높이는 줄 길이 + 위아래 여유
  const catBox = (i: number) => {
    const p = lay.cells[i];
    const hh = Math.max(CAT_H, p.ye - p.cy + 2 * CAT_PAD);
    return { top: (p.cy + p.ye) / 2 + 1 - hh / 2, hh };
  };
  let H = Math.max(allEnd, lay.height) + 8;
  cells.forEach((c, i) => { if (c.cat) { const b = catBox(i); H = Math.max(H, b.top + b.hh + 8); } });

  const pick = (c: CmpCell) => {
    // 안 고른 쪽 카드의 리본을 누르면 그 카드 시간을 보이고 탭도 그쪽으로. 고른 쪽 카드는 누를 때마다 보였다 숨었다
    if (c.lane !== side) {
      setSel(c.key);
      setSide(c.lane);
    } else {
      setSel(sel === c.key ? null : c.key);
    }
  };
  const lane = (l: Lane) => cells.map((c, i) => ({ c, p: lay.cells[i], i })).filter((x) => x.c.lane === l);
  const cardStyle = (y: number): CSSProperties => ({ top: y, width: wide });
  const cellStyle = (c: CmpCell, i: number, y: number): CSSProperties => {
    if (!c.cat) return cardStyle(y);
    const b = catBox(i);
    return { top: b.top, width: wide, height: b.hh };
  };

  const axes = (l: Lane) => lane(l).map(({ c, p }) => {
    const h = AXIS_PAD * 2 + Math.max(0, p.ye - p.cy);
    const nx = p.next >= 0 ? lay.cells[p.next] : null;
    const from = p.ye + CONN_PAD;
    const to = nx ? nx.cy - CONN_PAD : 0;
    const next = p.next >= 0 ? cells[p.next] : null;
    const shown = sel === c.key;
    return (
      <div key={c.key}>
        <div className={`ax${c.dim ? " pdim" : ""}${c.live ? " now" : ""}${shown ? " sel" : ""}`} style={{ top: p.cy - AXIS_PAD + 1, height: h, "--c": c.color } as CSSProperties}>
          {c.hasEnd && p.ye > p.cy && <i className="ln" />}
          <i className="d s" />
          {c.hasEnd && <i className="d e" />}
          {shown && <b className="tp s">{toClock(c.start)}</b>}
          {shown && c.hasEnd && <b className="tp e">{toClock(c.end)}</b>}
        </div>
        {nx && next && to - from > 2 && <div className="cn" style={{ top: from + 1, height: to - from, "--c": c.color, "--c2": next.color } as CSSProperties} />}
      </div>
    );
  });

  return (
    <div className="cmp" ref={wrap}>
      <div className="cmptg">
        <button type="button" className={side === "PLAN" ? "on" : ""} style={{ width: planR + LANE_GAP + AXIS_W }} onClick={() => setSide("PLAN")}><Svg className="ic" d={I.clock} />계획</button>
        <i style={{ width: HR_W }} />
        <button type="button" className={side === "DONE" ? "on" : ""} style={{ width: doneR + LANE_GAP + AXIS_W }} onClick={() => setSide("DONE")}><Svg className="ic" d={I.checkCircle} />실행</button>
      </div>
      <div className="cmpb" style={{ height: H }} onClick={(e) => { if (!(e.target as HTMLElement).closest(".cc, .ax")) setSel(null); }}>
        <div className="lane" style={{ left: 0, width: planR }}>
          {top.map((t, i) => <Measured key={t.key} k={`t:${t.key}`} onH={onH} style={cardStyle(topYs[i])}>{t.card}</Measured>)}
          {lane("PLAN").map(({ c, p, i }) => (
            <Measured key={c.key} k={c.key} onH={onH} cat={c.cat} style={{ ...cellStyle(c, i, p.cy - CARD_TOP_OFF), opacity: c.dim ? 0.55 : undefined }}>{c.card(() => pick(c))}</Measured>
          ))}
        </div>
        <div className="axc pl" style={{ left: planAxisX, width: AXIS_W }}>{axes("PLAN")}</div>
        <div className="hrc" style={{ left: hrX, width: HR_W }}>
          {lay.hours.map((h) => <b key={h.h} style={{ top: h.y }}>{String(h.h).padStart(2, "0")}</b>)}
        </div>
        <div className="axc dn" style={{ left: doneAxisX, width: AXIS_W }}>{axes("DONE")}</div>
        <div className="lane" style={{ left: doneX, width: doneR }}>
          {top.map((t, i) => <div key={t.key} className="cc" style={cardStyle(topYs[i])}>{t.card}</div>)}
          {lane("DONE").map(({ c, p, i }) => (
            <Measured key={c.key} k={c.key} onH={onH} cat={c.cat} style={cellStyle(c, i, p.cy - CARD_TOP_OFF)}>{c.card(() => pick(c))}</Measured>
          ))}
        </div>
      </div>
    </div>
  );
}
