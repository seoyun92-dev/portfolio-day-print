"use client";

import { useState } from "react";
import type { CatBlockView } from "@/lib/today";
import { I, Mark, NO_CATEGORY, Svg, toClock } from "./ui";

// 카테고리만으로 칠한 블록을 눌렀을 때: 제목 적기, 삭제 (폰 CatBlockSheet 와 같음). 시간은 타임테이블에서 칠해서 고침

export function CatBlockDialog({ block, onClose, onSave, onDelete }: {
  block: CatBlockView;
  onClose: () => void;
  onSave: (title: string) => void;
  onDelete: () => void;
}) {
  const [title, setTitle] = useState(block.title);
  const color = block.color ?? NO_CATEGORY;
  const submit = () => onSave(title.trim());
  return (
    <>
      <div className="dim" onClick={onClose} />
      <div
        className="dlg"
        role="dialog"
        aria-label="카테고리 블록"
        style={{ "--c": color } as React.CSSProperties}
        onKeyDown={(e) => { if (e.key === "Escape") onClose(); }}
      >
        <div className="dh">
          <button type="button" className="x" onClick={onClose} aria-label="닫기"><Svg d={I.close} /></button>
          <b>{toClock(block.startMin)}–{toClock(block.endMin)}</b>
          <button type="button" className="okb" onClick={submit} aria-label="저장"><Svg d={I.check} /></button>
        </div>
        <div className="catrb"><Mark icon={block.icon} color={color} /><b>{block.categoryName ?? "카테고리 없음"}</b></div>
        <div className="dt">
          <input
            autoFocus
            value={title}
            placeholder="제목 (선택)"
            onChange={(e) => setTitle(e.target.value)}
            onKeyDown={(e) => { if (e.key === "Enter" && !e.nativeEvent.isComposing) submit(); }}
          />
        </div>
        <div className="catdel">
          <button type="button" className="ib" onClick={() => { if (confirm("이 블록을 삭제할까요?")) onDelete(); }} aria-label="삭제" title="삭제"><Svg className="ic" d={I.trash} /></button>
        </div>
      </div>
    </>
  );
}
