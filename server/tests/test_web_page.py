"""Trang web: phục vụ đúng loại file, không phụ thuộc mạng ngoài, không ghép HTML từ dữ liệu."""

import json
import re
from pathlib import Path

import pytest

WEB = Path(__file__).parents[1] / "vaohang/web"
FILES = [p for p in WEB.rglob("*") if p.is_file()]


@pytest.mark.parametrize("path, type_, cache", [
    ("/", "text/html", "no-cache"),
    ("/sw.js", "text/javascript", "no-cache"),
    ("/manifest.webmanifest", "application/manifest+json", "no-cache"),
    ("/web/js/app.js", "text/javascript", "no-cache"),
    ("/web/app.css", "text/css", "no-cache"),
    ("/web/img/cave_lit.webp", "image/webp", "max-age"),
    ("/web/fonts/baloo2_extrabold.woff2", "font/woff2", "max-age"),
])
def test_served_with_the_right_headers(client, path, type_, cache):
    r = client.get(path)
    assert r.status_code == 200
    assert r.headers["content-type"].startswith(type_)
    assert cache in r.headers["cache-control"]
    assert r.headers["x-content-type-options"] == "nosniff"
    assert "default-src 'self'" in r.headers["content-security-policy"]


def test_api_paths_keep_their_old_answers(client):
    assert client.get("/health").json()["ok"] is True
    assert client.get("/v1/groups").status_code == 401
    assert client.get("/v1/khong-co").status_code == 404
    assert client.get("/web/khong-co.js").status_code == 404
    assert client.get("/web/../main.py").status_code == 404
    assert client.get("/web/%2e%2e/main.py").status_code == 404


def test_every_referenced_file_exists(client):
    manifest = json.loads((WEB / "manifest.webmanifest").read_text(encoding="utf-8"))
    refs = {i["src"] for i in manifest["icons"]}
    for p in FILES:
        if p.suffix in (".html", ".css", ".js"):
            refs |= set(re.findall(r"/web/[\w./-]+\.\w+", p.read_text(encoding="utf-8")))
    assert len(refs) > 5
    for ref in refs:
        assert client.get(ref).status_code == 200, ref


def test_no_outside_network_and_no_html_strings():
    for p in FILES:
        if p.suffix not in (".html", ".css", ".js"):
            continue
        text = p.read_text(encoding="utf-8")
        urls = set(re.findall(r"https?://[^\s'\"`)]+", text)) - {"http://www.w3.org/2000/svg"}
        assert not urls, (p.name, urls)
        assert not re.search(r"innerHTML|outerHTML|insertAdjacentHTML|document\.write|\beval\(", text), p.name


def test_code_is_compressed_but_images_are_not(client):
    assert client.get("/web/js/app.js").headers.get("content-encoding") == "gzip"
    assert client.get("/web/app.css").headers.get("content-encoding") == "gzip"
    assert "content-encoding" not in client.get("/web/img/cave_lit.webp").headers
