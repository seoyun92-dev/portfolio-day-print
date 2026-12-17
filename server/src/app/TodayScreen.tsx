"use client";

import { useEffect, useState } from "react";
import type { CatBlockView, TodayView, ViewItem } from "@/lib/today";
import { CatBlockDialog } from "./CatBlockDialog";
import { useShell } from "./AppShell";
import { draftOf } from "./Dialog";
import { Header } from "./Header";
import { Timetable, usePaint, type Kind, type Paint } from "./Timetable";
import { Check, I, Mark, NO_CATEGORY, Svg, toClock } from "./ui";

// ① 오늘: 고정 상단 아래에 왼쪽 타임라인 카드 열 + 오른쪽 타임테이블 패널

const SLOT_LABEL: Record<ViewItem["slot"]["kind"], string> = { range: "기간", allday: "하루종일", follow: "언젠가", late: "밀림", timed: "" };
const RANK: Record<ViewItem["slot"]["kind"], number> = { range: 0, allday: 1, late: 1, timed: 2, follow: 3 };
const CANCEL_RANK = 4; // 취소한 할일은 맨 아래 '취소' 구역 (언젠가처럼 시간 열에 글자)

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
function CatCard({ block, glow, onOpen, onPaint }: { block: CatBlockView; glow: boolean; onOpen: () => void; onPaint: (kind: Kind) => void }) {
  const color = block.color ?? NO_CATEGORY;
  return (
    <article className={`card catc${glow ? " glow" : ""}`} style={{ "--c": color } as React.CSSProperties} onClick={onOpen}>
      <div className="cr">
        <Mark icon={block.icon} color={color} />
        <b>{block.categoryName ?? "카테고리 없음"}</b>
        <span className="ct">{block.title}</span>
        <span className="acts" onClick={(e) => e.stopPropagation()}><BrushPick onPaint={onPaint} /></span>
      </div>
    </article>
  );
}

