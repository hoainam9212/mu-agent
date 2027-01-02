"""Phục vụ bản web (trang tĩnh trong `web/`) cùng địa chỉ với API."""

from __future__ import annotations

import mimetypes
from pathlib import Path

from fastapi import FastAPI
from fastapi.responses import FileResponse
from starlette.middleware.gzip import GZipMiddleware
from starlette.staticfiles import StaticFiles

WEB = Path(__file__).parent / "web"

# Không dựa vào bảng loại file của máy: image Docker gọn thiếu webp, Windows hay sai .js.
for _ext, _type in {
    ".js": "text/javascript", ".css": "text/css", ".webp": "image/webp", ".png": "image/png", ".woff2": "font/woff2",
    ".webmanifest": "application/manifest+json",
}.items():
    mimetypes.add_type(_type, _ext)

_SAFE = {
    "Content-Security-Policy": "default-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'",
    "X-Content-Type-Options": "nosniff",
    "Referrer-Policy": "no-referrer",
}
# Trang và mã luôn hỏi lại máy chủ (deploy xong là thấy bản mới); ảnh và phông giữ 7 ngày.
_FRESH, _KEEP = "no-cache", "public, max-age=604800"


class _Static(StaticFiles):
    async def __call__(self, scope, receive, send):
        serve = super().__call__
        if scope["path"].endswith((".js", ".css")):  # ảnh và phông đã nén sẵn
            serve = GZipMiddleware(serve, minimum_size=1024)
        await serve(scope, receive, send)

    async def get_response(self, path, scope):
        response = await super().get_response(path, scope)
        response.headers.update(_SAFE)
        response.headers["Cache-Control"] = _KEEP if path.endswith((".webp", ".png", ".woff2")) else _FRESH
        return response


def add_web_page(app: FastAPI) -> None:
    def page(route: str, name: str) -> None:
        @app.get(route, include_in_schema=False)
        def serve():
            return FileResponse(WEB / name, headers={**_SAFE, "Cache-Control": _FRESH})

    page("/", "index.html")
    page("/sw.js", "sw.js")
    page("/manifest.webmanifest", "manifest.webmanifest")
    app.mount("/web", _Static(directory=WEB), name="web")
