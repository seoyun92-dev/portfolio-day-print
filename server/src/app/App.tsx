"use client";

import { useCallback, useEffect, useId, useRef, useState } from "react";
import type { TodayView, ViewItem } from "@/lib/today";

// PC 웹앱: 폰 오늘 화면과 같은 한 열. 데이터는 서버(/api/web/*)에서 받고, 폰과는 서버를 통해 맞춰진다

type DateType = "DAY" | "RANGE" | "FOLLOW" | "KEEP";
type Action = Record<string, unknown>;

const NO_CATEGORY = "#8c93a1";
const DAYS = ["월", "화", "수", "목", "금", "토", "일"];

const p2 = (n: number) => String(n).padStart(2, "0");
const localDate = () => {
  const d = new Date();
  return `${d.getFullYear()}-${p2(d.getMonth() + 1)}-${p2(d.getDate())}`;
};
const tzOffset = () => -new Date().getTimezoneOffset();
const weekdayIndex = (date: string) => (new Date(`${date}T12:00:00Z`).getUTCDay() + 6) % 7; // 월=0
const ddayText = (n: number) => (n === 0 ? "D-DAY" : n > 0 ? `D-${n}` : `D+${-n}`);
const toClock = (m: number) => `${p2(Math.floor(m / 60))}:${p2(m % 60)}`;
const fromClock = (s: string) => (s ? Number(s.slice(0, 2)) * 60 + Number(s.slice(3, 5)) : null);

// ---- 아이콘
const Svg = ({ d, className }: { d: string; className?: string }) => (
  <svg className={className} viewBox="0 0 24 24" aria-hidden="true"><path d={d} /></svg>
);
const I = {
  check: "M5 12.5l4.5 4.5L19 7",
  pencil: "M21.17 6.81a2.83 2.83 0 0 0-4-4L3.84 16.17a2 2 0 0 0-.5.83l-1.32 4.35a.5.5 0 0 0 .62.62l4.35-1.32a2 2 0 0 0 .83-.5z M15 5l4 4",
  right: "M9 6l6 6-6 6",
  down: "M6 9l6 6 6-6",
  close: "M6 6l12 12M18 6L6 18",
  plus: "M12 5v14M5 12h14",
  enter: "M20 4v7a4 4 0 0 1-4 4H4M9 10l-5 5 5 5",
};

function Heart({ colors, off }: { colors: string[]; off?: boolean }) {
  const id = useId().replace(/[^a-zA-Z0-9]/g, "");
  const n = colors.length;
  const fill = off ? "#eceff4" : n === 0 ? "#dfe3ec" : n === 1 ? colors[0] : `url(#h${id})`;
  return (
    <span className="hrt">
      <svg viewBox="0 0 24 24" aria-hidden="true">
        {n > 1 && !off && (
          <defs>
            <linearGradient id={`h${id}`} x1="0" y1="0" x2="1" y2="0">
              {colors.flatMap((c, i) => [
                <stop key={`a${i}`} offset={i / n} stopColor={c} />,
                <stop key={`b${i}`} offset={(i + 1) / n} stopColor={c} />,
              ])}
            </linearGradient>
          </defs>
        )}
        <path
          d="M2 9.5a5.5 5.5 0 0 1 9.591-3.676 .56 .56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5"
          fill={fill}
          stroke={fill}
        />
      </svg>
    </span>
  );
}

function Check({ done, color, size = 15, onClick }: { done: boolean; color: string; size?: 15 | 13; onClick: () => void }) {
  return (
    <button type="button" className={`ck s${size}${done ? " on" : ""}`} style={{ "--c": color } as React.CSSProperties} onClick={onClick} aria-label={done ? "완료 취소" : "완료"}>
      <i>{done && <Svg d={I.check} />}</i>
    </button>
  );
}

