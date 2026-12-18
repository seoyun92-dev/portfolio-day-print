"use client";

import { useEffect, useState } from "react";
import type { CatBlockView, TodayView, ViewItem } from "@/lib/today";
import type { Lane } from "@/lib/compare";
import { CatBlockDialog } from "./CatBlockDialog";
import { CompareTimeline, type CmpCell, type CmpTop } from "./Compare";
import { useShell } from "./AppShell";
import { draftOf } from "./Dialog";
import { Header } from "./Header";
import { Timetable, usePaint, type Kind, type Paint } from "./Timetable";
import { Check, I, Mark, NO_CATEGORY, Svg, toClock } from "./ui";

// ① 오늘: 고정 상단 아래에 왼쪽 타임라인 카드 열 + 오른쪽 타임테이블 패널
// 타임라인은 계획(왼쪽)·실행(오른쪽)을 가운데 시간 띠를 두고 나란히 보여 줌 (Compare.tsx). 언젠가·취소는 맨 밑에 글자 열과 함께

const RANK: Record<ViewItem["slot"]["kind"], number> = { range: 0, allday: 1, late: 1, timed: 2, follow: 3 };

type Span = { startMin: number; endMin: number | null };
// 두 구간이 겹치는지 (끝이 없으면 1분)
const overlaps = (a: Span, b: Span) => a.startMin < (b.endMin ?? b.startMin + 1) && b.startMin < (a.endMin ?? a.startMin + 1);

// 칠하기 버튼: 누르면 그 자리에 계획(시계)·실행(체크 원) 아이콘이 나와 어느 쪽에 칠할지 고름. 고르지 않으면 4초 뒤 붓으로 돌아감
function BrushPick({ onPaint }: { onPaint: (kind: Kind) => void }) {
  const [choosing, setChoosing] = useState(false);
  useEffect(() => {
    if (!choosing) return;
    const t = setTimeout(() => setChoosing(false), 4000);
    return () => clearTimeout(t);
  }, [choosing]);
  if (!choosing) return <button type="button" className="ib" onClick={() => setChoosing(true)} aria-label="칠하기" title="칠하기"><Svg className="ic" d={I.brush} /></button>;
  const pick = (k: Kind) => { setChoosing(false); onPaint(k); };
  return (
    <>
      <button type="button" className="ib on" onClick={() => pick("PLAN")} aria-label="계획에 칠하기" title="계획에 칠하기"><Svg className="ic" d={I.clock} /></button>
      <button type="button" className="ib on" onClick={() => pick("DONE")} aria-label="실행에 칠하기" title="실행에 칠하기"><Svg className="ic" d={I.checkCircle} /></button>
    </>
  );
}

// 카테고리만으로 칠한 블록 카드: 점선 테두리, 왼쪽부터 아이콘 · 카테고리 · 제목
// 타임라인(onRibbon 있음)에서는 아이콘·카테고리 이름을 누르면 시간이 보이고, 그 밖을 누르면 제목 창이 열림
function CatCard({ block, glow, onOpen, onPaint, onRibbon }: { block: CatBlockView; glow: boolean; onOpen: () => void; onPaint: (kind: Kind) => void; onRibbon?: () => void }) {
  const color = block.color ?? NO_CATEGORY;
  return (
    <article className={`card catc${glow ? " glow" : ""}`} style={{ "--c": color } as React.CSSProperties} onClick={onOpen}>
      <div className="cr">
        <span className="cl" onClick={onRibbon ? (e) => { e.stopPropagation(); onRibbon(); } : undefined} style={onRibbon ? { cursor: "pointer" } : undefined}>
          <Mark icon={block.icon} color={color} />
          <b>{block.categoryName ?? "카테고리 없음"}</b>
        </span>
        <span className="ct">{block.title}</span>
        <span className="acts" onClick={(e) => e.stopPropagation()}><BrushPick onPaint={onPaint} /></span>
      </div>
    </article>
  );
}

