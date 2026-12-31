"""Web Push: đăng ký, gửi, để sáng báo. Không gọi ra mạng: phiên HTTP là bản giả, tin được giải mã lại để xem."""

import base64
import json
import logging
from datetime import datetime, timedelta
from types import SimpleNamespace
from urllib.parse import quote

import http_ece
import pytest
import requests
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives.asymmetric.utils import encode_dss_signature
from fastapi.testclient import TestClient
from sqlalchemy import select

from vaohang.main import build_container, create_app
from vaohang.models import ScheduledPush, WebPushSubscription
from vaohang.notifier import OutboxNotifier
from vaohang.services.push_schedule import next_morning, parse_timezone
from vaohang.webpush import _no_redirect_session, endpoint_allowed

from .conftest import ADMIN, Api, make_settings
from .test_cave_flow import cave_id, result

SUBJECT = "https://example.com/vaohang"


def b64(raw: bytes) -> str:
    return base64.urlsafe_b64encode(raw).rstrip(b"=").decode()


def unb64(text: str) -> bytes:
    return base64.urlsafe_b64decode(text + "=" * (-len(text) % 4))


def new_vapid() -> str:
    key = ec.generate_private_key(ec.SECP256R1())
    return b64(key.private_numbers().private_value.to_bytes(32, "big"))


def raw_public(key) -> bytes:
    return key.public_key().public_bytes(serialization.Encoding.X962, serialization.PublicFormat.UncompressedPoint)


class Phone:
    """Một máy nhận giả: có khoá riêng để giải mã như iPhone thật."""

    def __init__(self, name, host="web.push.apple.com"):
        self.key = ec.generate_private_key(ec.SECP256R1())
        self.auth = b"0123456789abcdef"
        self.endpoint = f"https://{host}/{quote(name)}"

    def body(self, **extra):
        return {"endpoint": self.endpoint, "keys": {"p256dh": b64(raw_public(self.key)), "auth": b64(self.auth)}, **extra}

    def read(self, data: bytes) -> dict:
        return json.loads(http_ece.decrypt(data, private_key=self.key, auth_secret=self.auth, version="aes128gcm"))


class FakePushServers:
    def __init__(self):
        self.calls = []
        self.answers = {}

    def post(self, endpoint, data, headers, timeout):
        self.calls.append(SimpleNamespace(endpoint=endpoint, data=data, headers=dict(headers), timeout=timeout))
        answer = self.answers.get(endpoint, 201)
        if isinstance(answer, Exception):
            raise answer
        return SimpleNamespace(status_code=answer, reason="x", text="", headers={})

    def inbox(self, phone):
        return [phone.read(c.data) for c in self.calls if c.endpoint == phone.endpoint]


@pytest.fixture
def container(clock, provider):
    c = build_container(make_settings(vapid_private_key=new_vapid(), vapid_subject=SUBJECT), clock=clock,
                        notifier=OutboxNotifier(), provider=provider)
    c.web_push.sender.session = FakePushServers()
    return c


@pytest.fixture
def servers(container):
    return container.web_push.sender.session


def web_user(client, name, mode="now", timezone="Asia/Ho_Chi_Minh", morning_time=None, phone=None):
    u = Api(client, name)
    client.patch("/v1/me", headers=u.headers, json={"nickname": name})
    u.phone = phone or Phone(name)
    assert u.post("/v1/web-push/subscribe", json=u.phone.body(timezone=timezone)).json() == {"ok": True}
    r = client.put("/v1/web-push/settings", headers=u.headers, json={"mode": mode, "morning_time": morning_time})
    assert r.status_code == 200
    return u


def make_group(owner, *others):
    g = owner.post("/v1/groups", json={"name": "Hội"}).json()
    for u in others:
        u.post("/v1/groups/join", json={"invite_code": g["invite_code"]})
        owner.post(f"/v1/groups/{g['id']}/members/{u.id}/approve")
    web_push = owner.client.app.state.container.web_push
    if web_push.enabled:
        web_push.sender.session.calls.clear()  # bỏ tin "có người xin vào": từng test chỉ xem tin của mình
    return g


def tick(client):
    assert client.post("/v1/admin/tick", headers=ADMIN).json()["ran"] is True


# ---- Đăng ký ----------------------------------------------------------------------------------


