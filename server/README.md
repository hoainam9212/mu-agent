# Máy chủ Vào Hang

FastAPI + SQLAlchemy. Canh kết quả trận MU, mở/giữ/đóng hang theo luật đã chốt, gửi FCM data message cho app,
phục vụ bản web cho iPhone ở `/` và gửi Web Push cho bản web,
soạn câu vỗ vai bằng Claude (có bộ lọc và kho dự phòng).

## Chạy thử trên máy

```bash
cd server
python3 -m venv .venv && . .venv/bin/activate
pip install -e ".[dev]"
pytest -q                                   # 144 test (phần JS cần Node, không có thì tự bỏ qua)

ADMIN_TOKEN=dev uvicorn --factory vaohang.main:create_app --port 8000
```

Không có token/key nào thì máy chủ chạy ở chế độ `manual` (trận và kết quả nhập tay), thông báo không gửi thật
mà giữ trong outbox: `GET /v1/admin/outbox` (header `X-Admin-Token`).

## Chạy thật trên Cloud Run

Database dùng Postgres miễn phí của Supabase (Cloud Run xoá ổ đĩa mỗi lần khởi động lại). Trong Cloud Shell:

```bash
git clone -b claude/exciting-ramanujan-mptsqi https://github.com/hoainam9212/mu-agent
bash mu-agent/deploy/cloudrun.sh <project-id>
```

Script bật dịch vụ, tạo tài khoản chạy máy chủ chỉ có quyền gửi FCM, build và chạy máy chủ (tối đa 1 bản,
CPU chỉ cấp khi có request), đặt Cloud Scheduler gọi `POST /v1/admin/tick` mỗi phút thay cho vòng canh chạy nền,
rồi in địa chỉ máy chủ và `ADMIN_TOKEN`. Chạy lại để cập nhật code hoặc đổi token.

Thử bộ test trên Postgres: `TEST_DATABASE_URL=postgresql://… pytest -q`.

## Biến môi trường

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `DATABASE_URL` | `sqlite:///./vaohang.db` | Postgres: `postgresql+psycopg://…` (cài thêm `.[postgres]`) |
| `FOOTBALL_DATA_TOKEN` | – | Token miễn phí của football-data.org (có PL + Champions League) |
| `API_FOOTBALL_KEY` | – | Key API-Football (gói Free 100 request/ngày) |
| `MATCH_PROVIDER` | tự chọn theo key có sẵn | `football_data` \| `api_football` \| `manual` |
| `API_FOOTBALL_DAILY_BUDGET` | `90` | Trần request/ngày UTC, chừa biên dưới 100 của gói Free |
| `RESULT_POLL_START_MIN` / `RESULT_POLL_INTERVAL_S` | `105` / `180` | Hỏi kết quả từ phút 105 sau giờ bóng lăn, mỗi 3 phút |
| `LIGHT_MINUTES` | `30` | Thời gian sáng đèn sau mỗi trận không thắng |
| `ADMIN_TOKEN` | – | Bắt buộc để dùng `/v1/admin/*` |
| `FCM_ENABLED` | `0` | `1` để gửi thật qua Firebase (cài `.[fcm]`, đặt `GOOGLE_APPLICATION_CREDENTIALS`) |
| `VAPID_PRIVATE_KEY` | – | Khoá riêng P-256 (base64url) để gửi Web Push cho bản web. `deploy/cloudrun.sh` tự sinh một lần rồi giữ nguyên |
| `VAPID_SUBJECT` | – | Địa chỉ liên hệ, `https:…` hoặc `mailto:…`. Thiếu một trong hai biến thì tắt Web Push, mọi thứ khác chạy như cũ |
| `ANTHROPIC_API_KEY` | – | Có key thì bật câu vỗ vai do AI soạn; không có thì dùng kho dự phòng |
| `PAT_MODEL` | `claude-opus-5-5` | Model soạn câu |
| `POLLER_ENABLED` / `POLL_TICK_S` | `1` / `60` | Vòng canh trận chạy nền |

## Việc của người trực (đêm pilot)

```bash
H='X-Admin-Token: dev'
curl -H "$H" localhost:8000/v1/admin/status                    # nguồn dữ liệu, số request hôm nay, lỗi gần nhất
curl -H "$H" -X POST localhost:8000/v1/admin/schedule/refresh  # lấy lịch ngay

# API lỗi lúc 4h sáng → nhập tay
curl -H "$H" -H 'content-type: application/json' -X POST localhost:8000/v1/admin/fixtures \
  -d '{"opponent":"Roma","competition":"UEFA Champions League","home":true,"kickoff":"2026-11-03T20:00:00Z"}'
curl -H "$H" -H 'content-type: application/json' -X POST localhost:8000/v1/admin/fixtures/1/result \
  -d '{"mu_goals":0,"opp_goals":1}'

# Demo / diễn tập: chỉ chạy cho hội đã đánh dấu demo
curl -H "$H" -H 'content-type: application/json' -X POST localhost:8000/v1/admin/groups/1/demo -d '{"is_demo":true}'
curl -H "$H" -H 'content-type: application/json' -X POST localhost:8000/v1/admin/replay \
  -d '{"scenario":"atletico-2026-10-13","speed":30}'          # ~3 phút sau thì hang mở
```

## Cấu trúc

```
vaohang/
  rules.py              luật hang (thua mở, hoà giữ, thắng đóng)
  services/cave.py      mở/đóng hang, vào/ra, sáng đèn, rủ anh em, vỗ vai, màn hang
  services/matches.py   lịch, hỏi kết quả theo hạn mức, nhắc trận, replay, nhập tay
  services/groups.py    hội anh em, mã mời, duyệt
  providers/            football-data.org, API-Football, hạn mức request/ngày
  pats/                 kho câu dự phòng, bộ lọc luật, Claude soạn + chấm
  api/routes.py         HTTP API
  api/web_push.py       đăng ký Web Push, chọn "Báo luôn / Để sáng báo"
  notifier.py           FCM / outbox, ghép nhiều kênh
  webpush.py            gửi Web Push (chỉ tới dịch vụ push đã biết)
  services/push_schedule.py  ai nhận Web Push, lúc nào; tin hẹn sáng
  copy.py               câu thông báo, giống hệt NotificationCopy.kt của app
  webpage.py, web/      bản web cho iPhone (tĩnh, không có bước build)
```

Chưa thử với token/key thật của football-data.org và API-Football (mạng của môi trường phát triển chặn hai host này);
định dạng dữ liệu theo tài liệu công khai, cần kiểm tra lại khi có key.
