"use client";

import { useEffect, useState } from "react";
import type { TodayView, ViewItem } from "@/lib/today";
import { toLunar } from "@/lib/dates";
import type { RepeatUnit } from "@/lib/model";
import { LAST_DAY_BIT, monthDayBit, weekdayBit } from "@/lib/repeat";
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
  // 반복 설정 (폰 수정 시트와 같음). moveTo 는 '이번 회차 날짜'
  repeatUnit: RepeatUnit;
  repeatDays: number;
  lunar: boolean;
  repeatUntil: string | null;
  moveTo: string | null;
}

let counter = 0;
const key = () => `k${++counter}`;

export const blankDraft = (title: string, date: string, groupId: string | null = null): Draft => ({
  title, categoryId: null, groupId, dateType: "DAY", date, endDate: date, allDay: true, startMin: null, endMin: null,
  isDday: false, memo: "", subtasks: [], occDate: null, repeat: null,
  repeatUnit: "NONE", repeatDays: 0, lunar: false, repeatUntil: null, moveTo: null,
});

export const draftOf = (i: ViewItem, viewDate: string): Draft => {
  const date = i.edit.startDate ?? viewDate;
  return {
    id: i.taskId, title: i.title, categoryId: i.categoryId, groupId: i.groupId, dateType: i.dateType, date, endDate: i.edit.endDate ?? date,
    allDay: i.edit.allDay || i.edit.startMin == null, startMin: i.edit.startMin, endMin: i.edit.endMin,
    isDday: i.edit.isDday, memo: i.memo, subtasks: i.subtasks.map((s) => ({ k: key(), id: s.id, title: s.title, done: s.done })),
    occDate: i.occDate, repeat: i.repeat,
    repeatUnit: i.edit.repeatUnit, repeatDays: i.edit.repeatDays, lunar: i.edit.lunar, repeatUntil: i.edit.repeatUntil, moveTo: i.edit.occDate,
  };
};

function Toggle({ on, onChange }: { on: boolean; onChange: (v: boolean) => void }) {
  return (
    <button type="button" role="switch" aria-checked={on} className={`sw${on ? " on" : ""}`} onClick={() => onChange(!on)}><i /></button>
  );
}

const DOW = ["일", "월", "화", "수", "목", "금", "토"];
// 폰 dateText 와 같음: 올해가 아니면 연도도 보여 줌
const fmtDate = (v: string) => {
  const dt = new Date(`${v}T00:00:00`);
  const y = Number(v.slice(0, 4));
  return `${y === new Date().getFullYear() ? "" : `${y}.`}${Number(v.slice(5, 7))}.${Number(v.slice(8, 10))} ${DOW[dt.getDay()]}요일`;
};
const openPicker = (el: HTMLInputElement) => { try { el.showPicker(); } catch { /* 지원 안 하면 직접 입력 */ } };

// 폰처럼 글자로 보이고, 누르면 브라우저 날짜 선택창이 뜸
function DatePick({ value, min, text, cls, onChange }: { value: string; min?: string; text?: string; cls?: string; onChange: (v: string) => void }) {
  return (
    <span className={`pk${cls ? ` ${cls}` : ""}`}>
      {text ?? fmtDate(value)}
      <input type="date" value={value} min={min} onClick={(e) => openPicker(e.currentTarget)} onChange={(e) => e.target.value && onChange(e.target.value)} />
    </span>
  );
}
function TimePick({ value, onChange }: { value: number | null; onChange: (v: number | null) => void }) {
  return (
    <span className="pk">
      {value != null ? toClock(value) : "--:--"}
      <input type="time" value={value != null && value < 1440 ? toClock(value) : ""} onClick={(e) => openPicker(e.currentTarget)} onChange={(e) => onChange(fromClock(e.target.value))} />
    </span>
  );
}

