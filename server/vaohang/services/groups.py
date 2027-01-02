"""Hội anh em: tạo bằng mã mời, hai bên cùng đồng ý mới vào."""

from __future__ import annotations

import secrets

from sqlalchemy import delete, select
from sqlalchemy.orm import Session

from ..clock import Clock
from ..models import (
    Cave,
    Group,
    GroupMember,
    Invite,
    LightWindow,
    Membership,
    Pat,
    ScheduledPush,
    User,
)
from ..notifier import Notifier
from .cave import CaveError, approved_members, open_cave, record

MAX_MEMBERS = 10
_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"  # bỏ O/0, I/1 cho dễ đọc


def _new_code(db: Session) -> str:
    while True:
        code = "".join(secrets.choice(_ALPHABET) for _ in range(6))
        if db.scalar(select(Group).where(Group.invite_code == code)) is None:
            return code


def create_group(db: Session, clock: Clock, owner: User, name: str) -> Group:
    group = Group(name=name, invite_code=_new_code(db), owner_id=owner.id,
                  created_at=clock.now())
    db.add(group)
    db.flush()
    db.add(GroupMember(group_id=group.id, user_id=owner.id, status="approved", joined_at=clock.now()))
    record(db, clock, "group_created", owner.id, group_id=group.id)
    db.commit()
    return group


def request_join(db: Session, clock: Clock, user: User, code: str, notifier: Notifier) -> GroupMember:
    group = db.scalar(select(Group).where(Group.invite_code == code.strip().upper()))
    if group is None:
        raise CaveError("bad_code", 404)
    existing = db.scalar(select(GroupMember).where(GroupMember.group_id == group.id, GroupMember.user_id == user.id))
    if existing:
        return existing
    member = GroupMember(group_id=group.id, user_id=user.id, status="pending", joined_at=clock.now())
    db.add(member)
    db.commit()
    notifier.send(db.get(User, group.owner_id), {
        "kind": "join_request", "group_id": str(group.id), "group_name": group.name, "from_name": user.nickname})
    return member


def approve(db: Session, owner: User, group_id: int, user_id: int) -> None:
    group = db.get(Group, group_id)
    if group is None or group.owner_id != owner.id:
        raise CaveError("not_owner", 403)
    member = db.scalar(select(GroupMember).where(GroupMember.group_id == group_id, GroupMember.user_id == user_id))
    if member is None:
        raise CaveError("no_request", 404)
    if member.status != "approved":
        if len(approved_members(db, group_id)) >= MAX_MEMBERS:
            raise CaveError("group_full", 409)
        member.status = "approved"
        db.commit()


def reject(db: Session, owner: User, group_id: int, user_id: int) -> None:
    """Từ chối người đang chờ. Không dùng để mời người đã ở trong hội ra."""
    group = _lock(db, group_id)
    if group is None or group.owner_id != owner.id:
        raise CaveError("not_owner", 403)
    member = db.scalar(select(GroupMember).where(GroupMember.group_id == group_id, GroupMember.user_id == user_id))
    if member is None:
        return  # đã từ chối rồi, hoặc họ tự rút
    if member.status != "pending":
        raise CaveError("already_member", 409)
    db.delete(member)
    db.commit()


def _lock(db: Session, group_id: int) -> Group | None:
    """Đọc lại hội và giữ khoá tới khi commit: hai người cùng rời thì lần lượt từng người."""
    return db.scalar(
        select(Group).where(Group.id == group_id).with_for_update().execution_options(populate_existing=True))


def _next_owner(db: Session, group: Group) -> User | None:
    """Chủ hội rời thì ai lên thay: người đã duyệt vào sớm nhất."""
    return db.scalar(
        select(User)
        .join(GroupMember, GroupMember.user_id == User.id)
        .where(GroupMember.group_id == group.id, GroupMember.status == "approved", User.id != group.owner_id)
        .order_by(GroupMember.joined_at, GroupMember.id)
        .limit(1)
    )


