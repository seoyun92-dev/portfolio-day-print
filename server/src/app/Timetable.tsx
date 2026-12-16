"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import type { Panel, PanelBlock, PanelLook, TodayView } from "@/lib/today";
import type { Action } from "./AppShell";
import { addDay, DAYS, Heart, I, NO_CATEGORY, Svg, weekdayIndex } from "./ui";

// 오늘 화면 오른쪽 타임테이블 패널: 계획/실행 한 쪽씩, 한 시간이 한 줄(10분 칸 6개).
// 칠하기는 폰 Paint.kt · DayViewModel 과 같은 규칙: 칠할 것을 고르고 시작 칸 → 끝 칸을 누르면 그 사이를 칠함

export type Kind = "PLAN" | "DONE";
export interface Target { taskId: string | null; categoryId: string | null }
type Change = PanelBlock & { date: string; deleted: boolean };

const blockEnd = (b: PanelBlock) => b.endMin ?? b.startMin + 10; // 끝이 비어 있으면(실행 중) 우선 10분
const isTarget = (b: PanelBlock, t: Target) => b.taskId === t.taskId && b.categoryId === t.categoryId;
const lookKey = (t: Target) => (t.taskId ? `t:${t.taskId}` : `c:${t.categoryId}`);

// '기타'에서 고를 수 있는 색 (폰 RoutineColors)
const ROUTINE_COLORS = ["#E04848", "#E8713A", "#E8A93A", "#8DB33A", "#2FA37A", "#2BA6A6", "#3A9BC8", "#4A5FD0", "#7B4FE0", "#D9619A", "#9A7B4F", "#5B6B8C"];

// [start, end) 를 칠한(target 이 null 이면 지운) 결과로 저장할 블록들 (폰 paint())
export function paintBlocks(blocks: PanelBlock[], date: string, kind: Kind, start: number, end: number, target: Target | null): Change[] {
  const changes: Change[] = [];
  let from = start;
  let to = end;
  const mark = (b: PanelBlock, patch: Partial<Change>): Change => ({ ...b, date, deleted: false, ...patch });

  // 같은 것이 붙어 있거나 겹치면 하나로 합침
  const same = target == null ? [] : blocks.filter((b) => isTarget(b, target) && b.startMin <= end && blockEnd(b) >= start);
  for (const b of same) {
    from = Math.min(from, b.startMin);
    to = Math.max(to, blockEnd(b));
    changes.push(mark(b, { deleted: true }));
  }

  // 다른 블록은 덧칠한 만큼 잘라냄
  for (const b of blocks.filter((x) => !same.includes(x) && x.startMin < to && blockEnd(x) > from)) {
    const before = b.startMin < from;
    const after = blockEnd(b) > to;
    if (before && after) {
      changes.push(mark(b, { endMin: from }));
      changes.push(mark(b, { id: crypto.randomUUID(), startMin: to }));
    } else if (before) changes.push(mark(b, { endMin: from }));
    else if (after) changes.push(mark(b, { startMin: to }));
    else changes.push(mark(b, { deleted: true }));
  }

  if (target) {
    changes.push({ id: crypto.randomUUID(), kind, date, startMin: from, endMin: to, taskId: target.taskId, categoryId: target.categoryId, deleted: false });
  }
  return changes;
}

const applyChanges = (panel: Panel, changes: Change[]): Panel => {
  const ids = new Set(changes.map((c) => c.id));
  const strip = (list: PanelBlock[]) => list.filter((b) => !ids.has(b.id));
  const live = changes.filter((c) => !c.deleted).map((c): PanelBlock => ({ id: c.id, kind: c.kind, startMin: c.startMin, endMin: c.endMin, taskId: c.taskId, categoryId: c.categoryId }));
  return {
    ...panel,
    plan: [...strip(panel.plan), ...live.filter((b) => b.kind === "PLAN")].sort((a, b) => a.startMin - b.startMin),
    done: [...strip(panel.done), ...live.filter((b) => b.kind === "DONE")].sort((a, b) => a.startMin - b.startMin),
  };
};