const UNITS: [RepeatUnit, string][] = [["NONE", "안 함"], ["DAILY", "매일"], ["WEEKLY", "매주"], ["MONTHLY", "매월"], ["YEARLY", "매년"]];
const WEEK = ["월", "화", "수", "목", "금", "토", "일"];

// 반복 (하루 할일에서만): 폰 RepeatLines 와 같은 줄 구성
function RepeatLines({ d, set }: { d: Draft; set: (p: Partial<Draft>) => void }) {
  const setUnit = (unit: RepeatUnit) => {
    if (d.repeatUnit === unit) return;
    const days = unit === "WEEKLY" ? weekdayBit(d.date) : unit === "MONTHLY" ? monthDayBit(Number(d.date.slice(8, 10))) : 0;
    set({ repeatUnit: unit, repeatDays: days });
  };
  // 요일·날짜는 최소 하나는 남김
  const toggle = (bit: number) => { if (d.repeatDays !== bit) set({ repeatDays: d.repeatDays ^ bit }); };
  return (
    <>
      <div className="rw">
        <label>반복</label>
        <div className="dseg">
          {UNITS.map(([u, name]) => (
            <button type="button" key={u} className={`sg${d.repeatUnit === u ? " on" : ""}`} onClick={() => setUnit(u)}><span>{name}</span></button>
          ))}
        </div>
      </div>
      {d.repeatUnit !== "NONE" && (
        <>
          {d.repeatUnit === "WEEKLY" && (
            <div className="wk">
              {WEEK.map((n, i) => (
                <button type="button" key={n} className={`wd${(d.repeatDays & (1 << i)) !== 0 ? " on" : ""}${i === 5 ? " sa" : i === 6 ? " su" : ""}`} onClick={() => toggle(1 << i)}>{n}</button>
              ))}
            </div>
          )}
          {d.repeatUnit === "MONTHLY" && (
            <div className="md">
              {Array.from({ length: 31 }, (_, k) => k + 1).map((day) => (
                <button type="button" key={day} className={`mdc${(d.repeatDays & monthDayBit(day)) !== 0 ? " on" : ""}`} onClick={() => toggle(monthDayBit(day))}><span>{day}</span></button>
              ))}
              <button type="button" className={`mdl${(d.repeatDays & LAST_DAY_BIT) !== 0 ? " on" : ""}`} onClick={() => toggle(LAST_DAY_BIT)}>마지막 날</button>
            </div>
          )}
          {d.repeatUnit === "YEARLY" && (
            <div className="rw">
              <label>음력</label>
              <div className="v r">
                {d.lunar && (() => { const l = toLunar(d.date); return <span className="mu">음력 {l.leap ? "윤" : ""}{l.month}월 {l.day}일</span>; })()}
                <Toggle on={d.lunar} onChange={(on) => set({ lunar: on })} />
              </div>
            </div>
          )}
          <div className="rw">
            <label>끝나는 날</label>
            <div className="v r">
              <DatePick
                cls={d.repeatUntil ? "" : "fa"}
                text={d.repeatUntil ? fmtDate(d.repeatUntil) : "계속"}
                value={d.repeatUntil ?? d.date}
                min={d.date}
                onChange={(v) => set({ repeatUntil: v < d.date ? d.date : v })}
              />
              {d.repeatUntil ? (
                <button type="button" className="xx2" onClick={() => set({ repeatUntil: null })} aria-label="끝나는 날 지우기"><Svg d={I.close} /></button>
              ) : (
                <span className="ch2"><Svg d={I.right} /></span>
              )}
            </div>
          </div>
          {d.occDate && (
            <div className="rw">
              <label>이번 회차 날짜</label>
              <div className="v r">
                <DatePick cls="ac" value={d.moveTo ?? d.date} onChange={(v) => set({ moveTo: v })} />
                <span className="ch2"><Svg d={I.right} /></span>
              </div>
            </div>
          )}
        </>
      )}
    </>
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
          <div className="v r">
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

          <>
            {/* 날짜 및 시간: 폰과 같은 행 구조 (라벨 왼쪽, 값 오른쪽, 행마다 가는 줄) */}
            <div className="rw">
              <label>날짜 및 시간</label>
              <div className="dseg">
                <button type="button" className={`sg${d.dateType === "DAY" ? " on" : ""}`} onClick={() => set({ dateType: "DAY", allDay: d.allDay || d.startMin == null })}><span>하루</span></button>
                {d.dateType === "DAY" && (
                  <Toggle
                    on={d.allDay}
                    onChange={(on) => {
                      if (on) return set({ allDay: true, startMin: null, endMin: null });
                      // 끄면 지금 시각부터 1시간 (폰과 같음)
                      const now = new Date();
                      const from = d.startMin ?? Math.min(now.getHours() * 60 + now.getMinutes(), 24 * 60 - 10);
                      set({ allDay: false, startMin: from, endMin: d.endMin ?? Math.min(from + 60, 24 * 60) });
                    }}
                  />
                )}
                <button type="button" className={`sg${d.dateType === "RANGE" ? " on" : ""}`} onClick={() => d.dateType !== "RANGE" && set({ dateType: "RANGE", endDate: d.endDate < d.date ? d.date : d.endDate, allDay: true, startMin: null, endMin: null })}><span>기간</span></button>
                <button type="button" className={`sg${someday ? " on" : ""}`} onClick={() => !someday && set({ dateType: "KEEP" })}><span>언젠가</span></button>
              </div>
            </div>
            {d.dateType === "DAY" && (
              <div className={`rw${d.allDay ? "" : " nob"}`}>
                <label>{d.repeatUnit === "NONE" ? "" : d.repeatUnit === "YEARLY" ? "기준일" : "시작일"}</label>
                <div className="v r">
                  <DatePick value={d.date} onChange={(v) => set({ date: v, endDate: v })} />
                  {d.allDay ? (
                    <span className="ch2"><Svg d={I.right} /></span>
                  ) : (
                    <span className="dtm">
                      <TimePick value={d.startMin} onChange={(v) => set({ startMin: v })} />
                      <span className="mu">–</span>
                      <TimePick value={d.endMin} onChange={(v) => set({ endMin: v })} />
                    </span>
                  )}
                </div>
              </div>
            )}
            {d.dateType === "DAY" && !d.allDay && d.startMin != null && (
              <div className="chips">
                {[-30, -10, 10, 30].map((step) => (
                  <button
                    type="button"
                    key={step}
                    className="chip"
                    onClick={() => {
                      const from = d.startMin ?? 0;
                      const end = (d.endMin ?? from + 60) + step;
                      set({ endMin: Math.min(Math.max(end, Math.min(from + 10, 24 * 60)), 24 * 60) });
                    }}
                  >{step > 0 ? `+${step}` : `−${-step}`}</button>
                ))}
              </div>
            )}
            {d.dateType === "RANGE" && (
              <div className="rw">
                <div className="v r">
                  <DatePick value={d.date} onChange={(v) => set({ date: v, endDate: d.endDate < v ? v : d.endDate })} />
                  <span className="mu">–</span>
                  <DatePick value={d.endDate} min={d.date} onChange={(v) => set({ endDate: v })} />
                  <span className="ch2"><Svg d={I.right} /></span>
                </div>
              </div>
            )}
            {d.dateType === "DAY" && <RepeatLines d={d} set={set} />}
            {someday && (
              <div className="rw">
                <div className="dseg">
                  <button type="button" className={`sg${d.dateType === "FOLLOW" ? " on" : ""}`} onClick={() => set({ dateType: "FOLLOW" })}><span>따라오는 할일</span></button>
                  <button type="button" className={`sg${d.dateType === "KEEP" ? " on" : ""}`} onClick={() => set({ dateType: "KEEP" })}><span>모아둔 할일</span></button>
                </div>
              </div>
            )}
          </>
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
