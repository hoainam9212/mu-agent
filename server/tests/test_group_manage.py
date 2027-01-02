"""Đổi tên, rời và xoá hội."""

import pytest
from sqlalchemy import func, select

from vaohang.models import (
    Cave,
    Fixture,
    Group,
    GroupMember,
    Invite,
    LightWindow,
    Membership,
    Pat,
    PatLine,
    ScheduledPush,
    User,
)

from .conftest import Api
from .test_cave_flow import cave_id, result
from .test_web_push import container, make_group, servers, tick, web_user  # noqa: F401 (fixture)


def groups(user):
    return user.get("/v1/groups").json()


def leave(user, group):
    r = user.delete(f"/v1/groups/{group['id']}/members/me")
    assert r.status_code == 200, r.text


def join(user, group):
    return user.post("/v1/groups/join", json={"invite_code": group["invite_code"]})


def count(container, model):
    with container.sessions() as db:
        return db.scalar(select(func.count()).select_from(model))


# ---- Rời hội -------------------------------------------------------------------------------------


def test_member_leaves_then_must_be_approved_again(client):
    a, b = Api(client, "A"), Api(client, "B")
    g = make_group(a, b)
    leave(b, g)
    leave(b, g)  # bấm hai lần
    assert groups(b) == []
    assert [m["nickname"] for m in groups(a)[0]["members"]] == ["A"]
    assert join(b, g).json()["status"] == "pending"
    assert groups(b)[0]["status"] == "pending"


def test_pending_member_withdraws(client):
    a, b = Api(client, "A"), Api(client, "B")
    g = make_group(a)
    join(b, g)
    leave(b, g)
    assert groups(b) == []
    assert groups(a)[0]["pending"] == []
    r = a.post(f"/v1/groups/{g['id']}/members/{b.id}/approve")
    assert (r.status_code, r.json()["detail"]) == (404, "no_request")


def test_owner_leaves_and_the_earliest_approved_member_takes_over(client, clock):
    a, waiting, b, c, late = (Api(client, n) for n in ("A", "Chờ", "B", "C", "D"))
    g = make_group(a)
    for u in (waiting, b, c):  # vào cùng một lúc: ai xin trước đứng trước
        join(u, g)
    clock.advance(minutes=1)
    join(late, g)
    for u in (late, c, b):
        a.post(f"/v1/groups/{g['id']}/members/{u.id}/approve")

    mine = groups(a)[0]
    assert mine["next_owner"] == {"id": b.id, "nickname": "B"}
    assert "next_owner" not in groups(b)[0]
    leave(a, g)
    assert groups(a) == []

    new = groups(b)[0]
    assert new["is_owner"] is True
    assert new["invite_code"] == g["invite_code"]
    assert [p["id"] for p in new["pending"]] == [waiting.id]
    assert new["next_owner"]["id"] == c.id
    assert groups(c)[0]["is_owner"] is False
    assert b.post(f"/v1/groups/{g['id']}/members/{waiting.id}/approve").status_code == 200
    assert a.post(f"/v1/groups/{g['id']}/members/{waiting.id}/approve").status_code == 403


@pytest.mark.parametrize("someone_waiting", [False, True])
def test_last_approved_member_leaving_deletes_the_group(client, container, someone_waiting):
    a, b = Api(client, "A"), Api(client, "B")
    g = make_group(a)
    if someone_waiting:
        join(b, g)
    assert groups(a)[0]["next_owner"] is None
    leave(a, g)
    assert groups(a) == groups(b) == []
    assert count(container, Group) == count(container, GroupMember) == 0
    assert join(b, g).json()["detail"] == "bad_code"


def test_leaving_goes_out_of_the_cave_and_drops_the_morning_message(client, clock, container, servers):
    a, b = web_user(client, "A", mode="morning"), web_user(client, "B", mode="morning")
    g = make_group(a, b)
    result(client, 0, 1)
    cid = cave_id(a)
    b.post(f"/v1/caves/{cid}/enter")
    sent = len(container.notifier.sent)
    leave(b, g)
    assert a.get(f"/v1/caves/{cid}").json()["inside"] == []
    assert b.get(f"/v1/caves/{cid}").status_code == 403
    clock.advance(hours=8)
    tick(client)
    assert servers.inbox(b.phone) == []
    assert len(servers.inbox(a.phone)) == 1
    assert len(container.notifier.sent) == sent  # rời lặng lẽ


def test_leaving_also_drops_a_scheduled_exit_message(client, clock, servers):
    a, b = web_user(client, "A", mode="morning"), web_user(client, "B", mode="morning")
    g = make_group(a, b)
    result(client, 0, 1)
    b.post(f"/v1/caves/{cave_id(a)}/enter")
    clock.advance(minutes=1)
    result(client, 2, 0)
    leave(b, g)
    clock.advance(hours=8)
    tick(client)
    assert servers.inbox(b.phone) == []


