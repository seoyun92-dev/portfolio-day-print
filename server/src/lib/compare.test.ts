import { describe, expect, it } from "vitest";
import { CARD_GAP_V, CARD_TOP_OFF, LABEL_GAP, layoutCompare, type LCell } from "./compare";

const cell = (lane: "PLAN" | "DONE", start: number, end: number | null, h: number): LCell => ({
  lane, start, end: Math.max(end ?? start + 10, start + 1), hasEnd: end != null, h,
});

describe("계획·실행 나란히 보기 높이", () => {
  it("수면처럼 긴 블록은 정시 숫자 사이를 좁게 유지한다", () => {
    const cells = [cell("DONE", 0, 600, 56), cell("PLAN", 60, 480, 56)].sort((a, b) => a.start - b.start);
    const l = layoutCompare(cells, 100);
    const y = Object.fromEntries(l.hours.map((h) => [h.h, h.y]));
    expect(Object.keys(y).map(Number)).toEqual([0, 1, 8, 10]); // 카드가 닿는 정시만
    expect(y[1] - y[0]).toBeLessThan(30);
    expect(y[8] - y[1]).toBeLessThan(30);
    expect(y[10] - y[8]).toBeLessThan(30);
  });

  it("같은 쪽 카드가 겹치지 않고 끝 점·시작 점이 떨어진다", () => {
    const cells = [
      cell("PLAN", 540, 590, 104), cell("PLAN", 590, 600, 104), cell("PLAN", 600, 650, 104),
      cell("DONE", 0, 20, 56), cell("DONE", 20, 40, 56), cell("DONE", 40, 210, 56),
    ].sort((a, b) => a.start - b.start || a.end - b.end);
    const l = layoutCompare(cells, 50);
    for (const lane of ["PLAN", "DONE"] as const) {
      const mine = cells.map((c, i) => ({ c, p: l.cells[i] })).filter((x) => x.c.lane === lane);
      for (let k = 1; k < mine.length; k++) {
        expect(mine[k].p.cy - mine[k - 1].p.cy).toBeGreaterThanOrEqual(mine[k - 1].c.h + CARD_GAP_V - 0.51);
        if (mine[k - 1].c.hasEnd && mine[k - 1].c.end <= mine[k].c.start) expect(mine[k].p.cy - mine[k - 1].p.ye).toBeGreaterThanOrEqual(LABEL_GAP - 0.51);
      }
    }
    expect(l.cells[0].cy).toBeCloseTo(50);
    expect(l.height).toBeGreaterThan(0);
  });

  it("시작 시각이 똑같은 같은 쪽 카드가 있어도 끝난다", () => {
    const cells = [cell("PLAN", 600, 660, 104), cell("PLAN", 600, 630, 56)];
    const l = layoutCompare(cells, 21);
    expect(l.height).toBeLessThan(2000);
  });

  it("실제 하루 데이터도 과하게 길어지지 않는다", () => {
    const plan = [[540, 590], [590, 600], [600, 650], [650, 660], [660, 690], [780, 800], [800, 840], [840, 860], [870, 900]].map(([a, b]) => cell("PLAN", a, b, 104));
    const planCat = [[450, 480], [480, 500], [500, 520], [520, 540], [690, 780], [860, 870]].map(([a, b]) => cell("PLAN", a, b, 56));
    const done = [[0, 20], [20, 40], [40, 210], [210, 670], [670, 690], [690, 780], [780, 800]].map(([a, b]) => cell("DONE", a, b, 56));
    const cells = [...plan, ...planCat, ...done].sort((a, b) => a.start - b.start || a.end - b.end);
    const l = layoutCompare(cells, CARD_TOP_OFF);
    expect(l.height).toBeLessThan(1800);
    expect(l.height).toBeGreaterThan(1200);
  });
});
