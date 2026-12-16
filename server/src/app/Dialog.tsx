"use client";

import { useEffect, useState } from "react";
import type { TodayView, ViewItem } from "@/lib/today";
import { Check, fromClock, Heart, I, Svg, toClock } from "./ui";

// 할일 추가·수정 창 (오늘·캘린더 화면에서 함께 씀)

export type DateType = "DAY" | "RANGE" | "FOLLOW" | "KEEP";

// ---- 수정 창
export interface SubDraft { k: string; id?: string; title: string; done: boolean }
export interface Draft {
  id?: string;
  title: string;
  categoryId: string | null;
  groupId: string | null; // 카테고리 없이 고른 그룹
  dateType: DateType;
  date: string;
  endDate: string;
  allDay: boolean;
  startMin: number | null;
  endMin: number | null;
  isDday: boolean;
  memo: string;
  subtasks: SubDraft[];
  occDate: string | null;
  repeat: string | null;
}

let counter = 0;
const key = () => `k${++counter}`;

export const blankDraft = (title: string, date: string, groupId: string | null = null): Draft => ({
  title, categoryId: null, groupId, dateType: "DAY", date, endDate: date, allDay: true, startMin: null, endMin: null,
  isDday: false, memo: "", subtasks: [], occDate: null, repeat: null,
});

export const draftOf = (i: ViewItem, viewDate: string): Draft => {
  const date = i.edit.startDate ?? viewDate;
  return {
    id: i.taskId, title: i.title, categoryId: i.categoryId, groupId: i.groupId, dateType: i.dateType, date, endDate: i.edit.endDate ?? date,
    allDay: i.edit.allDay || i.edit.startMin == null, startMin: i.edit.startMin, endMin: i.edit.endMin,
    isDday: i.edit.isDday, memo: i.memo, subtasks: i.subtasks.map((s) => ({ k: key(), id: s.id, title: s.title, done: s.done })),
    occDate: i.occDate, repeat: i.repeat,
  };
};

function Toggle({ on, onChange }: { on: boolean; onChange: (v: boolean) => void }) {
  return (
    <button type="button" role="switch" aria-checked={on} className={`sw${on ? " on" : ""}`} onClick={() => onChange(!on)}><i /></button>
  );
}

