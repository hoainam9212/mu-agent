"""Câu thông báo bên máy chủ phải giống hệt câu đã duyệt trong app (NotificationCopy.kt)."""

import re
from pathlib import Path
from zoneinfo import ZoneInfo

from vaohang import copy

KOTLIN = Path(__file__).parents[2] / "android/core/src/main/kotlin/vn/vaohang/core/NotificationCopy.kt"
JP = ZoneInfo("Asia/Tokyo")


def kotlin_sentences() -> set[str]:
    source = KOTLIN.read_text(encoding="utf-8")
    source = source[source.index("object NotificationCopy"):]
    last_night = '${if (deferred) "Đêm qua " else ""}'
    assert source.count(last_night) == 1
    source = source.replace(last_night, "{}")
    found = {re.sub(r"\$\{[^}]*\}|\$\w+", "{}", s) for s in re.findall(r'"([^"\n]*)"', source)}
    return found - {"D", "%02d:%02d"} | {"Đêm qua "}


def python_sentences() -> set[str]:
    out = set()
    for name, value in vars(copy).items():
        if name.isupper():
            out |= set(value) if isinstance(value, tuple) else {value}
    return {re.sub(r"\{\w+\}", "{}", s) for s in out}


def test_same_sentences_on_both_sides():
    assert len(kotlin_sentences()) >= 17
    assert python_sentences() == kotlin_sentences()


def lights(result, inside):
    return {"kind": "cave_lights_on", "result": result, "you_inside": inside, "score": "Roma 2-0 MU"}


def test_right_sentence_for_each_case():
    def show(data, deferred=False):
        return copy.render(data, deferred, JP)

    assert show(lights("L", "0")) == ("Muốn vào hang không?", "Roma 2-0 MU. Lửa nhóm rồi, vào thôi anh em!")
    assert show(lights("L", "0"), True)[1] == "Đêm qua Roma 2-0 MU. Lửa nhóm rồi, vào thôi anh em!"
    assert show(lights("D", "0"))[0] == "Hoà… vẫn chưa ra được hang"
    assert show(lights("L", "1"))[0] == "🔥 Lửa nhóm rồi, anh em ơi"
    assert show(lights("D", "1"))[0] == "🔥 Hoà rồi, nhóm lửa lại thôi"
    assert show(lights("D", "1"), True)[0] == "Anh em vẫn giữ lửa cho bạn"
    won = {"kind": "cave_exit", "score": "MU 2-1 Roma"}
    assert show(won)[1] == "MU 2-1 Roma. MU thắng rồi, ra ngoài ăn mừng thôi anh em!"
    assert show(won, True)[1] == "Đêm qua MU 2-1 Roma. MU thắng, anh em ra khỏi hang rồi!"
    assert show({"kind": "match_reminder", "opponent": "Roma", "kickoff": "2026-11-03T20:00:00Z"}) == (
        "Đêm nay MU đá với Roma 🌙", "05:00 bóng lăn. Thức xem không bạn?")
    assert show({"kind": "la"}) is None


def test_braces_in_names_are_plain_text():
    data = {"kind": "cave_pat", "from_name": "{score}", "text": "Zô {0}"}
    assert copy.render(data, False, JP) == ("{score} nâng cốc với bạn 🍺", "Zô {0}")