// ---- 카드
function Card({ item, onToggle, onSub, onEdit }: {
  item: ViewItem;
  onToggle: () => void;
  onSub: (subtaskId: string) => void;
  onEdit: () => void;
}) {
  const [open, setOpen] = useState(false);
  const color = item.color ?? NO_CATEGORY;
  const doneCount = item.subtasks.filter((s) => s.done).length;
  return (
    <article className={`card${item.categoryName || item.groupId ? "" : " nocat"}`} style={{ "--c": color } as React.CSSProperties}>
      <div className="ch">
        {(item.categoryName || item.groupId) && <span className="rb"><b>{item.categoryName ?? "카테고리 없음"}</b></span>}
        <span className="tg">{item.tags.join(" ")}</span>
        <span className="wh">
          <b>{item.strong}</b>
          {item.light && <span>{item.light}</span>}
          {item.repeat && <span>{item.repeat}</span>}
          {item.dday && <span className="dd">{item.dday}</span>}
        </span>
      </div>
      <div className="cb">
        <div className="tr">
          <Check done={item.done} color={color} onClick={onToggle} />
          <span className={`tt${item.done ? " dn" : ""}`}>{item.title}</span>
          {item.subtasks.length > 0 && (
            <button type="button" className="ib" onClick={() => setOpen(!open)} aria-label={open ? "세부할일 접기" : "세부할일 펼치기"}>
              <Svg className="ic" d={open ? I.down : I.right} />
            </button>
          )}
          <button type="button" className="ib" onClick={onEdit} aria-label="수정"><Svg className="ic" d={I.pencil} /></button>
        </div>
        {item.memo && <div className="memo">{item.memo}</div>}
        {item.subtasks.length > 0 && (
          <div className="pg">
            <div className="bar"><i style={{ width: `${Math.round(item.progress * 100)}%` }} /></div>
            <em>{Math.round(item.progress * 100)}%</em>
          </div>
        )}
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

// ---- 수정 창
interface SubDraft { k: string; id?: string; title: string; done: boolean }
interface Draft {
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

const blankDraft = (title: string, date: string, groupId: string | null = null): Draft => ({
  title, categoryId: null, groupId, dateType: "DAY", date, endDate: date, allDay: true, startMin: null, endMin: null,
  isDday: false, memo: "", subtasks: [], occDate: null, repeat: null,
});

const draftOf = (i: ViewItem, viewDate: string): Draft => {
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

function Dialog({ initial, categories, groups, onClose, onSave, onDelete, onSkip }: {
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
          <div style={{ marginTop: 8, borderTop: "1px solid var(--line)" }}>
            {d.repeat && d.occDate && <button type="button" className="del alt" style={{ marginTop: 4 }} onClick={onSkip}>이번 회차만 삭제</button>}
            <button type="button" className="del" style={{ marginTop: 0, borderTop: 0 }} onClick={onDelete}>할일 삭제</button>
          </div>
        )}
      </div>
    </>
  );
}

// ---- 로그인
function Login({ onDone }: { onDone: () => void }) {
  const [token, setToken] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const go = async () => {
    if (!token.trim() || busy) return;
    setBusy(true);
    setError("");
    try {
      const res = await fetch("/api/web/login", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ token }) });
      if (res.ok) return onDone();
      setError(res.status === 429 ? "잠시 뒤에 다시 해 주세요" : "토큰이 맞지 않아요");
    } catch {
      setError("서버에 연결하지 못했어요");
    } finally {
      setBusy(false);
    }
  };
  return (
    <div className="login">
      <h1>DayPrint</h1>
      <p>폰 앱 설정의 동기화 토큰을 입력해 주세요. 이 브라우저에 90일 동안 기억돼요.</p>
      <div className="inl">
        <input
          type="password"
          autoFocus
          autoComplete="current-password"
          placeholder="토큰"
          value={token}
          onChange={(e) => setToken(e.target.value)}
          onKeyDown={(e) => e.key === "Enter" && !e.nativeEvent.isComposing && go()}
        />
        <button type="button" className="ent" onClick={go} disabled={!token.trim() || busy} aria-label="로그인"><Svg d={I.enter} /></button>
      </div>
      <div className="err">{error}</div>
    </div>
  );
}