export function Dialog({ initial, categories, groups, onClose, onSave, onDelete, onSkip }: {
  initial: Draft;
  categories: TodayView["categories"];
  groups: TodayView["groupChoices"];
  onClose: () => void;
  onSave: (d: Draft) => void;
  onDelete: () => void;
  onSkip: () => void;
}) {
  const [d, setD] = useState(initial);
  const [pickCat, setPickCat] = useState(false);
  const [focusKey, setFocusKey] = useState<string | null>(null);
  const [delAsk, setDelAsk] = useState(false);
  const set = (patch: Partial<Draft>) => setD((old) => ({ ...old, ...patch }));
  const isNew = !initial.id;
  const someday = d.dateType === "FOLLOW" || d.dateType === "KEEP";
  const cat = categories.find((c) => c.id === d.categoryId);
  const group = cat ? undefined : groups.find((g) => g.id === d.groupId);
  const marks = d.subtasks.filter((s) => s.title.trim());
  const doneCount = marks.filter((s) => s.done).length;
  const canSave = d.title.trim() !== "";

  const setSub = (k: string, patch: Partial<SubDraft>) => set({ subtasks: d.subtasks.map((s) => (s.k === k ? { ...s, ...patch } : s)) });
  const addSub = (after?: string) => {
    const s = { k: key(), title: "", done: false };
    const at = after ? d.subtasks.findIndex((x) => x.k === after) + 1 : d.subtasks.length;
    const next = [...d.subtasks];
    next.splice(at, 0, s);
    set({ subtasks: next });
    setFocusKey(s.k);
  };

  const submit = () => canSave && onSave(d);

  // 창 안에 포커스가 없어도 Esc 로 닫힘
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && onClose();
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose]);

  return (
    <>
      <div className="dim" onClick={onClose} />
      <div
        className="dlg"
        role="dialog"
        aria-label={isNew ? "할일 추가" : "할일 수정"}
        onKeyDown={(e) => {
          if (e.key === "Escape") onClose();
          if (e.key === "Enter" && (e.ctrlKey || e.metaKey)) submit();
        }}
      >
        <div className="dh">
          <button type="button" className="x" onClick={onClose} aria-label="닫기"><Svg d={I.close} /></button>
          <b>{isNew ? "할일 추가" : "할일 수정"}</b>
          <button type="button" className="okb" onClick={submit} disabled={!canSave} aria-label="저장"><Svg d={I.check} /></button>
        </div>
        <div className="dt">
          <input
            autoFocus={isNew ? d.title === "" : false}
            value={d.title}
            placeholder="할일 이름"
            onChange={(e) => set({ title: e.target.value })}
            onKeyDown={(e) => {
              if (e.key === "Enter" && !e.nativeEvent.isComposing && !e.ctrlKey && !e.metaKey) submit();
            }}
          />
        </div>

        <div className="rw click" onClick={() => setPickCat(!pickCat)}>
          <label>카테고리</label>
          <div className="v">
            {cat ? (
              <>
                <Heart colors={[cat.color]} />
                <span>{cat.name}</span>
                <span className="path">{cat.label.split(" › ").slice(0, -1).join(" › ")}</span>
              </>
            ) : group ? (
              <span>{group.label} › <span className="mu">카테고리 없음</span></span>
            ) : (
              <span className="mu">없음</span>
            )}
          </div>
          <span className="ch2"><Svg d={pickCat ? I.down : I.right} /></span>
        </div>
        {pickCat && (
          <div className="catlist">
            <button type="button" className={`catopt${d.categoryId == null && !group ? " on" : ""}`} onClick={() => { set({ categoryId: null, groupId: null }); setPickCat(false); }}>
              <span className="mu">없음</span>
            </button>
            {groups.map((g) => (
              <button type="button" key={g.id} className={`catopt${group?.id === g.id ? " on" : ""}`} onClick={() => { set({ categoryId: null, groupId: g.id }); setPickCat(false); }}>
                <span>{g.label} › <span className="mu">카테고리 없음</span></span>
              </button>
            ))}
            {categories.map((c) => (
              <button type="button" key={c.id} className={`catopt${c.id === d.categoryId ? " on" : ""}`} onClick={() => { set({ categoryId: c.id, groupId: null }); setPickCat(false); }}>
                <Heart colors={[c.color]} />
                <span>{c.label}</span>
              </button>
            ))}
          </div>
        )}

        {d.repeat ? (
          <div className="note">{d.repeat} 반복 할일이에요. 날짜·시간·반복은 폰에서 고쳐 주세요.</div>
        ) : (
          <>
            <div className="rw">
              <label>날짜</label>
              <div className="v seg">
                <button type="button" className={someday ? "on" : ""} onClick={() => !someday && set({ dateType: "FOLLOW" })}>언젠가</button>
                <button type="button" className={d.dateType === "DAY" ? "on" : ""} onClick={() => set({ dateType: "DAY" })}>하루</button>
                <button type="button" className={d.dateType === "RANGE" ? "on" : ""} onClick={() => set({ dateType: "RANGE", endDate: d.endDate < d.date ? d.date : d.endDate })}>기간</button>
                {d.dateType === "DAY" && (
                  <span className="dtx"><input type="date" value={d.date} onChange={(e) => e.target.value && set({ date: e.target.value, endDate: e.target.value })} /></span>
                )}
                {d.dateType === "RANGE" && (
                  <span className="dtx">
                    <input type="date" value={d.date} onChange={(e) => e.target.value && set({ date: e.target.value, endDate: d.endDate < e.target.value ? e.target.value : d.endDate })} />
                    ~
                    <input type="date" min={d.date} value={d.endDate} onChange={(e) => e.target.value && set({ endDate: e.target.value })} />
                  </span>
                )}
              </div>
            </div>
            {someday && (
              <div className="rw">
                <label />
                <div className="v seg">
                  <button type="button" className={d.dateType === "FOLLOW" ? "on" : ""} onClick={() => set({ dateType: "FOLLOW" })}>따라오는 할일</button>
                  <button type="button" className={d.dateType === "KEEP" ? "on" : ""} onClick={() => set({ dateType: "KEEP" })}>모아둔 할일</button>
                </div>
              </div>
            )}
            {!someday && (
              <>
                <div className="rw">
                  <label>하루종일</label>
                  <div className="v" />
                  <Toggle on={d.allDay} onChange={(on) => set(on ? { allDay: true, startMin: null, endMin: null } : { allDay: false, startMin: d.startMin ?? 540 })} />
                </div>
                {!d.allDay && (
                  <div className="rw">
                    <label>시간</label>
                    <div className="v">
                      <span className="dtx" style={{ marginLeft: 0 }}>
                        <input type="time" value={d.startMin != null ? toClock(d.startMin) : ""} onChange={(e) => set({ startMin: fromClock(e.target.value) })} />
                        ~
                        <input type="time" value={d.endMin != null ? toClock(d.endMin) : ""} onChange={(e) => set({ endMin: fromClock(e.target.value) })} />
                      </span>
                    </div>
                  </div>
                )}
              </>
            )}
          </>
        )}
        {!someday && (
          <div className="rw">
            <label>D-DAY로 표시</label>
            <div className="v" />
            <Toggle on={d.isDday} onChange={(on) => set({ isDday: on })} />
          </div>
        )}
        <div className="rw">
          <label>메모</label>
          <div className="v"><textarea rows={1} value={d.memo} onChange={(e) => set({ memo: e.target.value })} /></div>
        </div>

        <div className="sbh"><b>세부할일</b>{marks.length > 0 && <em>{doneCount}/{marks.length}</em>}</div>
        {d.subtasks.map((s) => (
          <div className="sb" key={s.k}>
            <Check done={s.done} color="var(--accent)" size={13} onClick={() => setSub(s.k, { done: !s.done })} />
            <input
              className={s.done ? "dn" : ""}
              value={s.title}
              ref={(el) => { if (el && focusKey === s.k) { el.focus(); setFocusKey(null); } }}
              onChange={(e) => setSub(s.k, { title: e.target.value })}
              onKeyDown={(e) => {
                if (e.key === "Enter" && !e.nativeEvent.isComposing && !e.ctrlKey && !e.metaKey) { e.preventDefault(); if (s.title.trim()) addSub(s.k); }
              }}
            />
            <button type="button" className="xx" onClick={() => set({ subtasks: d.subtasks.filter((x) => x.k !== s.k) })} aria-label="세부할일 삭제"><Svg d={I.close} /></button>
          </div>
        ))}
        <button type="button" className="sb add" onClick={() => addSub()}>
          <span className="plus2"><Svg d={I.plus} /></span><span>세부할일 추가</span>
        </button>

        {!isNew && (
          <div className="delbar">
            {d.repeat && d.occDate && delAsk ? (
              // 폰과 같게: 반복 할일은 이번만/전체를 고름
              <div className="delask">
                <button type="button" onClick={onSkip}><Svg d={I.trash} />이번만</button>
                <button type="button" onClick={onDelete}><Svg d={I.trash} />전체</button>
              </div>
            ) : (
              <button type="button" className="delb" title="할일 삭제" aria-label="할일 삭제" onClick={() => (d.repeat && d.occDate ? setDelAsk(true) : onDelete())}>
                <Svg d={I.trash} />
              </button>
            )}
          </div>
        )}
      </div>
    </>
  );
}
