"use client";

import { useState } from "react";
import { useShell } from "./AppShell";
import { blankDraft } from "./Dialog";
import { DAYS, ddayText, I, QuadHeart, Svg, weekdayIndex } from "./ui";

// 고정 상단 공통부: 필터 아이콘 · 큰 날짜 · 이번 주 · D-day · 탭 줄 · 입력창. 탭 줄 안은 화면마다 다름(오늘: 그룹 탭, 캘린더: 보기 탭)

export function Header({ tabs, percent, placeholder, after }: {
  tabs: React.ReactNode;
  percent: number;
  placeholder: string;
  after?: React.ReactNode; // 입력창 아래(캘린더의 월 줄·요일 줄)
}) {
  const { view, date, setDate, tab, edit, quickAdd } = useShell();
  const [text, setText] = useState("");
  const realToday = view.realToday;
  const wi = weekdayIndex(date);
  const [yy, mm, dd] = date.split("-");

  const add = async () => {
    const title = text.trim();
    if (!title) return;
    setText("");
    await quickAdd(title, date, tab);
  };

  return (
    <div className="hdsticky">
      <header className="hd">
        <div className="topm">
          {/* 기간 필터: 이번 범위에서는 아이콘만 */}
          <span className="flt" title="기간 필터 (준비 중)"><svg width="19" height="19" viewBox="0 0 24 24" style={{ strokeWidth: 1.5 }}><path d={I.filter} /></svg></span>
        </div>
        <div className="pl">
          <div className="d">{Number(dd)}</div>
          <div className="w"><span>{yy}.{mm}</span><b>{DAYS[wi]}요일</b></div>
          <div className="wkx">
            {view.week.map((w, n) => {
              const selected = w.date === date;
              const cls = `${selected ? " t" : ""}${n === 6 ? " su" : n === 5 ? " sa" : ""}`;
              return (
                <button type="button" key={w.date} className={cls.trim()} onClick={() => setDate(w.date)} aria-label={`${w.date} 보기`}>
                  <span>{DAYS[n]}</span>
                  {selected ? <i className="tdy">{Number(w.date.slice(8))}</i>
                    : w.date === realToday ? <i className="tdy ring">{Number(w.date.slice(8))}</i>
                    : <i>{w.date < realToday ? <QuadHeart colors={w.colors} /> : null}</i>}
                </button>
              );
            })}
          </div>
        </div>
        {view.dday && <div className="ddl"><span className="dd2">{ddayText(view.dday.days)}</span><span className="ddn">{view.dday.title}</span></div>}
        <div className="tabs">
          {tabs}
          <s>{percent}%</s>
        </div>
      </header>
      <div className="inwrap">
        <div className="inl">
          <button type="button" className="plus" onClick={() => { edit(blankDraft(text.trim(), date, tab)); setText(""); }} aria-label="상세 설정으로 추가"><Svg className="ic" d={I.plus} /></button>
          <input
            value={text}
            placeholder={placeholder}
            onChange={(e) => setText(e.target.value)}
            onKeyDown={(e) => {
              if (e.key !== "Enter" || e.nativeEvent.isComposing) return;
              e.preventDefault();
              if (e.shiftKey) { edit(blankDraft(text.trim(), date, tab)); setText(""); } else void add();
            }}
          />
          <span className="hint"><kbd>Enter</kbd> 바로 추가 · <kbd>Shift</kbd>+<kbd>Enter</kbd> 상세</span>
        </div>
      </div>
      {after}
    </div>
  );
}
