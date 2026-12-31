"""Web Push: ai nhận, nhận ngay hay để sáng.

iOS bắt mọi Web Push phải hiện ngay, nên máy chủ quyết thay phần "thức/ngủ" của app Android:
"Báo luôn" tương ứng đang thức, "Để sáng báo" tương ứng đang ngủ (xem `DeliveryRules` trong PushMessage.kt).
"""

from __future__ import annotations

import json
import logging
import re
from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo

from sqlalchemy import delete, select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session, sessionmaker

from .. import copy
from ..clock import Clock
from ..models import (
    Cave,
    GroupMember,
    Membership,
    ScheduledPush,
    User,
    WebPushSettings,
    WebPushSubscription,
)
from ..webpush import WebPushSender

log = logging.getLogger(__name__)

NOW, MORNING = "now", "morning"
DEFAULT_MODE, DEFAULT_MORNING, DEFAULT_TIMEZONE = MORNING, "07:00", "Asia/Ho_Chi_Minh"
MAX_DEVICES = 5
MAX_LATE = timedelta(hours=6)  # "Đêm qua…" mà tới buổi chiều thì lạc lõng
NIGHT_BEFORE_HOUR = 6  # nhắc trận bóng lăn 00:00–05:59, như ReminderRule của app
EVENING = "22:00"  # người chọn "Để sáng báo": sau giờ này không báo cả tin ban ngày
TTL_LONG, TTL_SHORT = 6 * 3600, 30 * 60
DEFERRABLE = ("cave_lights_on", "cave_exit")


def parse_timezone(name: str) -> ZoneInfo | None:
    if not re.fullmatch(r"[A-Za-z0-9_+\-]+(/[A-Za-z0-9_+\-]+)*", name) or len(name) > 64:
        return None
    try:
        return ZoneInfo(name)
    except Exception:  # không có vùng này, hoặc tên trỏ vào thư mục
        return None


def valid_time(text: str) -> bool:
    return re.fullmatch(r"([01][0-9]|2[0-3]):[0-5][0-9]", text) is not None


def next_morning(after: datetime, hhmm: str, tz: ZoneInfo) -> datetime:
    """Lần kế tiếp của giờ sáng (giờ địa phương), tính từ `after`; vào và ra đều là UTC không tzinfo."""
    local = after.replace(tzinfo=timezone.utc).astimezone(tz)
    hour, minute = map(int, hhmm.split(":"))
    for days in (0, 1):
        at = datetime(local.year, local.month, local.day, hour, minute, tzinfo=tz) + timedelta(days=days)
        due = at.astimezone(timezone.utc).replace(tzinfo=None)
        if due > after:
            return due
    return due


