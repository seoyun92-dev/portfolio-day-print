"use client";

import { useEffect, useState } from "react";
import type { TodayView, ViewItem } from "@/lib/today";
import { useShell } from "./AppShell";
import { draftOf } from "./Dialog";
import { Header } from "./Header";
import { Timetable, usePaint, type Paint } from "./Timetable";
import { Check, I, NO_CATEGORY, Svg, toClock } from "./ui";

// ① 오늘: 고정 상단 아래에 왼쪽 타임라인 카드 열 + 오른쪽 타임테이블 패널

const SLOT_LABEL: Record<ViewItem["slot"]["kind"], string> = { range: "기간", allday: "하루종일", follow: "언젠가", late: "밀림", timed: "" };
const RANK: Record<ViewItem["slot"]["kind"], number> = { range: 0, allday: 1, late: 1, timed: 2, follow: 3 };

function Card({ item, seg, onToggle, onSub, onEdit, onPaint, glow }: {
  item: ViewItem;
  seg?: number;
  onToggle: () => void;
  onSub: (subtaskId: string) => void;
  onEdit: () => void;
  onPaint: () => void;
  glow: boolean;
}) {
  const [open, setOpen] = useState(false);
  const color = item.color ?? NO_CATEGORY;
  const doneCount = item.subtasks.filter((s) => s.done).length;
  const timed = item.slot.kind === "timed";
  const noRight = item.slot.kind === "allday" || timed;
  return (
    <article className={`card${item.categoryName || item.groupId ? "" : " nocat"}${item.done ? " done" : ""}${open ? " open" : ""}${glow ? " glow" : ""}`} style={{ "--c": color } as React.CSSProperties}>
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
            <button type="button" className="ib" onClick={onPaint} aria-label="칠하기" title="칠하기"><Svg className="ic" d={I.brush} /></button>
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
  const { view, date, setDate, tab, setTab, act, edit } = useShell();
  const paint = usePaint(view, act);
  const [nowMin, setNowMin] = useState(nowMinute);
  useEffect(() => {
    const t = setInterval(() => setNowMin(nowMinute()), 20_000);
    return () => clearInterval(t);
  }, []);

  const realToday = view.realToday;
  const top = view.tabs.find((t) => t.id === tab || t.children.some((c) => c.id === tab));
  const within = (i: ViewItem) => tab == null || i.groupIds.includes(tab);
  const all = [...view.open, ...view.finished].filter(within);
  const percent = all.length === 0 ? 0 : Math.round((all.reduce((n, i) => n + i.progress, 0) / all.length) * 100);
  // 기간·하루종일 → 시간 → 언젠가 (같은 묶음 안에서는 원래 순서, 시간은 시작 시각순)
  const rows = all
    .map((item, order) => ({ item, order }))
    .sort((a, b) => RANK[a.item.slot.kind] - RANK[b.item.slot.kind] || (a.item.slot.startMin ?? 0) - (b.item.slot.startMin ?? 0) || a.order - b.order)
    .flatMap((x) => {
      const it = x.item;
      // 여러 구간인 할일은 구간마다 카드 (폰 타임라인과 같음). 시간은 그 구간의 시작·끝
      if (it.slot.kind === "timed" && it.slot.segments.length > 1)
        return it.slot.segments.map((g, i) => ({ item: { ...it, slot: { ...it.slot, startMin: g.startMin, endMin: g.endMin } }, seg: i, key: `${it.key}:${i}` }));
      return [{ item: it, seg: undefined as number | undefined, key: it.key }];
    })
    .sort((a, b) => RANK[a.item.slot.kind] - RANK[b.item.slot.kind] || (a.item.slot.startMin ?? 0) - (b.item.slot.startMin ?? 0) || (a.item.slot.endMin ?? 1e9) - (b.item.slot.endMin ?? 1e9));

  const patch = (v: TodayView, k: string, fn: (i: ViewItem) => ViewItem): TodayView => {
    const list = [...v.open, ...v.finished].map((i) => (i.key === k ? fn(i) : i));
    return { ...v, open: list.filter((i) => !i.done), finished: list.filter((i) => i.done) };
  };
  const toggle = (i: ViewItem) =>
    act({ type: "toggle", taskId: i.taskId, occDate: i.occDate }, (v) =>
      patch(v, i.key, (x) => ({ ...x, done: !x.done, progress: x.done ? 0 : 1, subtasks: x.subtasks.map((s) => ({ ...s, done: !x.done })) })),
    );
  const toggleSub = (i: ViewItem, subtaskId: string) =>
    act({ type: "subtask", taskId: i.taskId, occDate: i.occDate, subtaskId }, (v) =>
      patch(v, i.key, (x) => {
        const subtasks = x.subtasks.map((s) => (s.id === subtaskId ? { ...s, done: !s.done } : s));
        const every = subtasks.every((s) => s.done);
        return { ...x, subtasks, done: every, progress: every ? 1 : subtasks.filter((s) => s.done).length / subtasks.length };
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

  const timedIdx = rows.map((r, i) => (r.item.slot.kind === "timed" ? i : -1)).filter((i) => i >= 0);
  const firstTimed = timedIdx[0];

  return (
    <>
      <Header tabs={tabs} percent={percent} placeholder={date === realToday ? "할일 추가" : `${Number(mm)}월 ${Number(dd)}일 할일 추가`} after={subTabs || undefined} />
      <div className="split2">
        <div className="lcol">
          <div className="tlist">
            {rows.map(({ item, seg, key }, idx) => {
              const s = item.slot;
              const lab = s.kind !== "timed";
              const color = item.color ?? NO_CATEGORY;
              const prevTimed = idx > 0 && rows[idx - 1].item.slot.kind === "timed";
              const nextTimed = idx < rows.length - 1 && rows[idx + 1].item.slot.kind === "timed";
              const isNow = s.kind === "timed" && date === realToday && s.startMin != null && nowMin >= s.startMin && nowMin < (s.endMin ?? s.startMin + 60) && !item.done;
              return (
                <div key={key}>
                  {idx === firstTimed && idx > 0 && <div className="sgap" />}
                  <div className={`tl${lab ? " lab" : ""}${isNow ? " now" : ""}`} style={{ "--c": color } as React.CSSProperties}>
                    {lab ? (
                      <div className="tm one">{SLOT_LABEL[s.kind]}</div>
                    ) : (
                      <div className="tm"><span>{toClock(s.startMin ?? 0)}</span><span>{s.endMin != null ? toClock(s.endMin) : ""}</span></div>
                    )}
                    <div className={`rl${nextTimed ? " tn_" : ""}${s.endMin == null ? " noend" : ""}`}>
                      {prevTimed && <i className="u" />}
                      <i className="d s" />
                      {s.endMin != null && <i className="d e" />}
                    </div>
                    <Card
                      item={item}
                      seg={seg}
                      glow={isNow}
                      onToggle={() => toggle(item)}
                      onSub={(sid) => toggleSub(item, sid)}
                      onEdit={() => edit(draftOf(item, view.date))}
                      onPaint={() => paint.from(view.date < realToday ? "DONE" : "PLAN", item.taskId)}
                    />
                  </div>
                </div>
              );
            })}
          </div>
          {rows.length === 0 && <div className="empty">할일이 없어요</div>}
        </div>
        <Timetable view={view} paint={paint as Paint} setDate={setDate} act={act} nowMin={nowMin} />
      </div>
    </>
  );
}