def _delete_rows(db: Session, group: Group) -> None:
    """Xoá hội và mọi thứ thuộc riêng hội, con trước cha sau. Người gọi đã khoá hội và sẽ commit."""
    # Khoá cả hang và lượt lửa, để không ai kịp thêm câu Zô hay lời rủ giữa chừng.
    caves = list(db.scalars(select(Cave.id).where(Cave.group_id == group.id).with_for_update()))
    windows = list(db.scalars(select(LightWindow.id).where(LightWindow.cave_id.in_(caves)).with_for_update()))
    for model, condition in (
        (Pat, Pat.window_id.in_(windows)),
        (Invite, Invite.window_id.in_(windows)),
        (LightWindow, LightWindow.id.in_(windows)),
        (Membership, Membership.cave_id.in_(caves)),
        (ScheduledPush, ScheduledPush.cave_id.in_(caves)),
        (Cave, Cave.id.in_(caves)),
        (GroupMember, GroupMember.group_id == group.id),
        (Group, Group.id == group.id),
    ):
        db.execute(delete(model).where(condition).execution_options(synchronize_session=False))


def leave_group(db: Session, clock: Clock, user: User, group_id: int) -> None:
    group = _lock(db, group_id)
    member = db.scalar(select(GroupMember).where(GroupMember.group_id == group_id, GroupMember.user_id == user.id))
    if group is None or member is None:
        return
    if group.owner_id == user.id:
        heir = _next_owner(db, group)
        if heir is None:
            _delete_rows(db, group)
            db.commit()
            return
        group.owner_id = heir.id
    caves = select(Cave.id).where(Cave.group_id == group_id)
    for m in db.scalars(select(Membership).where(
        Membership.cave_id.in_(caves), Membership.user_id == user.id, Membership.left_at.is_(None)
    )):
        m.left_at, m.left_reason = clock.now(), "self"
    db.execute(delete(ScheduledPush).where(ScheduledPush.user_id == user.id, ScheduledPush.cave_id.in_(caves))
               .execution_options(synchronize_session=False))
    db.delete(member)
    db.commit()


def rename_group(db: Session, owner: User, group_id: int, name: str) -> Group:
    group = _lock(db, group_id)
    if group is None:
        raise CaveError("group_not_found", 404)
    if group.owner_id != owner.id:
        raise CaveError("not_owner", 403)
    group.name = name
    db.commit()
    return group


def delete_group(db: Session, owner: User, group_id: int) -> None:
    group = _lock(db, group_id)
    if group is None:
        return  # đã xoá rồi: bấm hai lần hoặc mạng gửi lại
    if group.owner_id != owner.id:
        raise CaveError("not_owner", 403)
    _delete_rows(db, group)
    db.commit()


def groups_for(db: Session, user: User) -> list[dict]:
    rows = db.execute(
        select(GroupMember, Group).join(Group, Group.id == GroupMember.group_id)
        .where(GroupMember.user_id == user.id).order_by(GroupMember.id)
    )
    result = []
    for row, group in rows.all():
        is_owner = group.owner_id == user.id
        item = {"id": group.id, "name": group.name, "status": row.status, "is_owner": is_owner}
        if row.status == "approved":
            cave = open_cave(db, group.id)
            item["members"] = [{"id": u.id, "nickname": u.nickname} for u in approved_members(db, group.id)]
            item["cave"] = {"id": cave.id, "status": cave.status} if cave else None
            if is_owner:
                item["invite_code"] = group.invite_code
                heir = _next_owner(db, group)
                item["next_owner"] = {"id": heir.id, "nickname": heir.nickname} if heir else None
                pending = db.scalars(select(GroupMember).where(
                    GroupMember.group_id == group.id, GroupMember.status == "pending"))
                item["pending"] = [{"id": p.user_id, "nickname": db.get(User, p.user_id).nickname} for p in pending]
        result.append(item)
    return result
