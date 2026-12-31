"""Luật "nhân vật sống theo giờ thật" bên web (activity.js) phải ra đúng như bản Kotlin của app."""

import json
import shutil
import subprocess
from pathlib import Path

import pytest

SOURCE = Path(__file__).parents[1] / "vaohang/web/js/activity.js"

SCRIPT = """
import * as a from './activity.mjs';
const at = (y, mo, d, hour, minute = 0, second = 0) => ({ day: Date.UTC(y, mo - 1, d) / 864e5, hour, minute, second });
const plus = (m) => { const d = new Date(Date.UTC(2026, 11, 30) + m * 6e4);
  return { day: Math.floor(d / 864e5), hour: d.getUTCHours(), minute: d.getUTCMinutes(), second: 0 }; };
const range = (n) => [...Array(n).keys()].map((i) => i + 1);
const out = {};
// Số mẫu trong ActivityTest.goldenValues.
out.mix = [a.mix(1, 0, 0), a.mix(7, 994000, 3), a.mix(-11, 5, 100), a.mix(5000000000, 1, 1)];
out.crew = [...a.crew([1, 2, 3, 4, 5], at(2026, 12, 31, 15)).values()].join(' ');
out.reversed = [1, 2, 3, 4, 5].map((i) => a.crew([5, 4, 3, 2, 1], at(2026, 12, 31, 15)).get(i)).join(' ');
out.parts = [[5, 59], [6, 0], [7, 59], [8, 0], [11, 59], [12, 0], [13, 29], [13, 30], [17, 59], [18, 0], [22, 59], [23, 0], [0, 0]]
  .map(([hour, minute]) => a.dayPart({ hour, minute }));
out.light = [[0, 0], [5, 30], [6, 15], [7, 0], [12, 0], [17, 0], [17, 45], [18, 30]].map(([hour, minute]) => a.daylight({ hour, minute }));
// Đi qua nửa đêm không cắt lượt.
const ids = [11, 12, 13, 14, 15];
out.midnight = 0; out.owls = 0;
for (let d = 1; d < 400; d++) {
  const x = [...a.crew(ids, plus(d * 1440 - 1)).values()].join(), y = [...a.crew(ids, plus(d * 1440)).values()].join();
  if (x !== y) out.midnight++;
  if (/SIT|TABLET/.test(y)) out.owls++;
}
// Ban ngày không bao giờ cả hội làm y hệt nhau; hội dưới 4 người không ai thức khuya.
out.same = 0; out.smallOwls = 0;
for (let m = 0; m < 2880; m += 7) for (const n of [2, 3, 6, 10]) {
  const jobs = new Set(a.crew(range(n), plus(m)).values()), night = a.dayPart(plus(m)) === 'NIGHT';
  if (!night && jobs.size < 2) out.same++;
  if (night && n < 4 && jobs.size > 1) out.smallOwls++;
}
// Không chỗ nào đè nhau, đè đống than hay ra ngoài, với đủ ba dáng.
out.overlaps = 0;
const poses = ['lying', 'sitting', 'standing'];
const rect = (s, p) => { const b = a.box(p, s.width); return [s.x - b.w / 2, s.feetY - b.h, s.x + b.w / 2, s.feetY]; };
const hits = (p, q) => p[0] < q[2] - .01 && q[0] < p[2] - .01 && p[1] < q[3] - .01 && q[1] < p[3] - .01;
for (const half in { 181.5: 0, 184: 0, 190.5: 0 }) for (const n of range(10)) for (const base of [0, 100, 7777]) {
  const seats = a.restSeats(range(n).map((i) => i + base), Number(half));
  seats.forEach((s, i) => poses.forEach((p) => {
    const r = rect(s, p);
    if (hits(r, [-58, -23, 58, 33]) || r[0] < -half || r[2] > Number(half) || r[3] > 115) out.overlaps++;
    seats.slice(i + 1).forEach((t) => poses.forEach((q) => { if (hits(r, rect(t, q))) out.overlaps++; }));
  }));
}
out.empty = a.crew([], plus(0)).size;
console.log(JSON.stringify(out));
"""


@pytest.fixture(scope="module")
def js(tmp_path_factory):
    node = shutil.which("node")
    if node is None:
        pytest.skip("máy không có Node")
    folder = tmp_path_factory.mktemp("js")
    shutil.copy(SOURCE, folder / "activity.mjs")
    (folder / "run.mjs").write_text(SCRIPT, encoding="utf-8")
    run = subprocess.run([node, "run.mjs"], cwd=folder, capture_output=True, text=True, timeout=60)
    assert run.returncode == 0, run.stderr
    return json.loads(run.stdout)


def test_golden_values_from_kotlin(js):
    assert js["mix"] == [4062732995, 1463585723, 1748119657, 3686599959]
    assert js["crew"] == js["reversed"] == "TABLET TABLET EAT EAT SIT"


def test_day_parts_and_daylight(js):
    assert js["parts"] == ["NIGHT", "MORNING", "MORNING", "DAY", "DAY", "NOON", "NOON", "DAY", "DAY", "EVENING",
                           "EVENING", "NIGHT", "NIGHT"]
    assert js["light"] == [0, 0, 0.5, 1, 1, 1, 0.5, 0]


def test_crew_rules(js):
    assert js["midnight"] == 0 and js["owls"] > 0
    assert js["same"] == 0 and js["smallOwls"] == 0 and js["empty"] == 0


def test_nobody_overlaps(js):
    assert js["overlaps"] == 0