// compare: 타임라인 카드. 메모와 시간 범위는 뺌 (시간은 리본을 눌러 보임).
// 리본(리본이 없으면 머리줄 빈 곳)을 누르면 onRibbon (시간 보이기). seg: null 이면 "n/m구간" 표시를 안 함 (실행 쪽 카드)
function Card({ item, seg, onToggle, onSub, onEdit, onPaint, glow, compare, onRibbon }: {
  item: ViewItem;
  seg?: number | null;
  onToggle: () => void;
  onSub: (subtaskId: string) => void;
  onEdit: () => void;
  onPaint: (kind: Kind) => void;
  glow: boolean;
  compare?: boolean;
  onRibbon?: () => void;
}) {
  const [open, setOpen] = useState(false);
  const color = item.color ?? NO_CATEGORY;
  const doneCount = item.subtasks.filter((s) => s.done).length;
  const timed = item.slot.kind === "timed";
  const noRight = item.slot.kind === "allday" || timed;
  const hasRibbon = !!(item.categoryName || item.groupId);
  const acts = (
    <span className="acts">
      <button type="button" className="ib" onClick={onEdit} aria-label="수정" title="수정"><Svg className="ic" d={I.pencil} /></button>
      <BrushPick onPaint={onPaint} />
    </span>
  );
  return (
    <article className={`card${hasRibbon ? "" : " nocat"}${item.done ? " done" : ""}${item.canceled ? " canceled" : ""}${open ? " open" : ""}${glow ? " glow" : ""}`} style={{ "--c": color } as React.CSSProperties}>
      <div className="ch" onClick={!hasRibbon && onRibbon ? onRibbon : undefined} style={!hasRibbon && onRibbon ? { cursor: "pointer" } : undefined}>
        {hasRibbon && <span className="rb" onClick={onRibbon} style={onRibbon ? { cursor: "pointer" } : undefined}><b>{item.categoryName ?? "카테고리 없음"}</b></span>}
        <span className="tg">{item.tags.join(" ")}</span>
        {item.slot.parts > 1 && seg !== null && <span className="part">{seg != null ? `${seg + 1}/${item.slot.parts}구간` : `${item.slot.parts}구간`}</span>}
        {!(compare && timed) && (
          <span className="prng">
            {!noRight && <b>{item.strong}</b>}
            {!noRight && item.light && <span>{item.light}</span>}
            {item.repeat && <span>{item.repeat}</span>}
            {item.dday && <span className="dd">{item.dday}</span>}
          </span>
        )}
      </div>
      <div className="cb">
        <div className="tr">
          <Check done={item.done} color={color} onClick={onToggle} />
          <span className={`tt${item.done ? " dn" : ""}`}>{item.title}</span>
          {acts}
          {item.subtasks.length > 0 ? (
            <button type="button" className="ib chev" onClick={() => setOpen(!open)} aria-label={open ? "세부할일 접기" : "세부할일 펼치기"}>
              <Svg className="ic" d={I.down} />
            </button>
          ) : <span className="ib ph0" />}
        </div>
        {item.memo && !compare && <div className="memo">{item.memo}</div>}
        <div className="pg">
          <div className="bar"><i style={{ width: `${Math.round(item.progress * 100)}%` }} /></div>
          <em>{Math.round(item.progress * 100)}%</em>
        </div>
        {open && item.subtasks.length > 0 && (
          <div className="subs">
            {item.subtasks.map((s, i) => (
              <div className="sr" key={s.id}>
                <Check done={s.done} color={color} size={13} onClick={() => onSub(s.id)} />
                <span className={`stt${s.done ? " dn" : ""}`}>{s.title}</span>
                {i === 0 && <em>{doneCount}/{item.subtasks.length}</em>}
              </div>
            ))}
          </div>
        )}
      </div>
    </article>
  );
}

const nowMinute = () => { const d = new Date(); return d.getHours() * 60 + d.getMinutes(); };