def test_needs_a_logged_in_user(client):
    assert client.get("/v1/web-push").status_code == 401
    assert client.post("/v1/web-push/subscribe", json=Phone("x").body()).status_code == 401
    assert client.post("/v1/web-push/unsubscribe", json={"endpoint": "x"}).status_code == 401
    assert client.put("/v1/web-push/settings", json={}).status_code == 401


def test_status_and_settings(client, container):
    u = Api(client, "A")
    s = u.get("/v1/web-push").json()
    assert s == {"enabled": True, "public_key": container.web_push.sender.public_key, "mode": "morning",
                 "morning_time": "07:00", "timezone": "Asia/Ho_Chi_Minh"}
    assert len(unb64(s["public_key"])) == 65

    def put(**body):
        return client.put("/v1/web-push/settings", headers=u.headers, json=body)

    assert put(mode="now", morning_time="06:15", timezone="Asia/Tokyo").json() == {
        "mode": "now", "morning_time": "06:15", "timezone": "Asia/Tokyo"}
    for bad in ({"mode": "never"}, {"morning_time": "24:00"}, {"morning_time": "7:00"}, {"morning_time": "07:00\n"},
                {"timezone": "Mars/Base"}, {"timezone": "../../etc/passwd"}, {"timezone": ""}, {"timezone": "Asia"}):
        assert put(**bad).status_code == 400, bad
    assert u.get("/v1/web-push").json()["morning_time"] == "06:15"


@pytest.mark.parametrize("endpoint", [
    "http://web.push.apple.com/a", "https://127.0.0.1/a", "https://169.254.169.254/latest", "https://localhost/a",
    "https://web.push.apple.com:8443/a", "https://web.push.apple.com.evil.com/a", "https://evilpush.apple.com/a",
    "https://push.apple.com.evil.com/a", "https://me:pw@web.push.apple.com/a", "https://web.push.apple.com@evil.com/a",
    "https://evil.com\\@web.push.apple.com/a", "https://evil.com/#.push.apple.com", "https://evil.com?.push.apple.com",
    "https://fcm.googleapis.com.evil.com/a", "https://x.fcm.googleapis.com/a", "https://web.push.apple.com:99999/a",
    "https://web.push.apple.com/a b", "https://web.push.apple.com/\n", "https://[::1]/a", "file:///etc/passwd", "",
])
def test_bad_endpoints_are_refused(client, endpoint):
    assert not endpoint_allowed(endpoint)
    body = {**Phone("x").body(), "endpoint": endpoint}
    r = Api(client, "A").post("/v1/web-push/subscribe", json=body)
    assert (r.status_code, r.json()["detail"]) == (400, "bad_endpoint")


def test_known_push_services_are_accepted():
    for host in ("web.push.apple.com", "fcm.googleapis.com", "updates.push.services.mozilla.com",
                 "wns2-sg2p.notify.windows.com"):
        assert endpoint_allowed(f"https://{host}/abc?token=x%2F1")


def test_bad_keys_are_refused(client):
    u, good = Api(client, "A"), Phone("x").body()["keys"]
    off_curve = b64(b"\x04" + b"\x01" * 64)
    for keys in ({**good, "p256dh": "abc"}, {**good, "p256dh": off_curve}, {**good, "auth": "abc"}, {**good, "auth": "***"}):
        r = u.post("/v1/web-push/subscribe", json={"endpoint": Phone("x").endpoint, "keys": keys})
        assert (r.status_code, r.json()["detail"]) == (400, "bad_keys")


def test_redirects_are_not_followed(monkeypatch):
    seen = {}
    monkeypatch.setattr(requests.Session, "request", lambda self, *a, **kw: seen.update(kw))
    _no_redirect_session().post("https://web.push.apple.com/a", data=b"")
    assert seen["allow_redirects"] is False


def test_device_limit_and_ownership(client, container):
    a, b = Api(client, "A"), Api(client, "B")
    phones = [Phone(f"p{i}") for i in range(7)]
    for p in phones:
        a.post("/v1/web-push/subscribe", json=p.body())

    def owners():
        with container.sessions() as db:
            return {s.endpoint: s.user_id for s in db.scalars(select(WebPushSubscription))}

    assert set(owners()) == {p.endpoint for p in phones[2:]}
    # Người khác không huỷ được máy của mình; huỷ hai lần cũng không sao.
    b.post("/v1/web-push/unsubscribe", json={"endpoint": phones[6].endpoint})
    assert phones[6].endpoint in owners()
    for _ in range(2):
        assert a.post("/v1/web-push/unsubscribe", json={"endpoint": phones[6].endpoint}).json() == {"ok": True}
    assert phones[6].endpoint not in owners()
    # Cùng máy, đăng ký bằng tài khoản khác: chuyển sang tài khoản mới, không nhân đôi.
    b.post("/v1/web-push/subscribe", json=phones[5].body())
    assert owners()[phones[5].endpoint] == b.id


