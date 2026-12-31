"""API cho bản web: đăng ký nhận Web Push và chọn lúc báo."""

from __future__ import annotations

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field
from sqlalchemy.orm import Session

from ..models import User, WebPushSettings
from ..services.push_schedule import MORNING, NOW, parse_timezone, valid_time
from ..webpush import endpoint_allowed, keys_valid
from .routes import current_user, get_container, get_db

router = APIRouter(prefix="/v1/web-push")


def _json(row: WebPushSettings) -> dict:
    return {"mode": row.mode, "morning_time": row.morning_time, "timezone": row.timezone}


def _check_timezone(name: str | None) -> None:
    if name is not None and parse_timezone(name) is None:
        raise HTTPException(400, "bad_timezone")


@router.get("")
def status(user: User = Depends(current_user), db: Session = Depends(get_db), c=Depends(get_container)):
    push = c.web_push
    return {
        "enabled": push.enabled,
        "public_key": push.sender.public_key if push.enabled else None,
        **_json(push.settings_for(db, user.id)),
    }


class Keys(BaseModel):
    p256dh: str = Field(max_length=100)
    auth: str = Field(max_length=40)


class SubscribeIn(BaseModel):
    endpoint: str = Field(max_length=2000)
    keys: Keys
    timezone: str | None = None


@router.post("/subscribe")
def subscribe(body: SubscribeIn, user: User = Depends(current_user), db: Session = Depends(get_db),
              c=Depends(get_container)):
    if not c.web_push.enabled:
        raise HTTPException(409, "web_push_off")
    if not endpoint_allowed(body.endpoint):
        raise HTTPException(400, "bad_endpoint")
    if not keys_valid(body.keys.p256dh, body.keys.auth):
        raise HTTPException(400, "bad_keys")
    _check_timezone(body.timezone)
    c.web_push.subscribe(db, user.id, body.endpoint, body.keys.p256dh, body.keys.auth)
    c.web_push.save_settings(db, user.id, tz_name=body.timezone)
    return {"ok": True}


class UnsubscribeIn(BaseModel):
    endpoint: str = Field(max_length=2000)


@router.post("/unsubscribe")
def unsubscribe(body: UnsubscribeIn, user: User = Depends(current_user), db: Session = Depends(get_db),
                c=Depends(get_container)):
    c.web_push.unsubscribe(db, user.id, body.endpoint)
    return {"ok": True}


class SettingsIn(BaseModel):
    mode: str | None = None
    morning_time: str | None = None
    timezone: str | None = None


@router.put("/settings")
def settings(body: SettingsIn, user: User = Depends(current_user), db: Session = Depends(get_db),
             c=Depends(get_container)):
    if body.mode not in (None, NOW, MORNING):
        raise HTTPException(400, "bad_mode")
    if body.morning_time is not None and not valid_time(body.morning_time):
        raise HTTPException(400, "bad_time")
    _check_timezone(body.timezone)
    return _json(c.web_push.save_settings(db, user.id, mode=body.mode, morning_time=body.morning_time,
                                          tz_name=body.timezone))