export default function TodayScreen() {
  const { view, date, setDate, tab, setTab, act, edit, notify } = useShell();
  const paint = usePaint(view, act, notify);
  const [catEdit, setCatEdit] = useState<CatBlockView | null>(null);
  const [nowMin, setNowMin] = useState(nowMinute);
  useEffect(() => {
    const t = setInterval(() => setNowMin(nowMinute()), 20_000);
    return () => clearInterval(t);
  }, []);

  const realToday = view.realToday;
  const top = view.tabs.find((t) => t.id === tab || t.children.some((c) => c.id === tab));
  const within = (i: ViewItem) => tab == null || i.groupIds.includes(tab);
  // 진행률에서 취소한 할일은 뺌 (폰과 같음)
  const all = [...view.open, ...view.finished].filter(within);
  const canceledAll = view.canceled.filter(within);
  const percent = all.length === 0 ? 0 : Math.round((all.reduce((n, i) => n + i.progress, 0) / all.length) * 100);

  const patch = (v: TodayView, k: string, fn: (i: ViewItem) => ViewItem): TodayView => {
    const list = [...v.open, ...v.finished, ...v.canceled].map((i) => (i.key === k ? fn(i) : i));
    return { ...v, open: list.filter((i) => !i.done), finished: list.filter((i) => i.done && !i.canceled), canceled: list.filter((i) => i.canceled) };
  };
  const toggle = (i: ViewItem) =>
    act({ type: "toggle", taskId: i.taskId, occDate: i.occDate }, (v) =>
      patch(v, i.key, (x) => ({ ...x, done: !x.done, canceled: false, progress: x.done ? 0 : 1, subtasks: x.subtasks.map((s) => ({ ...s, done: !x.done })) })),
    );
  const toggleSub = (i: ViewItem, subtaskId: string) =>
    act({ type: "subtask", taskId: i.taskId, occDate: i.occDate, subtaskId }, (v) =>
      patch(v, i.key, (x) => {
        const subtasks = x.subtasks.map((s) => (s.id === subtaskId ? { ...s, done: !s.done } : s));
        const every = subtasks.every((s) => s.done);
        return { ...x, subtasks, done: every, canceled: every && x.canceled, progress: every ? 1 : subtasks.filter((s) => s.done).length / subtasks.length };
      }),
    );

  const [, mm, dd] = date.split("-");
  const tabs = (
    <>
      <button type="button" className={tab == null ? "on" : ""} onClick={() => setTab(null)}>전체</button>
      {view.tabs.map((t) => (
        <button type="button" key={t.id} className={top?.id === t.id ? "on" : ""} onClick={() => setTab(t.id)}>{t.name}</button>
      ))}
    </>
  );
  const subTabs = top && top.children.length > 0 && (
    <div className="subtabs">
      <button type="button" className={`subtab${tab === top.id ? " on" : ""}`} onClick={() => setTab(top.id)}>전체</button>
      {top.children.map((c) => (
        <button type="button" key={c.id} className={`subtab${tab === c.id ? " on" : ""}`} onClick={() => setTab(c.id)}>{c.name}</button>
      ))}
    </div>
  );

  const saveCat = (b: CatBlockView, patch: { title?: string; deleted?: boolean }) =>
    act({ type: "blocks", blocks: [{ id: b.id, kind: b.kind, date: b.date, startMin: b.startMin, endMin: b.endMin, taskId: null, categoryId: b.categoryId, title: patch.title ?? b.title, deleted: patch.deleted ?? false }] });

  // ---- 타임라인 카드
  const isLive = (start: number, end: number | null, done: boolean) => date === realToday && nowMin >= start && nowMin < (end ?? start + 60) && !done;
  const taskCard = (item: ViewItem, seg: number | null | undefined, glow: boolean, onRibbon?: () => void) => (
    <Card
      item={item}
      seg={seg}
      glow={glow}
      compare
      onRibbon={onRibbon}
      onToggle={() => toggle(item)}
      onSub={(sid) => toggleSub(item, sid)}
      onEdit={() => edit(draftOf(item, view.date))}
      onPaint={(kind) => paint.from(kind, { taskId: item.taskId, categoryId: null })}
    />
  );
  const byTask = new Map([...all, ...canceledAll].map((i) => [i.taskId, i]));
  const doneTask = view.panel.done.filter((b) => b.taskId && byTask.has(b.taskId));
  // 카테고리만으로 칠한 블록은 전체 탭에서만 (폰과 같음)
  const cats = tab == null ? view.catBlocks : [];
  const doneCats = cats.filter((c) => c.kind === "DONE");
  const cells: CmpCell[] = [];
  // 계획: 시간 있는 할일의 구간마다 (취소한 계획도 계획 쪽에. 실행에서 한 계획은 흐리게)
  for (const item of [...all, ...canceledAll]) {
    if (item.slot.kind !== "timed") continue;
    const segs = item.slot.segments;
    segs.forEach((g, i) => {
      const executed = !item.canceled && doneTask.some((b) => b.taskId === item.taskId && overlaps(g, b));
      const glow = isLive(g.startMin, g.endMin, item.done);
      cells.push({
        key: `P:${item.key}:${i}`, lane: "PLAN", start: g.startMin, end: Math.max(g.endMin ?? g.startMin + 10, g.startMin + 1), hasEnd: g.endMin != null,
        color: item.color ?? NO_CATEGORY, dim: executed, live: glow,
        card: (r) => taskCard(item, segs.length > 1 ? i : undefined, glow, r),
      });
    });
  }
  // 실행: 그 할일을 칠한 실행 블록마다. 카드는 할일의 지금 상태(끝냈으면 체크·취소선)
  for (const b of doneTask) {
    const item = byTask.get(b.taskId!)!;
    const glow = isLive(b.startMin, b.endMin, item.done);
    cells.push({
      key: `D:${item.key}:${b.id}`, lane: "DONE", start: b.startMin, end: Math.max(b.endMin ?? b.startMin + 10, b.startMin + 1), hasEnd: b.endMin != null,
      color: item.color ?? NO_CATEGORY, dim: false, live: glow,
      card: (r) => taskCard(item, null, glow, r),
    });
  }
  for (const c of cats) {
    const executed = c.kind === "PLAN" && doneCats.some((d) => d.categoryId === c.categoryId && overlaps(c, d));
    const glow = isLive(c.startMin, c.endMin, false);
    cells.push({
      key: `${c.kind}:cat:${c.id}`, lane: c.kind as Lane, start: c.startMin, end: Math.max(c.endMin, c.startMin + 1), hasEnd: true,
      color: c.color ?? NO_CATEGORY, dim: executed, live: glow, cat: true,
      card: (r) => (
        <CatCard
          block={c}
          glow={glow}
          onRibbon={r}
          onOpen={() => setCatEdit(c)}
          onPaint={(kind) => paint.from(kind, { taskId: null, categoryId: c.categoryId })}
        />
      ),
    });
  }
  cells.sort((a, b) => a.start - b.start || a.end - b.end);
  // 하루종일·기간·밀림: 맨 위에 양쪽 똑같이 (기간이 하루종일보다 위)
  const topCards: CmpTop[] = all
    .filter((i) => i.slot.kind === "range" || i.slot.kind === "allday" || i.slot.kind === "late")
    .sort((a, b) => RANK[a.slot.kind] - RANK[b.slot.kind])
    .map((item) => ({ key: item.key, card: taskCard(item, undefined, false) }));
  // 맨 밑: 언젠가(따라오는 중) → 시간 없는 취소
  const bottom = [
    ...all.filter((i) => i.slot.kind === "follow").map((item) => ({ key: item.key, item, cancel: false })),
    ...canceledAll.filter((i) => i.slot.kind !== "timed").map((item) => ({ key: `x:${item.key}`, item, cancel: true })),
  ];
  const hasCompare = cells.length > 0 || topCards.length > 0;

  return (
    <>
      <Header tabs={tabs} percent={percent} placeholder={date === realToday ? "할일 추가" : `${Number(mm)}월 ${Number(dd)}일 할일 추가`} after={subTabs || undefined} />
      <div className="split2">
        <div className="lcol">
          <div className="tlist">
            {hasCompare && <CompareTimeline cells={cells} top={topCards} />}
            {([["언젠가", bottom.filter((r) => !r.cancel)], ["취소", bottom.filter((r) => r.cancel)]] as const).map(([name, list]) =>
              list.length > 0 && (
                <section className="tsec" key={name}>
                  <h4>{name}<em>{list.length}</em></h4>
                  {list.map((row) => (
                    <div className="tsc" key={row.key} style={{ "--c": row.item.color ?? NO_CATEGORY } as React.CSSProperties}>
                      <Card
                        item={row.item}
                        onToggle={() => toggle(row.item)}
                        onSub={(sid) => toggleSub(row.item, sid)}
                        onEdit={() => edit(draftOf(row.item, view.date))}
                        onPaint={(kind) => paint.from(kind, { taskId: row.item.taskId, categoryId: null })}
                        glow={false}
                      />
                    </div>
                  ))}
                </section>
              ),
            )}
          </div>
          {!hasCompare && bottom.length === 0 && <div className="empty">할일이 없어요</div>}
        </div>
        <Timetable view={view} paint={paint as Paint} setDate={setDate} act={act} nowMin={nowMin} />
      </div>
      {catEdit && (
        <CatBlockDialog
          key={catEdit.id}
          block={catEdit}
          onClose={() => setCatEdit(null)}
          onSave={(title) => { const b = catEdit; setCatEdit(null); void saveCat(b, { title }); }}
          onDelete={() => { const b = catEdit; setCatEdit(null); void saveCat(b, { deleted: true }); }}
        />
      )}
    </>
  );
}