// ---- 앱
export default function App() {
  const [phase, setPhase] = useState<"loading" | "login" | "ready">("loading");
  const [view, setView] = useState<TodayView | null>(null);
  const [date, setDate] = useState<string | null>(null); // null = 오늘
  const [tab, setTab] = useState<string | null>(null);
  const [text, setText] = useState("");
  const [dialog, setDialog] = useState<Draft | null>(null);
  const [toast, setToast] = useState("");
  const [syncedAt, setSyncedAt] = useState<Date | null>(null);
  const [offline, setOffline] = useState(false);
  const dateRef = useRef<string | null>(null);
  dateRef.current = date;

  const load = useCallback(async () => {
    const real = localDate();
    try {
      const res = await fetch(`/api/web/today?date=${dateRef.current ?? real}&real=${real}&tz=${tzOffset()}`, { cache: "no-store" });
      if (res.status === 401) return setPhase("login");
      if (!res.ok) throw new Error(String(res.status));
      setView(await res.json());
      setPhase("ready");
      setSyncedAt(new Date());
      setOffline(false);
    } catch {
      setOffline(true);
    }
  }, []);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void load();
    // 폰에서 바꾼 것이 보이도록: 30초마다, 그리고 이 탭으로 돌아올 때
    const t = setInterval(() => !document.hidden && void load(), 30_000);
    const onVisible = () => !document.hidden && void load();
    document.addEventListener("visibilitychange", onVisible);
    return () => { clearInterval(t); document.removeEventListener("visibilitychange", onVisible); };
  }, [load]);

  useEffect(() => {
    if (!toast) return;
    const t = setTimeout(() => setToast(""), 4000);
    return () => clearTimeout(t);
  }, [toast]);

  const act = async (action: Action, optimistic?: (v: TodayView) => TodayView) => {
    if (optimistic) setView((v) => (v ? optimistic(v) : v));
    try {
      const res = await fetch("/api/web/act", {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ action, today: localDate() }),
      });
      if (res.status === 401) return setPhase("login");
      if (!res.ok) setToast(res.status === 404 ? "폰에서 이미 지워진 할일이에요" : "저장하지 못했어요");
    } catch {
      setToast("서버에 연결하지 못했어요");
    }
    await load();
  };

  const patch = (v: TodayView, k: string, fn: (i: ViewItem) => ViewItem): TodayView => {
    const all = [...v.open, ...v.finished].map((i) => (i.key === k ? fn(i) : i));
    return { ...v, open: all.filter((i) => !i.done), finished: all.filter((i) => i.done) };
  };
  const toggle = (i: ViewItem) =>
    act({ type: "toggle", taskId: i.taskId, occDate: i.occDate }, (v) =>
      patch(v, i.key, (x) => ({ ...x, done: !x.done, progress: x.done ? 0 : 1, subtasks: x.subtasks.map((s) => ({ ...s, done: !x.done })) })),
    );
  const toggleSub = (i: ViewItem, subtaskId: string) =>
    act({ type: "subtask", taskId: i.taskId, occDate: i.occDate, subtaskId }, (v) =>
      patch(v, i.key, (x) => {
        const subtasks = x.subtasks.map((s) => (s.id === subtaskId ? { ...s, done: !s.done } : s));
        const all = subtasks.every((s) => s.done);
        return { ...x, subtasks, done: all, progress: all ? 1 : subtasks.filter((s) => s.done).length / subtasks.length };
      }),
    );

  const saveDraft = async (d: Draft) => {
    setDialog(null);
    await act({
      type: "save",
      draft: {
        id: d.id, title: d.title.trim(), categoryId: d.categoryId, groupId: d.categoryId ? null : d.groupId, dateType: d.dateType, date: d.date,
        endDate: d.dateType === "RANGE" && d.endDate > d.date ? d.endDate : d.date,
        allDay: d.allDay, startMin: d.allDay ? null : d.startMin, endMin: d.allDay ? null : d.endMin,
        isDday: d.isDday, memo: d.memo,
        subtasks: d.subtasks.map((s) => ({ id: s.id, title: s.title, done: s.done })),
        occDate: d.occDate,
      },
    });
  };

  const quickAdd = async () => {
    const title = text.trim();
    if (!title || !view) return;
    setText("");
    await saveDraft(blankDraft(title, view.date, tab));
  };

  const logout = async () => {
    await fetch("/api/web/logout", { method: "POST" });
    setView(null);
    setPhase("login");
  };

  if (phase === "loading") return null;
  if (phase === "login") return <Login onDone={() => { setPhase("loading"); void load(); }} />;
  if (!view) return null;

  const realToday = view.realToday;
  const top = view.tabs.find((t) => t.id === tab || t.children.some((c) => c.id === tab));
  const within = (i: ViewItem) => tab == null || i.groupIds.includes(tab);
  const open = view.open.filter(within);
  const finished = view.finished.filter(within);
  const all = [...open, ...finished];
  const percent = all.length === 0 ? 0 : Math.round((all.reduce((n, i) => n + i.progress, 0) / all.length) * 100);
  const wi = weekdayIndex(view.date);
  const [yy, mm, dd] = view.date.split("-");
  const card = (i: ViewItem) => (
    <Card key={i.key} item={i} onToggle={() => toggle(i)} onSub={(s) => toggleSub(i, s)} onEdit={() => setDialog(draftOf(i, view.date))} />
  );

  return (
    <>
      <div className="top">
        <span className={`sy${offline ? " err" : ""}`}>{offline ? "연결 끊김" : syncedAt ? `동기화됨 ${p2(syncedAt.getHours())}:${p2(syncedAt.getMinutes())}` : ""}</span>
        <button type="button" onClick={logout}>로그아웃</button>
      </div>
      <main className="colin">
        <header className="hd">
          <div className="hd-top">
            <div className="date">
              <b>{Number(dd)}</b>
              <span><i>{yy}.{mm}</i><i>{DAYS[wi]}요일</i></span>
            </div>
            <div className="week">
              {view.week.map((w, n) => {
                const selected = w.date === view.date;
                const cls = n === 5 ? " sat" : n === 6 ? " sun" : "";
                return (
                  <button type="button" key={w.date} className={`wd${cls}${selected ? " sel" : ""}`} onClick={() => { setDate(w.date === realToday ? null : w.date); dateRef.current = w.date === realToday ? null : w.date; void load(); }}>
                    <em>{DAYS[n]}</em>
                    {selected ? <span className="tdy">{Number(w.date.slice(8))}</span>
                      : w.date === realToday ? <span className="tdy ring">{Number(w.date.slice(8))}</span>
                      : w.date < realToday ? <Heart colors={w.colors} />
                      : <Heart colors={[]} off />}
                  </button>
                );
              })}
            </div>
          </div>
          {view.dday && <div className="dday"><span>{ddayText(view.dday.days)}</span>{view.dday.title}</div>}
          <div className="tabs">
            <button type="button" className={`tab${tab == null ? " on" : ""}`} onClick={() => setTab(null)}>전체</button>
            {view.tabs.map((t) => (
              <button type="button" key={t.id} className={`tab${top?.id === t.id ? " on" : ""}`} onClick={() => setTab(t.id)}>{t.name}</button>
            ))}
            <s className="pct" style={{ textDecoration: "none" }}>{percent}%</s>
          </div>
          {top && top.children.length > 0 && (
            <div className="subtabs">
              <button type="button" className={`subtab${tab === top.id ? " on" : ""}`} onClick={() => setTab(top.id)}>전체</button>
              {top.children.map((c) => (
                <button type="button" key={c.id} className={`subtab${tab === c.id ? " on" : ""}`} onClick={() => setTab(c.id)}>{c.name}</button>
              ))}
            </div>
          )}
        </header>

        <div className="inwrap">
          <div className="inl">
            <button type="button" className="plus" onClick={() => setDialog(blankDraft(text.trim(), view.date, tab))} aria-label="상세 설정으로 추가"><Svg d={I.plus} /></button>
            <input
              value={text}
              placeholder={view.date === realToday ? "할일 적기" : `${Number(mm)}월 ${Number(dd)}일 할일 적기`}
              onChange={(e) => setText(e.target.value)}
              onKeyDown={(e) => {
                if (e.key !== "Enter" || e.nativeEvent.isComposing) return;
                e.preventDefault();
                if (e.shiftKey) { setDialog(blankDraft(text.trim(), view.date, tab)); setText(""); } else void quickAdd();
              }}
            />
            <button type="button" className="ent" onClick={() => void quickAdd()} disabled={!text.trim()} aria-label="추가"><Svg d={I.enter} /></button>
          </div>
          {text.trim() !== "" && <div className="hint"><kbd>Enter</kbd> 바로 추가 <kbd>Shift</kbd>+<kbd>Enter</kbd> 상세 설정</div>}
        </div>

        <div className="list">
          {open.map(card)}
          {finished.length > 0 && <div className="sect">완료<em>{finished.length}</em></div>}
          {finished.map(card)}
        </div>
        {all.length === 0 && <div className="empty">할일이 없어요</div>}
      </main>

      {dialog && (
        <Dialog
          key={dialog.id ?? "new"}
          initial={dialog}
          categories={view.categories}
          groups={view.groupChoices}
          onClose={() => setDialog(null)}
          onSave={saveDraft}
          onDelete={() => {
            if (!dialog.id || !confirm("이 할일을 삭제할까요?")) return;
            const id = dialog.id;
            setDialog(null);
            void act({ type: "delete", taskId: id });
          }}
          onSkip={() => {
            if (!dialog.id || !dialog.occDate) return;
            const id = dialog.id, occ = dialog.occDate;
            setDialog(null);
            void act({ type: "skip", taskId: id, occDate: occ });
          }}
        />
      )}
      {toast && <div className="toast">{toast}</div>}
    </>
  );
}