function Card({ item, seg, onToggle, onSub, onEdit, onPaint, glow }: {
  item: ViewItem;
  seg?: number;
  onToggle: () => void;
  onSub: (subtaskId: string) => void;
  onEdit: () => void;
  onPaint: (kind: Kind) => void;
  glow: boolean;
}) {
  const [open, setOpen] = useState(false);
  const color = item.color ?? NO_CATEGORY;
  const doneCount = item.subtasks.filter((s) => s.done).length;
  const timed = item.slot.kind === "timed";
  const noRight = item.slot.kind === "allday" || timed;
  return (
    <article className={`card${item.categoryName || item.groupId ? "" : " nocat"}${item.done ? " done" : ""}${item.canceled ? " canceled" : ""}${open ? " open" : ""}${glow ? " glow" : ""}`} style={{ "--c": color } as React.CSSProperties}>
      <div className="ch">
        {(item.categoryName || item.groupId) && <span className="rb"><b>{item.categoryName ?? "카테고리 없음"}</b></span>}
        <span className="tg">{item.tags.join(" ")}</span>
        {item.slot.parts > 1 && <span className="part">{seg != null ? `${seg + 1}/${item.slot.parts}구간` : `${item.slot.parts}구간`}</span>}
        <span className="prng">
          {!noRight && <b>{item.strong}</b>}
          {!noRight && item.light && <span>{item.light}</span>}
          {item.repeat && <span>{item.repeat}</span>}
          {item.dday && <span className="dd">{item.dday}</span>}
        </span>
      </div>
      <div className="cb">
        <div className="tr">
          <Check done={item.done} color={color} onClick={onToggle} />
          <span className={`tt${item.done ? " dn" : ""}`}>{item.title}</span>
          <span className="acts">
            <button type="button" className="ib" onClick={onEdit} aria-label="수정" title="수정"><Svg className="ic" d={I.pencil} /></button>
            <BrushPick onPaint={onPaint} />
          </span>
          {item.subtasks.length > 0 ? (
            <button type="button" className="ib chev" onClick={() => setOpen(!open)} aria-label={open ? "세부할일 접기" : "세부할일 펼치기"}>
              <Svg className="ic" d={I.down} />
            </button>
          ) : <span className="ib ph0" />}
        </div>
        {item.memo && <div className="memo">{item.memo}</div>}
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
  type Row = { key: string; rank: number; startMin: number; endMin: number; item?: ViewItem; cat?: CatBlockView; seg?: number; timed: boolean; cancel?: boolean };
  const itemRows: Row[] = all.flatMap((it, order): Row[] => {
    const s = it.slot;
    // 여러 구간인 할일은 구간마다 카드 (폰 타임라인과 같음). 시간은 그 구간의 시작·끝
    if (s.kind === "timed" && s.segments.length > 1)
      return s.segments.map((g, i) => ({ item: { ...it, slot: { ...s, startMin: g.startMin, endMin: g.endMin } }, seg: i, key: `${it.key}:${i}`, rank: RANK.timed, startMin: g.startMin, endMin: g.endMin ?? 1e9, timed: true }));
    return [{ item: it, key: it.key, rank: RANK[s.kind], startMin: s.startMin ?? order, endMin: s.endMin ?? 1e9, timed: s.kind === "timed" }];
  });
  // 카테고리만으로 칠한 블록은 전체 탭에서만 (폰과 같음)
  const catRows: Row[] = tab == null ? view.catBlocks.map((c) => ({ cat: c, key: `cat:${c.id}`, rank: RANK.timed, startMin: c.startMin, endMin: c.endMin, timed: true })) : [];
  const cancelRows: Row[] = canceledAll.map((it) => ({ item: it, key: `x:${it.key}`, rank: CANCEL_RANK, startMin: 0, endMin: 0, timed: false, cancel: true }));
  // 기간·하루종일 → 시간(할일과 카테고리 블록) → 언젠가 → 취소. 시간은 시작 시각순
  const rows: Row[] = [...itemRows, ...catRows, ...cancelRows].sort((a, b) => a.rank - b.rank || (a.rank === RANK.timed ? a.startMin - b.startMin || a.endMin - b.endMin : 0));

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

  const firstTimed = rows.findIndex((r) => r.timed);
  const realToday2 = realToday;
  const saveCat = (b: CatBlockView, patch: { title?: string; deleted?: boolean }) =>
    act({ type: "blocks", blocks: [{ id: b.id, kind: b.kind, date: b.date, startMin: b.startMin, endMin: b.endMin, taskId: null, categoryId: b.categoryId, title: patch.title ?? b.title, deleted: patch.deleted ?? false }] });

  return (
    <>
      <Header tabs={tabs} percent={percent} placeholder={date === realToday ? "할일 추가" : `${Number(mm)}월 ${Number(dd)}일 할일 추가`} after={subTabs || undefined} />
      <div className="split2">
        <div className="lcol">
          <div className="tlist">
            {rows.map((row, idx) => {
              const item = row.item;
              const lab = !row.timed;
              const color = (item ? item.color : row.cat?.color) ?? NO_CATEGORY;
              const prevTimed = idx > 0 && rows[idx - 1].timed;
              const nextTimed = idx < rows.length - 1 && rows[idx + 1].timed;
              const endMin = item ? item.slot.endMin : row.endMin;
              const isNow = row.timed && date === realToday2 && nowMin >= row.startMin && nowMin < (endMin ?? row.startMin + 60) && !(item?.done);
              return (
                <div key={row.key}>
                  {idx === firstTimed && idx > 0 && <div className="sgap" />}
                  <div className={`tl${lab ? " lab" : ""}${isNow ? " now" : ""}`} style={{ "--c": color } as React.CSSProperties}>
                    {lab ? (
                      <div className="tm one">{row.cancel ? "취소" : SLOT_LABEL[item!.slot.kind]}</div>
                    ) : (
                      <div className="tm"><span>{toClock(row.startMin)}</span><span>{endMin != null && endMin < 1e9 ? toClock(endMin) : ""}</span></div>
                    )}
                    <div className={`rl${nextTimed ? " tn_" : ""}${endMin == null || endMin >= 1e9 ? " noend" : ""}`}>
                      {prevTimed && <i className="u" />}
                      <i className="d s" />
                      {endMin != null && endMin < 1e9 && <i className="d e" />}
                    </div>
                    {item ? (
                      <Card
                        item={item}
                        seg={row.seg}
                        glow={isNow}
                        onToggle={() => toggle(item)}
                        onSub={(sid) => toggleSub(item, sid)}
                        onEdit={() => edit(draftOf(item, view.date))}
                        onPaint={(kind) => paint.from(kind, { taskId: item.taskId, categoryId: null })}
                      />
                    ) : (
                      <CatCard
                        block={row.cat!}
                        glow={isNow}
                        onOpen={() => setCatEdit(row.cat!)}
                        onPaint={(kind) => paint.from(kind, { taskId: null, categoryId: row.cat!.categoryId })}
                      />
                    )}
                  </div>
                </div>
              );
            })}
          </div>
          {rows.length === 0 && <div className="empty">할일이 없어요</div>}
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
