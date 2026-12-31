"""Gửi Web Push tới iPhone và các trình duyệt khác.

Endpoint do người dùng gửi lên, nên chỉ gọi tới các dịch vụ push đã biết và không đi theo chuyển hướng.
Endpoint là địa chỉ bí mật của từng máy: không ghi vào log (kể cả qua nội dung lỗi của thư viện mạng).
"""

from __future__ import annotations

import base64
import binascii
import json
import logging
from urllib.parse import urlsplit

from .config import Settings

log = logging.getLogger(__name__)

TIMEOUT_S = 5
_HOSTS = {"fcm.googleapis.com", "updates.push.services.mozilla.com"}  # Chrome, Firefox
_HOST_SUFFIXES = (".push.apple.com", ".notify.windows.com")  # Safari, Edge


def endpoint_allowed(endpoint: str) -> bool:
    # Khoảng trắng, ký tự điều khiển, "\\": mỗi thư viện đọc một kiểu → bỏ hết.
    if not endpoint.isascii() or "\\" in endpoint or any(c <= " " or c == "\x7f" for c in endpoint):
        return False
    try:
        url = urlsplit(endpoint)
        port = url.port
    except ValueError:
        return False
    if url.scheme != "https" or "@" in url.netloc or port not in (None, 443):
        return False
    host = url.hostname or ""
    return host in _HOSTS or host.endswith(_HOST_SUFFIXES)


def _b64(text: str) -> bytes:
    try:
        return base64.b64decode(text.rstrip("=") + "=" * (-len(text.rstrip("=")) % 4), altchars=b"-_", validate=True)
    except (binascii.Error, ValueError):
        return b""


def keys_valid(p256dh: str, auth: str) -> bool:
    """Khoá của máy nhận theo RFC 8291: điểm P-256 không nén (65 byte) và 16 byte bí mật."""
    from cryptography.hazmat.primitives.asymmetric import ec

    if len(_b64(auth)) != 16:
        return False
    try:
        ec.EllipticCurvePublicKey.from_encoded_point(ec.SECP256R1(), _b64(p256dh))
    except ValueError:
        return False
    return len(_b64(p256dh)) == 65


def _no_redirect_session():
    import requests

    class NoRedirect(requests.Session):
        def request(self, *args, **kwargs):
            kwargs["allow_redirects"] = False
            return super().request(*args, **kwargs)

    session = NoRedirect()
    session.trust_env = False  # không lấy proxy hay mật khẩu .netrc của máy
    return session


class WebPushSender:
    def __init__(self, private_key: str, subject: str):
        from cryptography.hazmat.primitives import serialization
        from cryptography.hazmat.primitives.asymmetric import ec
        from py_vapid import Vapid

        if not subject.startswith(("mailto:", "https:")):
            raise ValueError("VAPID_SUBJECT phải bắt đầu bằng mailto: hoặc https:")
        self._vapid = Vapid.from_string(private_key)
        if not isinstance(self._vapid.public_key.curve, ec.SECP256R1):
            raise ValueError("VAPID_PRIVATE_KEY phải là khoá P-256")
        # Thư viện chỉ nhận https:// không kèm đường dẫn, còn RFC 8292 cho mọi địa chỉ https: → tự kiểm ở trên.
        self._vapid.conf = {"no-strict": True}
        self._subject = subject
        self._vapid.sign({"sub": subject, "aud": "https://web.push.apple.com"})  # ký thử: hỏng thì biết ngay lúc khởi động
        point = self._vapid.public_key.public_bytes(
            serialization.Encoding.X962, serialization.PublicFormat.UncompressedPoint
        )
        self.public_key = base64.urlsafe_b64encode(point).rstrip(b"=").decode()
        self.session = _no_redirect_session()

    def send(self, endpoint: str, p256dh: str, auth: str, message: dict, ttl: int) -> str:
        """'ok' | 'gone' (đăng ký hết hạn, nên xoá) | 'error'. Không ném lỗi."""
        from pywebpush import WebPushException, webpush

        if not endpoint_allowed(endpoint):
            return "gone"
        try:
            webpush(
                {"endpoint": endpoint, "keys": {"p256dh": p256dh, "auth": auth}},
                data=json.dumps(message, ensure_ascii=False),
                vapid_private_key=self._vapid,
                # dict mới mỗi lần: thư viện ghi `aud` của máy chủ push vào đây.
                vapid_claims={"sub": self._subject},
                headers={"Urgency": "high"},
                ttl=ttl,
                timeout=TIMEOUT_S,
                requests_session=self.session,
            )
            return "ok"
        except WebPushException as e:
            status = getattr(e.response, "status_code", None)
            if status in (404, 410):
                return "gone"
            log.warning("web push rejected by %s: HTTP %s", urlsplit(endpoint).hostname, status)
        except Exception as e:
            log.warning("web push to %s failed: %s", urlsplit(endpoint).hostname, type(e).__name__)
        return "error"


def make_sender(settings: Settings) -> WebPushSender | None:
    if not settings.vapid_private_key or not settings.vapid_subject:
        log.info("Web Push tắt: chưa có VAPID_PRIVATE_KEY / VAPID_SUBJECT")
        return None
    try:
        return WebPushSender(settings.vapid_private_key, settings.vapid_subject)
    except Exception as e:  # khoá hỏng không được làm máy chủ chết; không ghi khoá ra log
        log.error("Web Push tắt: khoá VAPID không dùng được (%s)", type(e).__name__)
        return None