# ---- Báo luôn -----------------------------------------------------------------------------------


def test_instant_messages_through_the_whole_loop(client, servers, container):
    a, b = web_user(client, "Bình"), web_user(client, "Tuấn")
    make_group(a, b)
    result(client, 0, 2)
    cid = cave_id(a)
    assert servers.inbox(a.phone) == [{"title": "Muốn vào hang không?", "body": "MU 0-2 Roma. Lửa nhóm rồi, vào thôi anh em!",
                                       "url": f"/#cave={cid}&source=notification", "tag": f"cave-{cid}"}]
    a.post(f"/v1/caves/{cid}/enter")
    assert a.post(f"/v1/caves/{cid}/invite").json() == {"recipients": 1}  # Tuấn chọn "Báo luôn" nên rủ được
    assert servers.inbox(b.phone)[-1]["title"] == "Bình gọi: vào hang Zô cái!"
    b.post(f"/v1/caves/{cid}/enter")
    line = a.get(f"/v1/caves/{cid}").json()["choices"][0]
    a.post(f"/v1/caves/{cid}/pats", json={"line_id": line["id"]})
    assert servers.inbox(b.phone)[-1] == {"title": "Bình nâng cốc với bạn 🍺", "body": line["text"],
                                          "url": f"/#cave={cid}&source=notification"}
    result(client, 2, 1)
    assert servers.inbox(a.phone)[-1] == {"title": "RA KHỎI HANG! 🎉", "url": "/#celebrate", "tag": f"cave-{cid}",
                                          "body": "MU 2-1 Roma. MU thắng rồi, ra ngoài ăn mừng thôi anh em!"}
    # Kênh cũ vẫn nhận đủ như trước.
    assert [m["kind"] for m in container.notifier.for_user(b.id)] == ["cave_lights_on", "cave_invite", "cave_pat", "cave_exit"]


def test_signature_headers_and_timeout(client, servers, container):
    a = web_user(client, "A", phone=Phone("a"))
    b = web_user(client, "B", phone=Phone("b", host="fcm.googleapis.com"))
    make_group(a, b)
    result(client, 0, 1)
    assert len(servers.calls) == 2
    for call in servers.calls:
        assert call.timeout == 5 and call.headers["ttl"] == str(6 * 3600)
        token = call.headers["authorization"].split("t=")[1].split(",")[0]
        head, claims, sig = token.split(".")
        body = json.loads(unb64(claims))
        assert body["aud"] == "/".join(call.endpoint.split("/")[:3]) and body["sub"] == SUBJECT
        raw = unb64(sig)
        der = encode_dss_signature(int.from_bytes(raw[:32], "big"), int.from_bytes(raw[32:], "big"))
        public = ec.EllipticCurvePublicKey.from_encoded_point(ec.SECP256R1(), unb64(container.web_push.sender.public_key))
        public.verify(der, f"{head}.{claims}".encode(), ec.ECDSA(hashes.SHA256()))


@pytest.mark.parametrize("failure, kept", [
    (500, True), (301, True), (requests.Timeout("https://web.push.apple.com/secret-path"), True), (404, False), (410, False)])
def test_one_broken_phone_does_not_stop_the_others(client, servers, container, caplog, failure, kept):
    a = web_user(client, "A", phone=Phone("secret-path"))
    b = web_user(client, "B")
    second = Phone("second")
    a.post("/v1/web-push/subscribe", json=second.body())
    make_group(a, b)
    servers.answers[a.phone.endpoint] = failure
    with caplog.at_level(logging.DEBUG, logger="vaohang"):
        result(client, 0, 1)
    assert len(servers.inbox(second)) == 1 and len(servers.inbox(b.phone)) == 1
    assert "secret-path" not in caplog.text
    with container.sessions() as db:
        left = set(db.scalars(select(WebPushSubscription.endpoint)))
    assert (a.phone.endpoint in left) is kept and second.endpoint in left