# ---- Xoá hội -------------------------------------------------------------------------------------


def test_only_the_owner_can_delete(client):
    a, b, waiting, stranger = (Api(client, n) for n in "ABCD")
    g = make_group(a, b)
    join(waiting, g)
    for u in (b, waiting, stranger):
        r = u.delete(f"/v1/groups/{g['id']}")
        assert (r.status_code, r.json()["detail"]) == (403, "not_owner")
    assert client.delete(f"/v1/groups/{g['id']}").status_code == 401
    assert len(groups(a)[0]["members"]) == 2


def test_delete_removes_everything_of_the_group_and_nothing_else(client, clock, container, servers):
    a, b, c = web_user(client, "A"), web_user(client, "B"), web_user(client, "C", mode="morning")
    g = make_group(a, b, c)
    other = make_group(b, a, c)
    fixture = result(client, 0, 1)
    caves = {x["id"]: x["cave"]["id"] for x in groups(a)}
    for cid in caves.values():
        for u in (a, b):
            u.post(f"/v1/caves/{cid}/enter")
        choice = a.get(f"/v1/caves/{cid}").json()["choices"][0]["id"]
        assert a.post(f"/v1/caves/{cid}/pats", json={"line_id": choice}).status_code == 200
        c.post("/v1/presence", json={"fixture_id": fixture, "state": "awake"})
        assert a.post(f"/v1/caves/{cid}/invite").json() == {"recipients": 1}
    group_rows = (Group, GroupMember, Cave, LightWindow, Membership, Pat, Invite, ScheduledPush)
    before = {m: count(container, m) for m in group_rows}
    shared = {m: count(container, m) for m in (User, Fixture, PatLine)}
    kept = b.get(f"/v1/caves/{caves[other['id']]}").json()
    sent, pushed = len(container.notifier.sent), len(servers.calls)

    assert a.delete(f"/v1/groups/{g['id']}").json() == {"ok": True}
    assert a.delete(f"/v1/groups/{g['id']}").json() == {"ok": True}  # bấm hai lần, mạng gửi lại

    assert {m: count(container, m) * 2 for m in group_rows} == before
    assert {m: count(container, m) for m in shared} == shared
    assert b.get(f"/v1/caves/{caves[other['id']]}").json() == kept
    r = b.get(f"/v1/caves/{caves[g['id']]}")
    assert (r.status_code, r.json()["detail"]) == (404, "cave_not_found")
    assert [x["id"] for x in groups(b)] == [other["id"]]
    assert (len(container.notifier.sent), len(servers.calls)) == (sent, pushed)  # không báo cho ai

    clock.advance(hours=8)
    tick(client)
    assert len(servers.inbox(c.phone)) == 1  # chỉ còn tin hẹn của hội kia
    result(client, 0, 2)
    result(client, 3, 0)


def test_delete_a_group_with_old_closed_caves(client, container):
    a = Api(client, "A")
    g = make_group(a)
    for goals in ((0, 1), (1, 0), (0, 1), (1, 0)):
        result(client, *goals)
    assert count(container, Cave) == 2
    assert a.delete(f"/v1/groups/{g['id']}").status_code == 200
    assert count(container, Cave) == count(container, LightWindow) == 0


# ---- Đổi tên -------------------------------------------------------------------------------------


def test_owner_renames(client):
    a, b = Api(client, "A"), Api(client, "B")
    g = make_group(a, b)
    before = groups(a)[0]
    r = a.patch(f"/v1/groups/{g['id']}", json={"name": "  Hội Tối Cổ Đất Mỏ 🔥  "})
    assert r.json() == {"id": g["id"], "name": "Hội Tối Cổ Đất Mỏ 🔥"}
    assert groups(a)[0] == {**before, "name": "Hội Tối Cổ Đất Mỏ 🔥"}
    assert groups(b)[0]["name"] == "Hội Tối Cổ Đất Mỏ 🔥"


def test_others_cannot_rename(client):
    a, b, stranger = Api(client, "A"), Api(client, "B"), Api(client, "C")
    g = make_group(a, b)
    for u in (b, stranger):
        r = u.patch(f"/v1/groups/{g['id']}", json={"name": "X"})
        assert (r.status_code, r.json()["detail"]) == (403, "not_owner")
    leave(a, g)
    assert a.patch(f"/v1/groups/{g['id']}", json={"name": "X"}).status_code == 403
    assert b.patch(f"/v1/groups/{g['id']}", json={"name": "X"}).status_code == 200
    assert b.patch("/v1/groups/999999", json={"name": "X"}).json()["detail"] == "group_not_found"


