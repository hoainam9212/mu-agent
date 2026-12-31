"""Lời thông báo cho Web Push (iOS bắt máy chủ soạn sẵn tiêu đề và nội dung).

Chép đúng câu đã duyệt trong `android/core/.../NotificationCopy.kt`; `tests/test_copy.py` so hai bên.
Đổi câu thì đổi cả hai chỗ, và phải được chủ dự án duyệt.
"""

from __future__ import annotations

from datetime import datetime, timezone
from zoneinfo import ZoneInfo

KEEP_FIRE = ("Anh em vẫn giữ lửa cho bạn", "Đêm qua {score}. Anh em vẫn ngồi đây, chờ MU gỡ lại.")
DRAW_INSIDE = ("🔥 Hoà rồi, nhóm lửa lại thôi", "{score}. Chưa ra được hang thì Zô thêm cốc nữa.")
LOSS_INSIDE = ("🔥 Lửa nhóm rồi, anh em ơi", "{score}. Ngồi xuống đây, Zô một cốc cho đỡ cay.")
DRAW_OUTSIDE = "Hoà… vẫn chưa ra được hang"
LOSS_OUTSIDE = "Muốn vào hang không?"
LAST_NIGHT = "Đêm qua "
OUTSIDE_BODY = "{last_night}{score}. Lửa nhóm rồi, vào thôi anh em!"
EXIT_LATER = ("RA KHỎI HANG! 🎉", "Đêm qua {score}. MU thắng, anh em ra khỏi hang rồi!")
EXIT_NOW = ("RA KHỎI HANG! 🎉", "{score}. MU thắng rồi, ra ngoài ăn mừng thôi anh em!")
INVITE = ("{from_name} gọi: vào hang Zô cái!", "Anh em ngồi đủ cả rồi, thiếu mỗi bạn thôi.")
JOIN_REQUEST = ("{from_name} xin vào hội 🙋", "{group_name}: vào duyệt cho anh em nhé.")
PAT_TITLE = "{from_name} nâng cốc với bạn 🍺"
REMINDER = ("Đêm nay MU đá với {opponent} 🌙", "{hhmm} bóng lăn. Thức xem không bạn?")


def _fill(pair: tuple[str, str], **values) -> tuple[str, str]:
    return pair[0].format(**values), pair[1].format(**values)


def utc(text: str) -> datetime:
    """'2026-11-03T20:00:00Z' → UTC có tzinfo."""
    return datetime.fromisoformat(text.removesuffix("Z")).replace(tzinfo=timezone.utc)


def render(data: dict, deferred: bool, tz: ZoneInfo) -> tuple[str, str] | None:
    """(tiêu đề, nội dung) của một tin; None nếu không biết loại tin."""
    kind = data.get("kind")
    if kind == "cave_lights_on":
        draw, score = data["result"] == "D", data["score"]
        if data["you_inside"] == "1":
            return _fill(KEEP_FIRE if deferred else DRAW_INSIDE if draw else LOSS_INSIDE, score=score)
        body = OUTSIDE_BODY.format(last_night=LAST_NIGHT if deferred else "", score=score)
        return DRAW_OUTSIDE if draw else LOSS_OUTSIDE, body
    if kind == "cave_exit":
        return _fill(EXIT_LATER if deferred else EXIT_NOW, score=data["score"])
    if kind == "cave_invite":
        return _fill(INVITE, from_name=data["from_name"])
    if kind == "join_request":
        return _fill(JOIN_REQUEST, from_name=data["from_name"], group_name=data["group_name"])
    if kind == "cave_pat":
        return PAT_TITLE.format(from_name=data["from_name"]), data["text"]
    if kind == "match_reminder":
        return _fill(REMINDER, opponent=data["opponent"], hhmm=f"{utc(data['kickoff']).astimezone(tz):%H:%M}")
    return None