def test_one_channel_failing_does_not_stop_the_other(client, servers, container, monkeypatch):
    a = web_user(client, "A")
    make_group(a)
    monkeypatch.setattr(container.notifier, "send", lambda *_: 1 / 0)
    result(client, 0, 1)
    assert len(servers.inbox(a.phone)) == 1


def test_night_reminder_only_for_people_who_want_it(client, servers, container, clock):
    vn, morning = web_user(client, "VN"), web_user(client, "S", mode="morning")
    london = web_user(client, "UK", timezone="Europe/London")
    client.patch("/v1/me", headers=vn.headers, json={"fcm_token": ""})
    clock.set(datetime(2026, 11, 3, 19, 40))
    client.post("/v1/admin/fixtures", headers=ADMIN, json={"opponent": "Roma", "kickoff": "2026-11-03T20:00:00Z"})
    tick(client)
    tick(client)
    assert [m["body"] for m in servers.inbox(vn.phone)] == ["03:00 bóng lăn. Thức xem không bạn?"]
    assert servers.inbox(morning.phone) == servers.inbox(london.phone) == []


def test_reminder_reaches_users_without_fcm(client, servers, container, clock):
    u = client.post("/v1/users", json={"nickname": "iPhone"}).json()
    headers = {"Authorization": f"Bearer {u['token']}"}
    phone = Phone("web-only")
    client.post("/v1/web-push/subscribe", headers=headers, json=phone.body())
    client.put("/v1/web-push/settings", headers=headers, json={"mode": "now"})
    clock.set(datetime(2026, 11, 3, 19, 40))
    client.post("/v1/admin/fixtures", headers=ADMIN, json={"opponent": "Roma", "kickoff": "2026-11-03T20:00:00Z"})
    tick(client)
    assert len(servers.inbox(phone)) == 1


# ---- Để sáng báo ----------------------------------------------------------------------------------


def test_next_morning():
    vn, tokyo, london = (parse_timezone(z) for z in ("Asia/Ho_Chi_Minh", "Asia/Tokyo", "Europe/London"))
    night = datetime(2026, 11, 3, 22, 0)  # 05:00 VN, 07:00 Tokyo
    assert next_morning(night, "07:00", vn) == datetime(2026, 11, 4, 0, 0)
    assert next_morning(night, "07:00", tokyo) == datetime(2026, 11, 4, 22, 0)  # đúng 07:00 thì là hôm sau
    # Đêm đổi giờ ở Anh (25/10/2026): vẫn là 07:00 trên đồng hồ.
    assert next_morning(datetime(2026, 10, 24, 22, 0), "07:00", london) == datetime(2026, 10, 25, 7, 0)


def test_morning_people_get_it_at_their_own_seven_oclock(client, servers, clock):
    clock.set(datetime(2026, 11, 3, 21, 0))  # 04:00 VN, 06:00 Tokyo
    vn = web_user(client, "VN", mode="morning")
    jp = web_user(client, "JP", mode="morning", timezone="Asia/Tokyo")
    make_group(vn, jp)
    result(client, 0, 2)
    cid = cave_id(vn)
    assert servers.calls == []
    clock.set(datetime(2026, 11, 3, 21, 59))
    tick(client)
    assert servers.calls == []
    clock.set(datetime(2026, 11, 3, 22, 0))  # 07:00 Tokyo
    tick(client)
    tick(client)
    assert [m["body"] for m in servers.inbox(jp.phone)] == ["Đêm qua MU 0-2 Roma. Lửa nhóm rồi, vào thôi anh em!"]
    assert servers.inbox(vn.phone) == []
    clock.set(datetime(2026, 11, 4, 0, 0))  # 07:00 VN
    tick(client)
    tick(client)
    assert len(servers.inbox(vn.phone)) == len(servers.inbox(jp.phone)) == 1
    assert servers.inbox(vn.phone)[0]["url"] == f"/#cave={cid}&source=notification"


def test_morning_people_are_not_disturbed_by_invites_and_pats(client, servers):
    a, b = web_user(client, "A"), web_user(client, "B", mode="morning")
    make_group(a, b)
    result(client, 0, 1)
    cid = cave_id(a)
    a.post(f"/v1/caves/{cid}/enter")
    assert a.post(f"/v1/caves/{cid}/invite").json() == {"recipients": 0}
    b.post(f"/v1/caves/{cid}/enter")
    line = a.get(f"/v1/caves/{cid}").json()["choices"][0]
    a.post(f"/v1/caves/{cid}/pats", json={"line_id": line["id"]})
    assert servers.inbox(b.phone) == []


