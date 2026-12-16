"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import type { MonthBar, MonthView } from "@/lib/month";
import type { TodayView } from "@/lib/today";
import { useShell } from "./AppShell";
import { draftOf } from "./Dialog";
import { Header } from "./Header";
import { I, localDate, NO_CATEGORY, QuadHeart, shiftMonth, Svg, tzOffset } from "./ui";

// ② 캘린더(월 보기): 일요일 시작 격자. 그날 할일은 +n 없이 전부 보여 주고, 주 높이는 그 주에서 가장 많은 날에 맞춰 늘어남

const LANE_TOP = 26;
const LANE_H = 17;
const WEEK_MIN = 108;
const WEEKDAYS = ["일", "월", "화", "수", "목", "금", "토"];
const VIEW_TABS = ["년", "월", "주", "3일", "일"];

export default function CalendarScreen() {
  const { view, date, setDate, edit, rev, notify } = useShell();
  const router = useRouter();
  const [data, setData] = useState<MonthView | null>(null);
  const [picking, setPicking] = useState(false);
  const month = date.slice(0, 7);

  useEffect(() => {
    let alive = true;
    const real = localDate();
    (async () => {
      try {
        const res = await fetch(`/api/web/month?date=${date}&real=${real}&tz=${tzOffset()}`, { cache: "no-store" });
        if (res.ok && alive) setData(await res.json());
      } catch {
        // 연결이 끊겨도 보던 달은 그대로 둠
      }
    })();
    return () => { alive = false; };
    // 날짜는 달이 바뀔 때, 데이터는 새로 받을 때마다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [month, rev]);

  const realToday = view.realToday;
  const shown = data && data.month === month ? data : null;

  // 막대를 누르면 수정 창: 그 막대가 시작하는 날의 오늘 화면 데이터에서 같은 할일을 찾아 채움
  const openBar = async (bar: MonthBar) => {
    try {
      const res = await fetch(`/api/web/today?date=${bar.start}&real=${localDate()}&tz=${tzOffset()}`, { cache: "no-store" });
      const v: TodayView = await res.json();
      const item = [...v.open, ...v.finished].find((i) => i.taskId === bar.taskId && (bar.occDate == null || i.occDate === bar.occDate)) ??
        [...v.open, ...v.finished].find((i) => i.taskId === bar.taskId);
      if (item) edit(draftOf(item, bar.start));
      else notify("이 할일은 여기서 열 수 없어요");
    } catch {
      notify("서버에 연결하지 못했어요");
    }
  };

  // 날짜는 한 번 누르면 고르기만, 고른 날을 다시 누르면 오늘 탭(그날 타임라인)으로
  const tapDay = (d: string) => {
    if (d === date) router.push("/");
    else setDate(d);
  };

  const tabs = (
    <>
      {VIEW_TABS.map((t) => (
        <button type="button" key={t} className={t === "월" ? "on" : "soon"} disabled={t !== "월"} title={t === "월" ? undefined : "준비 중"}>{t}</button>
      ))}
    </>
  );

  const [yy, mm, dd] = date.split("-");
  const after = (
    <>
      <div className="prow">
        <button type="button" className="nb" onClick={() => setDate(shiftMonth(date, -1))} aria-label="이전 달" title="이전 달"><Svg className="ic" d={I.left} /></button>
        {picking ? (
          <input
            className="pm"
            type="month"
            autoFocus
            value={month}
            onChange={(e) => { if (e.target.value) { setDate(shiftMonth(`${e.target.value}-${dd}`, 0)); setPicking(false); } }}
            onBlur={() => setPicking(false)}
          />
        ) : (
          <button type="button" className="pn" onClick={() => setPicking(true)}>{yy}년 {Number(mm)}월 ▾</button>
        )}
        <button type="button" className="nb" onClick={() => setDate(shiftMonth(date, 1))} aria-label="다음 달" title="다음 달"><Svg className="ic" d={I.right} /></button>
        {(month !== realToday.slice(0, 7) || date !== realToday) && <button type="button" className="rst" onClick={() => setDate(realToday)}>이번 달</button>}
      </div>
      <div className="mcal-h">
        <div className="mwd">{WEEKDAYS.map((w, i) => <span key={w} className={i === 0 ? "su" : i === 6 ? "sa" : ""}>{w}</span>)}</div>
      </div>
    </>
  );

  return (
    <>
      <Header tabs={tabs} percent={shown?.percent ?? 0} placeholder={`${Number(mm)}월 ${Number(dd)}일 할일 적기`} after={after} />
      <div className="mcal">
        {shown?.weeks.map((w) => (
          <div className="mweek" key={w.start} style={{ height: Math.max(WEEK_MIN, LANE_TOP + LANE_H * w.lanes + 6) }}>
            {w.days.map((d, i) => {
              const inMonth = d.date.slice(0, 7) === month;
              const cls = `mcell${i === 0 ? " su" : i === 6 ? " sa" : ""}${inMonth ? "" : " out"}${inMonth && d.date === date ? " sel" : ""}${d.date === realToday && d.date !== date ? " today" : ""}`;
              return (
                <div className={cls} key={d.date} onClick={() => tapDay(d.date)}>
                  <div className="mdn"><b>{Number(d.date.slice(8))}</b><QuadHeart colors={d.colors} size={11} /></div>
                </div>
              );
            })}
            {w.bars.map((b) => (
              <span
                key={b.key}
                className={`mev k${b.kind}${b.cutL ? " cut-l" : ""}${b.cutR ? " cut-r" : ""}${b.outside ? " out" : b.done ? " done" : b.past ? " past" : ""}`}
                style={{ "--c": b.color ?? NO_CATEGORY, left: `calc(${b.col}/7*100% + 2px)`, width: `calc(${b.span}/7*100% - 4px)`, top: LANE_TOP + LANE_H * b.lane } as React.CSSProperties}
                data-tip={b.tip}
                onClick={() => void openBar(b)}
              >
                <span className="t">{b.title}</span>
              </span>
            ))}
          </div>
        ))}
      </div>
    </>
  );
}