// ---- 칠하기 상태 (카드의 칠하기 아이콘도 이걸 씀)
export function usePaint(view: TodayView, act: (a: Action, o?: (v: TodayView) => TodayView) => Promise<void>) {
  const [side, setSide] = useState<Kind>("DONE");
  const [target, setTarget] = useState<Target | null>(null);
  const [erasing, setErasing] = useState(false);
  const [anchor, setAnchor] = useState<number | null>(null);
  const [open, setOpen] = useState(false);
  const [history, setHistory] = useState<Change[][]>([]); // 되돌리기: 바꾸기 전 모습

  // 보는 날짜가 바뀌면 골라 둔 칠할 것과 지우개를 해제
  const shown = useRef(view.date);
  useEffect(() => {
    if (shown.current === view.date) return;
    shown.current = view.date;
    setTarget(null); setErasing(false); setAnchor(null);
  }, [view.date]);

  const painting = open || target != null || erasing;
  const show = (k: Kind) => { setSide(k); setAnchor(null); };
  const pick = (t: Target) => {
    setTarget(target && target.taskId === t.taskId && target.categoryId === t.categoryId && !erasing ? null : t);
    setAnchor(null); setErasing(false);
  };
  const from = (kind: Kind, taskId: string) => {
    setSide(kind); setTarget({ taskId, categoryId: null }); setErasing(false); setAnchor(null); setOpen(false);
  };
  const close = () => { setTarget(null); setErasing(false); setAnchor(null); setOpen(false); };

  const send = useCallback((changes: Change[], before: Change[]) => {
    setHistory((h) => [...h, before]);
    void act({ type: "blocks", blocks: changes }, (v) => ({ ...v, panel: applyChanges(v.panel, changes) }));
  }, [act]);

  // 첫 번째 누르면 시작 칸, 두 번째 누르면 거기까지 칠함
  const paintRange = (a: number, b: number) => {
    const blocks = side === "PLAN" ? view.panel.plan : view.panel.done;
    const changes = paintBlocks(blocks, view.date, side, Math.min(a, b), Math.max(a, b) + 10, erasing ? null : target);
    if (changes.length === 0) return;
    const existing = new Map([...view.panel.plan, ...view.panel.done].map((x) => [x.id, x]));
    // 되돌릴 모습: 원래 있던 블록은 그대로, 새로 생긴 블록은 지움 표시
    const before = changes.map((c): Change => {
      const old = existing.get(c.id);
      return old ? { ...old, date: view.date, deleted: false } : { ...c, deleted: true };
    });
    send(changes, before);
  };
  const tap = (cell: number) => {
    if (!erasing && target == null) { setOpen(true); return; }
    if (anchor == null) { setAnchor(cell); return; }
    setAnchor(null);
    paintRange(anchor, cell);
  };
  const undo = () => {
    const last = history[history.length - 1];
    if (!last) return;
    setHistory(history.slice(0, -1));
    setAnchor(null);
    void act({ type: "blocks", blocks: last }, (v) => ({ ...v, panel: applyChanges(v.panel, last.filter((c) => c.date === v.date)) }));
  };
  const toggleEraser = () => { setErasing(!erasing); setAnchor(null); };

  return { side, show, target, erasing, anchor, setAnchor, open, setOpen, painting, pick, from, close, tap, paintRange, undo, canUndo: history.length > 0, toggleEraser };
}
export type Paint = ReturnType<typeof usePaint>;

// ---- 패널
const colorOf = (l: PanelLook | undefined) => l?.color ?? NO_CATEGORY;

function Palette({ paint, panel, act }: { paint: Paint; panel: Panel; act: (a: Action) => Promise<void> }) {
  const [adding, setAdding] = useState(false);
  const [name, setName] = useState("");
  const item = (t: Target, done = false) => {
    const look = panel.looks[lookKey(t)];
    const sel = paint.target != null && paint.target.taskId === t.taskId && paint.target.categoryId === t.categoryId && !paint.erasing;
    return (
      <button type="button" key={lookKey(t)} className={`pi${sel ? " sel" : ""}${done ? " dn" : ""}`} onClick={() => { paint.pick(t); paint.setOpen(false); }} title={look?.name}>
        <Heart colors={[colorOf(look)]} /><span className="n">{look?.name ?? "미지정"}</span>
      </button>
    );
  };
  const addRoutine = async () => {
    const n = name.trim();
    if (!n) return;
    const used = new Set(panel.routines.map((id) => panel.looks[`c:${id}`]?.color?.toUpperCase()));
    const color = ROUTINE_COLORS.find((c) => !used.has(c)) ?? ROUTINE_COLORS[panel.routines.length % ROUTINE_COLORS.length];
    const id = crypto.randomUUID();
    setName(""); setAdding(false);
    await act({ type: "routine", id, name: n, color });
    paint.pick({ taskId: null, categoryId: id });
    paint.setOpen(false);
  };
  return (
    <div className="pal">
      <h6>오늘</h6>
      {panel.today.map((x) => item({ taskId: x.taskId, categoryId: null }, x.done))}
      {panel.someday.length > 0 && <h6>언젠가</h6>}
      {panel.someday.map((id) => item({ taskId: id, categoryId: null }))}
      <h6 className="hp">기타<button type="button" onClick={() => setAdding(!adding)} aria-label="기타 항목 추가">+</button></h6>
      {adding && (
        <input
          className="padd"
          autoFocus
          value={name}
          placeholder="이름"
          onChange={(e) => setName(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === "Enter" && !e.nativeEvent.isComposing) void addRoutine();
            if (e.key === "Escape") setAdding(false);
          }}
        />
      )}
      {panel.routines.map((id) => item({ taskId: null, categoryId: id }))}
    </div>
  );
}