def morning(clock):
    clock.set(datetime(2026, 11, 4, 0, 0))


def test_new_match_replaces_the_waiting_message(client, servers, clock):
    a = web_user(client, "A", mode="morning")
    make_group(a)
    result(client, 0, 1)
    clock.advance(hours=1)
    result(client, 1, 1, opponent="Everton")
    morning(clock)
    tick(client)
    assert [m["title"] for m in servers.inbox(a.phone)] == ["Hoà… vẫn chưa ra được hang"]


def test_stale_messages_are_dropped(client, servers, clock):
    stays, entered, left = (web_user(client, n, mode="morning") for n in ("A", "B", "C"))
    g = make_group(stays, entered, left)
    result(client, 0, 1)
    entered.post(f"/v1/caves/{cave_id(stays)}/enter")
    left.delete(f"/v1/groups/{g['id']}/members/me")
    morning(clock)
    tick(client)
    assert len(servers.inbox(stays.phone)) == 1
    assert servers.inbox(entered.phone) == servers.inbox(left.phone) == []


def test_win_before_morning_only_tells_people_who_were_inside(client, servers, clock):
    a, b = web_user(client, "A", mode="morning"), web_user(client, "B", mode="morning")
    make_group(a, b)
    result(client, 0, 1)
    a.post(f"/v1/caves/{cave_id(a)}/enter")
    clock.advance(hours=2)
    result(client, 3, 0)
    morning(clock)
    tick(client)
    assert [m["body"] for m in servers.inbox(a.phone)] == ["Đêm qua MU 3-0 Roma. MU thắng, anh em ra khỏi hang rồi!"]
    assert servers.inbox(b.phone) == []


@pytest.mark.parametrize("late, count", [(timedelta(hours=5, minutes=59), 1), (timedelta(hours=6, minutes=1), 0)])
def test_too_late_is_dropped(client, servers, container, clock, late, count):
    a = web_user(client, "A", mode="morning")
    make_group(a)
    result(client, 0, 1)
    clock.set(datetime(2026, 11, 4, 0, 0) + late)
    tick(client)
    assert len(servers.inbox(a.phone)) == count
    with container.sessions() as db:
        assert db.scalars(select(ScheduledPush)).all() == []


def test_changing_the_morning_time_moves_the_waiting_message(client, servers, clock):
    a = web_user(client, "A", mode="morning")
    make_group(a)
    result(client, 0, 1)
    client.put("/v1/web-push/settings", headers=a.headers, json={"morning_time": "09:30"})
    morning(clock)
    tick(client)
    assert servers.calls == []
    clock.set(datetime(2026, 11, 4, 2, 30))
    tick(client)
    assert len(servers.inbox(a.phone)) == 1


def test_waiting_messages_still_go_out_when_match_polling_breaks(client, servers, container, clock, monkeypatch):
    a = web_user(client, "A", mode="morning")
    make_group(a)
    result(client, 0, 1)
    morning(clock)
    monkeypatch.setattr(container.matches, "refresh_schedule", lambda *_: 1 / 0)
    with pytest.raises(ZeroDivisionError), container.sessions() as db:
        container.matches.tick(db)
    assert len(servers.inbox(a.phone)) == 1


# ---- Thiếu khoá, khoá hỏng -----------------------------------------------------------------------


@pytest.mark.parametrize("settings", [
    {}, {"vapid_private_key": "hong", "vapid_subject": SUBJECT}, {"vapid_private_key": new_vapid()},
    {"vapid_private_key": new_vapid(), "vapid_subject": "toi"},
])
def test_without_a_working_key_everything_else_still_works(clock, provider, settings, caplog):
    c = build_container(make_settings(**settings), clock=clock, notifier=OutboxNotifier(), provider=provider)
    with TestClient(create_app(c)) as client:
        a = Api(client, "A")
        s = a.get("/v1/web-push").json()
        assert s["enabled"] is False and s["public_key"] is None
        r = a.post("/v1/web-push/subscribe", json=Phone("x").body())
        assert (r.status_code, r.json()["detail"]) == (409, "web_push_off")
        make_group(a)
        result(client, 0, 1)
        tick(client)
        assert [m["kind"] for m in c.notifier.for_user(a.id)] == ["cave_lights_on"]