@pytest.mark.parametrize("name, ok", [
    ("", False), ("  \n\t ", False), ("ộ" * 60, True), ("ộ" * 61, False), (" " + "🔥" * 60 + " ", True), ("🔥" * 61, False),
], ids=["rỗng", "khoảng trắng", "60", "61", "60 emoji", "61 emoji"])
def test_name_limits(client, name, ok):
    a = Api(client, "A")
    g = make_group(a)
    assert a.patch(f"/v1/groups/{g['id']}", json={"name": name}).status_code == (200 if ok else 422)
    assert groups(a)[0]["name"] == (name.strip() if ok else "Hội")
    assert a.post("/v1/groups", json={"name": name}).status_code == (200 if ok else 422)


# ---- Có người xin vào, và rủ anh em ------------------------------------------------------------------


def test_owner_hears_about_a_join_request_once(client, container):
    a, b, c = Api(client, "A"), Api(client, "B"), Api(client, "C")
    g = make_group(a, c)
    container.notifier.sent.clear()
    join(b, g)
    join(b, g)  # gửi lại
    assert list(container.notifier.sent) == [
        (a.id, {"kind": "join_request", "group_id": str(g["id"]), "group_name": "Hội", "from_name": "B"})]


@pytest.mark.parametrize("mode, hour_utc, heard", [
    ("now", 18, True), ("morning", 18, False),  # 01:00 giờ VN
    ("morning", 23, False), ("morning", 0, True), ("morning", 14, True), ("morning", 15, False),  # 06, 07, 21, 22 giờ
])
def test_join_request_on_the_web_respects_the_night(client, clock, servers, mode, hour_utc, heard):
    a = web_user(client, "A", mode=mode)
    g = make_group(a)
    clock.set(clock.now().replace(hour=hour_utc))
    join(Api(client, "B"), g)
    assert servers.inbox(a.phone) == ([{
        "title": "B xin vào hội 🙋", "body": "Hội: vào duyệt cho anh em nhé.", "url": "/", "tag": f"join-{g['id']}",
    }] if heard else [])


def test_invite_reaching_nobody_can_be_sent_again(client):
    a, b = Api(client, "A"), Api(client, "B")
    make_group(a, b)
    fixture = result(client, 0, 1)
    cid = cave_id(a)
    a.post(f"/v1/caves/{cid}/enter")
    assert a.post(f"/v1/caves/{cid}/invite").json() == {"recipients": 0}
    b.post("/v1/presence", json={"fixture_id": fixture, "state": "awake"})
    assert a.post(f"/v1/caves/{cid}/invite").json() == {"recipients": 1}
    assert a.post(f"/v1/caves/{cid}/invite").json()["detail"] == "already_invited"


def test_owner_rejects_only_people_still_waiting(client):
    a, b, c, stranger = (Api(client, n) for n in "ABCD")
    g = make_group(a, c)
    join(b, g)
    path = f"/v1/groups/{g['id']}/members"
    for u in (b, c, stranger):
        assert u.delete(f"{path}/{b.id}").json()["detail"] == "not_owner"
    assert a.delete(f"{path}/{b.id}").json() == a.delete(f"{path}/{b.id}").json() == {"ok": True}
    assert groups(b) == [] and groups(a)[0]["pending"] == []
    for member in (c, a):
        r = a.delete(f"{path}/{member.id}")
        assert (r.status_code, r.json()["detail"]) == (409, "already_member")
    assert len(groups(a)[0]["members"]) == 2
    assert join(b, g).json()["status"] == "pending"


def test_score_is_shown_at_the_door_but_not_the_words(client):
    a, b = Api(client, "A"), Api(client, "A")  # trùng biệt danh
    make_group(a, b)
    result(client, 0, 1)
    cid = cave_id(a)
    a.post(f"/v1/caves/{cid}/enter")
    a.post(f"/v1/caves/{cid}/pats", json={"line_id": a.get(f"/v1/caves/{cid}").json()["choices"][0]["id"]})
    outside = b.get(f"/v1/caves/{cid}").json()
    assert outside["score"] and outside["pats"] == outside["choices"] == []
    assert a.get(f"/v1/caves/{cid}").json()["pats"][0]["from_id"] == a.id


def test_change_nickname(client):
    a = Api(client, "A")
    make_group(a)
    assert a.patch("/v1/me", json={"nickname": "  Van der Nam "}).status_code == 200
    assert groups(a)[0]["members"][0]["nickname"] == "Van der Nam"
    for bad in ("", "   ", "x" * 41):
        assert a.patch("/v1/me", json={"nickname": bad}).status_code == 422
    assert a.patch("/v1/me", json={"fcm_token": "moi"}).status_code == 200
    assert a.get("/v1/me").json()["nickname"] == "Van der Nam"
