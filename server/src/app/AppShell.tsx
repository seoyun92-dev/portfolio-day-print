"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { createContext, useCallback, useContext, useEffect, useRef, useState } from "react";
import type { TodayView } from "@/lib/today";
import { blankDraft, type Draft, Dialog } from "./Dialog";
import { Heart, I, localDate, p2, QuadHeart, Svg, tzOffset } from "./ui";

// 공통 틀: 로그인 확인 + 왼쪽 사이드바(메뉴 + 그룹·카테고리 서랍) + 본문 자리. 오늘·캘린더가 같은 데이터(view)와 날짜를 함께 씀

export type Action = Record<string, unknown>;

interface Shell {
  view: TodayView;
  date: string; // 보고 있는 날
  setDate: (d: string) => void;
  tab: string | null; // 그룹 탭
  setTab: (t: string | null) => void;
  rev: number; // 데이터를 새로 받을 때마다 올라감 (월 보기 등이 따라 새로 받음)
  act: (action: Action, optimistic?: (v: TodayView) => TodayView) => Promise<void>;
  reload: () => Promise<void>;
  edit: (d: Draft | null) => void;
  saveDraft: (d: Draft) => Promise<void>;
  quickAdd: (title: string, date: string, groupId: string | null) => Promise<void>;
  setView: React.Dispatch<React.SetStateAction<TodayView | null>>;
  notify: (message: string) => void;
}

const Ctx = createContext<Shell | null>(null);
export const useShell = () => {
  const v = useContext(Ctx);
  if (!v) throw new Error("AppShell 안에서만 써요");
  return v;
};

const NAV = [
  { href: "/", name: "오늘", icon: I.today },
  { href: "/calendar", name: "캘린더", icon: I.calendar },
  { href: "/someday", name: "언젠가", icon: I.someday },
  { href: "/search", name: "검색", icon: I.search },
  { href: "/stats", name: "통계", icon: I.stats },
];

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

function Sidebar({ view, syncedAt, offline, onLogout }: { view: TodayView; syncedAt: Date | null; offline: boolean; onLogout: () => void }) {
  const path = usePathname();
  return (
    <aside className="side">
      <div className="logo">
        {/* eslint-disable-next-line @next/next/no-img-element */}
        <img className="logo-ico" src="/dayprint-icon.svg" width={26} height={26} alt="" />
        DayPrint
      </div>
      <nav className="nav">
        {NAV.map((n) => (
          <Link key={n.href} href={n.href} className={(n.href === "/" ? path === "/" : path.startsWith(n.href)) ? "on" : ""}>
            <Svg className="ic" d={n.icon} /><span>{n.name}</span>
          </Link>
        ))}
      </nav>
      <div className="sep" />
      <div className="sh"><b>그룹 · 카테고리</b></div>
      <div className="tree">
        {view.drawer.map((g) => (
          <div key={g.id}>
            <div className="tn g">
              <QuadHeart colors={g.colors} />
              <span className="n">{g.name}</span>
              <span className="c">{g.count}</span>
            </div>
            {g.children.map((c) => (
              <div className="tn k" key={c.id}>
                <Heart colors={[c.color]} />
                <span className="n">{c.name}</span>
                <span className="c">{c.count}</span>
              </div>
            ))}
          </div>
        ))}
      </div>
      <div className="sfoot">
        <span className={`sy${offline ? " err" : ""}`} />
        {offline ? "연결 끊김" : syncedAt ? `동기화됨 ${p2(syncedAt.getHours())}:${p2(syncedAt.getMinutes())}` : ""}
        <button type="button" onClick={onLogout}>로그아웃</button>
      </div>
    </aside>
  );
}

export default function AppShell({ children }: { children: React.ReactNode }) {
  const [phase, setPhase] = useState<"loading" | "login" | "ready">("loading");
  const [view, setView] = useState<TodayView | null>(null);
  const [tab, setTab] = useState<string | null>(null);
  const [dialog, setDialog] = useState<Draft | null>(null);
  const [toast, setToast] = useState("");
  const [syncedAt, setSyncedAt] = useState<Date | null>(null);
  const [offline, setOffline] = useState(false);
  const [rev, setRev] = useState(0);
  const dateRef = useRef<string | null>(null); // 보고 있는 날 (null = 오늘)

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
      setRev((n) => n + 1);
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

  const setDate = useCallback((d: string) => {
    const next = d === localDate() ? null : d;
    dateRef.current = next;
    void load();
  }, [load]);

  const act = useCallback(async (action: Action, optimistic?: (v: TodayView) => TodayView) => {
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
  }, [load]);

  const saveDraft = useCallback(async (d: Draft) => {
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
        repeatUnit: d.repeatUnit, repeatDays: d.repeatDays, lunar: d.lunar, repeatUntil: d.repeatUntil, occMoveTo: d.moveTo,
      },
    });
  }, [act]);

  const quickAdd = useCallback((title: string, day: string, groupId: string | null) => saveDraft(blankDraft(title, day, groupId)), [saveDraft]);

  const logout = async () => {
    await fetch("/api/web/logout", { method: "POST" });
    setView(null);
    setPhase("login");
  };

  if (phase === "loading") return null;
  if (phase === "login") return <Login onDone={() => { setPhase("loading"); void load(); }} />;
  if (!view) return null;

  const shell: Shell = {
    view, date: view.date, setDate, tab, setTab, rev, act, reload: load, edit: setDialog, saveDraft, quickAdd, setView, notify: setToast,
  };

  return (
    <Ctx.Provider value={shell}>
      <div className="app">
        <Sidebar view={view} syncedAt={syncedAt} offline={offline} onLogout={logout} />
        <main className="main"><div className="col stk">{children}</div></main>
      </div>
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
    </Ctx.Provider>
  );
}