export function Timetable({ view, paint, setDate, act, nowMin }: {
  view: TodayView;
  paint: Paint;
  setDate: (d: string) => void;
  act: (a: Action) => Promise<void>;
  nowMin: number;
}) {
  const { date, realToday, panel } = view;
  const { side } = paint;
  const blocks = side === "PLAN" ? panel.plan : panel.done;
  const scroller = useRef<HTMLDivElement>(null);
  const [hover, setHover] = useState<number | null>(null);
  const dragFrom = useRef<number | null>(null);

  // 열면 지금(다른 날은 아침 8시) 근처
  useEffect(() => {
    const hour = date === realToday ? Math.max(0, Math.floor(nowMin / 60) - 4) : 8;
    if (scroller.current) scroller.current.scrollTop = hour * 28;
    // 날짜가 바뀔 때만
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [date]);

  // 마우스를 놓으면 끌기 끝: 다른 칸에서 놓았으면 거기까지 칠함
  useEffect(() => {
    const up = () => { dragFrom.current = null; };
    window.addEventListener("mouseup", up);
    return () => window.removeEventListener("mouseup", up);
  }, []);
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const typing = (e.target as HTMLElement | null)?.closest("input,textarea") != null;
      if (typing) return;
      if (e.key === "Escape" && paint.painting) paint.close();
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "z" && paint.canUndo) { e.preventDefault(); paint.undo(); }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [paint]);

  const labelRow = useMemo(() => {
    // 이름은 20분 이상일 때 첫 줄에만 (첫 줄이 너무 짧으면 다음 줄에)
    const m = new Map<string, { row: number; from: number }>();
    for (const b of blocks) {
      const hour = Math.floor(b.startMin / 60);
      const len = Math.min(blockEnd(b), (hour + 1) * 60) - b.startMin;
      if (len >= 20) m.set(b.id, { row: hour, from: b.startMin });
      else if (blockEnd(b) - (hour + 1) * 60 >= 20) m.set(b.id, { row: hour + 1, from: (hour + 1) * 60 });
    }
    return m;
  }, [blocks]);

  const cellOf = (e: React.MouseEvent): number | null => {
    const m = (e.target as HTMLElement).dataset.m;
    return m == null ? null : Number(m);
  };
  const lo = paint.anchor != null && hover != null ? Math.min(paint.anchor, hover) : paint.anchor;
  const hi = paint.anchor != null && hover != null ? Math.max(paint.anchor, hover) : paint.anchor;

  const [, mm, dd] = date.split("-");
  const targetLook = paint.target ? panel.looks[lookKey(paint.target)] : undefined;

  return (
    <aside className={`rpanel${paint.open ? " pop" : ""}`} data-mode={side === "PLAN" ? "p" : "x"}>
      <div className="ttdate">
        <span />
        <div className="dnav">
          <button type="button" className="nb" onClick={() => setDate(addDay(date, -1))} title="이전 날"><Svg className="ic" d={I.left} /></button>
          <span className="dlabel">{Number(mm)}월 {Number(dd)}일 {DAYS[weekdayIndex(date)]}</span>
          <button type="button" className="nb" onClick={() => setDate(addDay(date, 1))} title="다음 날"><Svg className="ic" d={I.right} /></button>
        </div>
        <button type="button" className={`today-btn${date === realToday ? " off" : ""}`} onClick={() => setDate(realToday)}>오늘</button>
      </div>
      <div className="tttabs">
        <button type="button" className={side === "PLAN" ? "on" : ""} onClick={() => paint.show("PLAN")}>계획</button>
        <button type="button" className={side === "DONE" ? "on" : ""} onClick={() => paint.show("DONE")}>실행</button>
      </div>
      <div className="ttscroll" ref={scroller}>
        {Array.from({ length: 24 }, (_, h) => {
          const segs = blocks.filter((b) => b.startMin < (h + 1) * 60 && blockEnd(b) > h * 60);
          return (
            <div className="ttrow" key={h}>
              <span className={`tthr${date === realToday && Math.floor(nowMin / 60) === h ? " nowh" : ""}`}>{h}</span>
              <div
                className="ttband"
                onMouseDown={(e) => {
                  const c = cellOf(e);
                  if (c == null) return;
                  e.preventDefault();
                  if (paint.anchor == null && (paint.erasing || paint.target)) dragFrom.current = c;
                  paint.tap(c);
                }}
                onMouseUp={(e) => {
                  const c = cellOf(e);
                  const from = dragFrom.current;
                  dragFrom.current = null;
                  // 끌어서 칠하기: 시작 칸에서 눌러 다른 칸에서 놓음 (같은 칸이면 두 번 누르기 방식으로 이어감)
                  if (c != null && from != null && c !== from && paint.anchor === from) { paint.setAnchor(null); paint.paintRange(from, c); }
                }}
                onMouseMove={(e) => { const c = cellOf(e); if (c !== hover) setHover(c); }}
                onMouseLeave={() => setHover(null)}
              >
                {Array.from({ length: 6 }, (_, i) => {
                  const m = h * 60 + i * 10;
                  const on = lo != null && hi != null && m >= lo && m <= hi;
                  return <i key={i} className={`ttc${on ? " pre" : ""}${paint.anchor === m ? " anc" : ""}`} data-m={m} />;
                })}
                {segs.map((b) => {
                  const a = Math.max(b.startMin, h * 60) - h * 60;
                  const z = Math.min(blockEnd(b), (h + 1) * 60) - h * 60;
                  const look = panel.looks[b.taskId ? `t:${b.taskId}` : `c:${b.categoryId}`];
                  const lb = labelRow.get(b.id);
                  return (
                    <span
                      key={b.id}
                      className={`ttbar ${side === "PLAN" ? "pb" : "xb"}${b.startMin >= h * 60 ? " rl" : ""}${blockEnd(b) <= (h + 1) * 60 ? " rr" : ""}`}
                      style={{ "--c": colorOf(look), left: `calc(${a / 10}/6*100% + ${b.startMin >= h * 60 ? 1 : 0}px)`, width: `calc(${(z - a) / 10}/6*100% - ${b.startMin >= h * 60 ? 1 : 0}px)` } as React.CSSProperties}
                    >
                      {lb && lb.row === h && <em>{look?.name ?? "미지정"}</em>}
                    </span>
                  );
                })}
                {date === realToday && Math.floor(nowMin / 60) === h && <span className="ttnow" style={{ left: `${((nowMin % 60) / 60) * 100}%` }} />}
              </div>
            </div>
          );
        })}
      </div>
      {paint.open && <Palette paint={paint} panel={panel} act={act} />}
      <div className="ttool">
        <button type="button" className="ptoggle" title="칠할 것 고르기" onClick={() => paint.setOpen(!paint.open)}><Svg className="ic" d={I.brush} /></button>
        {paint.erasing ? (
          <span className="tn1">지울 칸을 눌러 주세요</span>
        ) : paint.target ? (
          <>
            <Heart colors={[colorOf(targetLook)]} />
            <span className="tn1" title={targetLook?.path}>{targetLook?.name ?? "미지정"}</span>
          </>
        ) : (
          <span className="tn1 none">칠할 것 고르기</span>
        )}
        <button type="button" className="tb" title="되돌리기 (Ctrl+Z)" disabled={!paint.canUndo} onClick={paint.undo}><Svg className="ic" d={I.undo} /></button>
        <button type="button" className={`tb${paint.erasing ? " on" : ""}`} title="지우개" onClick={paint.toggleEraser}><Svg className="ic" d={I.eraser} /></button>
        {paint.painting && <button type="button" className="tb" title="칠하기 끝내기 (Esc)" onClick={paint.close}><Svg className="ic" d={I.close} /></button>}
      </div>
    </aside>
  );
}