class WebPushService:
    """Vừa là một kênh gửi (`Notifier`), vừa giữ đăng ký, lựa chọn và tin hẹn sáng."""

    def __init__(self, clock: Clock, sessions: sessionmaker, sender: WebPushSender | None):
        self.clock = clock
        self.sessions = sessions
        self.sender = sender

    @property
    def enabled(self) -> bool:
        return self.sender is not None

    # ---- Đăng ký và lựa chọn ------------------------------------------------------------------

    def settings_for(self, db: Session, user_id: int) -> WebPushSettings:
        return db.get(WebPushSettings, user_id) or WebPushSettings(
            user_id=user_id, mode=DEFAULT_MODE, morning_time=DEFAULT_MORNING, timezone=DEFAULT_TIMEZONE
        )

    def save_settings(self, db: Session, user_id: int, *, mode: str | None = None, morning_time: str | None = None,
                      tz_name: str | None = None) -> WebPushSettings:
        row = self.settings_for(db, user_id)
        row.mode = mode or row.mode
        row.morning_time = morning_time or row.morning_time
        row.timezone = tz_name or row.timezone
        db.add(row)
        # Tin đang hẹn dời theo giờ sáng mới; giờ mới đã qua thì gửi ở lượt tick kế tiếp.
        tz = parse_timezone(row.timezone)
        for pending in db.scalars(select(ScheduledPush).where(ScheduledPush.user_id == user_id)):
            due = next_morning(pending.created_at, row.morning_time, tz)
            if due != pending.due_at:
                pending.due_at = max(due, self.clock.now())
        db.commit()
        return row

    def subscribe(self, db: Session, user_id: int, endpoint: str, p256dh: str, auth: str) -> None:
        for attempt in (1, 2):
            row = db.scalar(select(WebPushSubscription).where(WebPushSubscription.endpoint == endpoint))
            if row is None:
                row = WebPushSubscription(endpoint=endpoint, created_at=self.clock.now())
                db.add(row)
            # Cùng một máy đăng ký lại: thuộc về tài khoản mới nhất trên máy đó.
            row.user_id, row.p256dh, row.auth = user_id, p256dh, auth
            try:
                db.commit()
                break
            except IntegrityError:  # hai lần bấm cùng lúc: lần sau thấy dòng của lần trước
                db.rollback()
                if attempt == 2:
                    raise
        newest_first = select(WebPushSubscription).where(WebPushSubscription.user_id == user_id).order_by(
            WebPushSubscription.id.desc())
        for old in [r for r in db.scalars(newest_first) if r.id != row.id][MAX_DEVICES - 1:]:
            db.delete(old)
        db.commit()

    def unsubscribe(self, db: Session, user_id: int, endpoint: str) -> None:
        db.execute(delete(WebPushSubscription).where(
            WebPushSubscription.endpoint == endpoint, WebPushSubscription.user_id == user_id))
        db.commit()

    def instant_user_ids(self, db: Session) -> set[int]:
        """Người chọn "Báo luôn" và có máy nhận được."""
        if not self.enabled:
            return set()
        return set(db.scalars(
            select(WebPushSettings.user_id)
            .join(WebPushSubscription, WebPushSubscription.user_id == WebPushSettings.user_id)
            .where(WebPushSettings.mode == NOW)
        ))

    # ---- Gửi ------------------------------------------------------------------------------------

    def send(self, user: User, data: dict) -> None:
        if not self.enabled:
            return
        with self.sessions() as db:
            if db.scalar(select(WebPushSubscription.id).where(WebPushSubscription.user_id == user.id).limit(1)) is None:
                return
            prefs = self.settings_for(db, user.id)
            tz = parse_timezone(prefs.timezone)
            kind = data["kind"]
            if prefs.mode == MORNING:
                if kind in DEFERRABLE:
                    self._schedule(db, user.id, data, next_morning(self.clock.now(), prefs.morning_time, tz))
                # Có người xin vào hội: ban ngày thì báo, đêm thì thôi (mở app là thấy).
                if kind != "join_request" or not self._daytime(prefs.morning_time, tz):
                    return
            if kind == "match_reminder" and copy.utc(data["kickoff"]).astimezone(tz).hour >= NIGHT_BEFORE_HOUR:
                return
            self._deliver(db, user.id, data, deferred=False, tz=tz)

    def _daytime(self, morning_time: str, tz: ZoneInfo) -> bool:
        local = self.clock.now().replace(tzinfo=timezone.utc).astimezone(tz)
        return morning_time <= f"{local:%H:%M}" < EVENING

    def _schedule(self, db: Session, user_id: int, data: dict, due: datetime) -> None:
        cave_id = int(data["cave_id"])
        db.execute(delete(ScheduledPush).where(
            ScheduledPush.user_id == user_id, ScheduledPush.cave_id == cave_id, ScheduledPush.kind == data["kind"]))
        db.add(ScheduledPush(user_id=user_id, cave_id=cave_id, kind=data["kind"], due_at=due,
                             created_at=self.clock.now(), payload=json.dumps(data, ensure_ascii=False)))
        db.commit()

    def flush_due(self) -> int:
        """Gửi các tin hẹn đã tới giờ. Xoá dòng trước rồi mới gửi, nên không bao giờ gửi trùng."""
        if not self.enabled:
            return 0
        sent = 0
        now = self.clock.now()
        with self.sessions() as db:
            due = list(db.scalars(select(ScheduledPush).where(ScheduledPush.due_at <= now).order_by(ScheduledPush.due_at)))
            for row in due:
                try:
                    claimed = db.execute(delete(ScheduledPush).where(
                        ScheduledPush.id == row.id, ScheduledPush.due_at == row.due_at
                    ).execution_options(synchronize_session=False)).rowcount
                    db.commit()
                    data = json.loads(row.payload)
                    if claimed != 1 or now - row.due_at > MAX_LATE or self._stale(db, row, data):
                        continue
                    tz = parse_timezone(self.settings_for(db, row.user_id).timezone)
                    self._deliver(db, row.user_id, data, deferred=True, tz=tz)
                    sent += 1
                except Exception as e:  # một tin hỏng không chặn các tin sau
                    db.rollback()
                    log.error("scheduled push failed for user=%s: %s", row.user_id, type(e).__name__)
        return sent

    def _stale(self, db: Session, row: ScheduledPush, data: dict) -> bool:
        """Sáng ra tình hình đã khác: đã rời hội, hội bị xoá, hang đóng, hoặc người được mời đã tự vào hang."""
        cave = db.get(Cave, row.cave_id)
        if cave is None:
            return True
        member = db.scalar(select(GroupMember.id).where(
            GroupMember.group_id == cave.group_id, GroupMember.user_id == row.user_id,
            GroupMember.status == "approved"))
        if member is None:
            return True
        if row.kind != "cave_lights_on":
            return False
        if cave.status != "OPEN":
            return True
        inside = db.scalar(select(Membership.id).where(
            Membership.cave_id == cave.id, Membership.user_id == row.user_id, Membership.left_at.is_(None)).limit(1))
        return data["you_inside"] != "1" and inside is not None

    def _deliver(self, db: Session, user_id: int, data: dict, deferred: bool, tz: ZoneInfo) -> None:
        text = copy.render(data, deferred, tz)
        if text is None:
            return
        kind, cave_id = data["kind"], data.get("cave_id")
        message = {"title": text[0], "body": text[1], "url": "/"}
        if kind == "cave_exit":
            message["url"] = "/#celebrate"
        elif cave_id:
            message["url"] = f"/#cave={cave_id}&source={'invite' if kind == 'cave_invite' else 'notification'}"
        if kind in DEFERRABLE:
            message["tag"] = f"cave-{cave_id}"  # tin mới của hang thay tin cũ
        if kind == "join_request":
            message["tag"] = f"join-{data['group_id']}"
        ttl = TTL_LONG if kind in (*DEFERRABLE, "join_request") else TTL_SHORT
        gone = []
        for sub in list(db.scalars(select(WebPushSubscription).where(WebPushSubscription.user_id == user_id))):
            if self.sender.send(sub.endpoint, sub.p256dh, sub.auth, message, ttl) == "gone":
                gone.append(sub.id)
        if gone:
            db.execute(delete(WebPushSubscription).where(WebPushSubscription.id.in_(gone)))
            db.commit()
            log.info("web push: xoá %s đăng ký hết hạn của user=%s", len(gone), user_id)
