# Bàn giao giữa các phiên (cập nhật 31/12/2026, đêm)

## Bản 0.3.0: màn chính mới (đang làm, 02/01/2027, nhánh `claude/gracious-goodall-q3nog8`, chưa gộp)
**CHƯA PHÁT HÀNH ĐƯỢC: ba ảnh `outside_*` đang là ảnh tạm.** Muốn ra 0.2.4 trước thì gộp tới commit `88c3705`.

**Ý tưởng:** hang đóng thì cả hội sống ở bãi cỏ **ngoài** cửa hang, đá chắn cửa. MU đang thua thì đá hé, ánh lửa hắt ra. MU thua hẳn thì
nhìn vào trong hang, lửa cháy, có nút "Vào hang".

| Lúc | Cảnh | Cả hội (`CrewMood` / `mood`) |
|---|---|---|
| Ngày thường | ngoài, sáng tối theo giờ máy | mỗi người một việc |
| Còn dưới 60 phút, đang hoà, chưa có tỷ số | ngoài | quây lại ngồi chờ |
| MU đang dẫn | ngoài | nhảy mừng |
| MU đang thua | ngoài, đá hé | quây lại ngồi lo |
| Hang mở | trong hang, lửa cháy | quây quanh lửa |

**Kế hoạch**

| # | Việc | Ai | Tình trạng |
|---|---|---|---|
| 1 | Màn chính mới trên web và Android, chạy với ảnh tạm | cloud | xong |
| 2 | Thẻ thông báo (web) thu về một dòng | cloud | xong |
| 3 | Đoạn mô tả ba ảnh, công cụ ghép và kiểm tra lệch khung | cloud | xong: `docs/ART_HANDOFF.md` mục 12 |
| 4 | Vẽ `outside_day`, `outside_night`, `outside_ajar` bằng Gemini | chủ dự án + desktop | chờ |
| 5 | Ghép ảnh, đo lại chỗ ngồi nếu cần, chạy UI preview | desktop hoặc cloud | sau 4 |
| 6 | Duyệt ảnh và chữ (gồm chữ của 0.2.4), gộp vào nhánh chính | chủ dự án | sau 5 |
| 7 | Deploy máy chủ, rồi ký và phát APK 0.3.0 | chủ dự án + desktop | sau 6 |
| 8 | Dáng "ôm đầu", hoàng hôn, nền theo mùa, đoán tỷ số trước trận | để sau | |

Code: web `homeScreen` trong `web/js/screens.js`, `caveScene({outside, mood})` trong `web/js/scene.js`; Android `HomeScene`, `MatchLook`
trong `Screens.kt`, `OutsideBackdrop` trong `CaveArt.kt`. Ảnh: `web-0.3.0-anh-tam.jpg`, `46`–`51`. Tạo hội, nhập mã, mã mời nằm trong nút ＋; nhiều hội thì có hàng nút chọn hội.

## Bản 0.2.4: phần còn lại của bảng đánh giá, tỷ số trận đang đá (02/01/2027, nhánh `claude/gracious-goodall-q3nog8`, chờ duyệt chữ, chưa gộp)
Gồm cả 0.2.2 và 0.2.3: chỉ cần deploy và ký một lần bản này. Không đổi cấu trúc database.
- **Tỷ số trận đang đá** trên thẻ trận (web, Android). Máy chủ hỏi football-data mỗi phút từ lúc bóng lăn (`LIVE_SCORE_INTERVAL_S`, mặc định 50,
  0 là tắt), khoảng 130 lượt một trận trên hạn mức 1000 lượt/ngày. API-Football giữ cách cũ. Hang vẫn chỉ mở/đóng theo kết quả cuối trận.
- **Từ chối người đang chờ:** `DELETE /v1/groups/{id}/members/{user_id}`, chỉ chủ hội; người đã ở trong hội thì `409 already_member`.
- **Đổi biệt danh:** chạm vào lời chào, dùng `PATCH /v1/me`. Biệt danh toàn khoảng trắng bị từ chối.
- **Trong hang:** chạm vào ai thì hiện tên 2,5 giây; mất mạng hai lần liền thì báo; câu Zô ghép theo `from_id`; cửa hang hiện cả tỷ số.
- **Hang đóng:** thẻ hội có "MU thua → 🔥". Ngày còn lại đếm theo lịch.
- **Web:** màn thấp thì nâng đống lửa để bong bóng không đè nút; Safari bỏ bước "Mở bằng Safari"; phông WOFF2 và nén gzip (phông 345 → khoảng 105 KB).
- **Android:** biệt danh dài không còn đè dòng.

Chưa thử: tỷ số giữa trận từ football-data thật (gói miễn phí có thể báo trễ), máy thật. Ảnh: `web-0.2.4.jpg`, `43`–`45`.

## Bản 0.2.3: năm việc cho dễ dùng hơn (duyệt chữ và gộp vào nhánh chính 02/01/2027, chưa deploy)
Gồm cả 0.2.2. Lấy từ mục 1 của `docs/DANH-GIA-TRAI-NGHIEM.md`. Không đổi cấu trúc database.
- **Màn chính tự tải lại mỗi 15 giây** khi đang hiện (web, Android). Web chỉ vẽ lại khi có gì mới.
- **Báo chủ hội khi có người xin vào:** tin mới `join_request` (`group_id`, `group_name`, `from_name`). Android: đang thức báo ngay, không thì
  để sáng. Web "Báo luôn": báo ngay; "Để sáng báo": chỉ báo từ giờ báo sáng tới 22:00, đêm thì bỏ (mở app là thấy). APK cũ bỏ qua tin này.
- **Rủ anh em:** không gọi được ai thì trả `recipients: 0` và không tính lượt.
- **Lời mời kèm link** `<máy chủ>/#ma=<mã>`. Trên iPhone chưa cài: màn hướng dẫn hiện mã và nút Chép (app cài xong không đọc được link).
  Đã cài hoặc máy khác: mở sẵn hộp nhập mã đã điền. App Android chưa tự mở từ link này, link mở trong trình duyệt.
- **Mở app khi mạng chậm:** hiện danh sách hội lần trước (lưu trên máy). Mất mạng: thẻ "Mất kết nối" + "Thử lại", không bật hộp báo lỗi.
- **Chưa có hội:** hai nút Tạo hội / Nhập mã lên đầu, trận tới và thông báo xuống dưới.

Chưa thử: thông báo `join_request` thật qua FCM và Apple, link mời trong Zalo/Messenger, máy thật. Ảnh: `web-0.2.3.jpg`, `40`–`42`.

## Bản 0.2.2: đổi tên, rời, xoá hội (31/12/2026, đã gộp vào nhánh chính, chưa deploy)
Menu "⋯" ở góc thẻ hội, Android và web cùng chữ, cùng cách xếp.

**Luật**
- Thành viên rời thì muốn vào lại phải xin và được duyệt lại. Người đang chờ thì "Huỷ yêu cầu" (cùng API).
- Chủ hội rời: người đã duyệt vào sớm nhất lên thay. Không còn ai đã duyệt thì hội bị xoá.
- Xoá hội là xoá hẳn mọi thứ của hội (không đụng người dùng, trận, câu soạn sẵn). Đổi tên, xoá: chỉ chủ hội. Không báo cho ai.
- Rời hội thì tin hẹn sáng của hội đó cũng bỏ: web xoá ở máy chủ, Android hỏi lại máy chủ ngay trước khi hiện.
- Hội không còn mà người khác đang mở hang hoặc bấm thông báo cũ: tự về màn chính, không báo lỗi.

**API** (không đổi cấu trúc database, APK 0.2.1 vẫn dùng được)
- `PATCH /v1/groups/{id}` `{name}`: 1–60 ký tự sau khi cắt khoảng trắng; `403 not_owner`, `404 group_not_found`, `422` tên sai.
- `DELETE /v1/groups/{id}`: `403 not_owner`; hội đã xoá thì vẫn trả `ok`, bấm hai lần không sao.
- `DELETE /v1/groups/{id}/members/me`: như cũ, thêm phần chuyển chủ hội.
- `GET /v1/groups`: chủ hội có thêm `next_owner` (`null` là rời thì hội bị xoá).

**Thứ tự phát hành:** chữ đã duyệt, nhánh đã gộp → deploy máy chủ (web ra cùng lúc) → rồi mới ký và phát APK 0.2.2.

**Chưa thử:** máy Android thật, iPhone thật, Cloud Run + Supabase thật. Tin hẹn sáng trên Android sau khi rời hội chỉ mới biên dịch, chưa chạy.
Ảnh: `docs/ui-preview/33`–`39` (Android), `web-quan-ly-hoi*.jpg` (web). Đánh giá trải nghiệm: `docs/DANH-GIA-TRAI-NGHIEM.md`, chờ chủ dự án chọn việc.

## Tình trạng
- App và máy chủ chạy được. Icon mới (người tối cổ nâng cốc "Zô") và icon thông báo đã đồng bộ.
- Câu chữ thông báo đã được chủ dự án duyệt (commit 8059754, `android/core/.../NotificationCopy.kt`).
- PR #1 đã gộp vào nhánh chính ngày 31/12/2026. CI đã có APK gồm ảnh hang vuông (artifact `vaohang-debug-apk`,
  khoá debug cố định, cài đè được). Chủ dự án cho biết APK đã chạy với trận thật.
- Nhánh `dem/hoat-dong` (chưa push, chưa có APK): bản `0.2.0`, nhân vật sống theo giờ thật – mục ngay dưới.

## Nhân vật sống theo giờ thật (31/12/2026, nhánh `dem/hoat-dong`)
Trước đây lửa tắt là cả hội ngủ, mà lửa chỉ cháy 30 phút, nên mở app lúc nào cũng thấy ngủ. Nay lửa tắt (hoặc hang đóng, ở thẻ hội)
thì mỗi người một việc theo **giờ trên máy người xem**. Lửa cháy thì giữ nguyên.

| Giờ | Việc (tỉ lệ) |
|---|---|
| 23:00–06:00 | ngủ; hội từ 4 người thì khoảng 1/3 số lượt có một người còn thức |
| 06:00–08:00 | vươn vai 55, ăn 45; hội từ 2 người thì khoảng nửa số lượt có một người ngủ nướng |
| 08:00–12:00, 13:30–18:00 | tâng bóng 30, phiến đá 25, ngồi 25, ăn 20 |
| 12:00–13:30 | ăn 55, ngủ trưa 45 |
| 18:00–23:00 | ăn 30, ngồi 30, bóng 20, phiến đá 20 |

- Chỉ là trang trí theo đồng hồ: không đọc trạng thái thức/ngủ của ai, không API mới, không chữ mới. Đừng nối vào `Presence`.
- Luật: `android/core/.../Activity.kt` (`ActivityRules`, `DayPart`, `Daylight`). Mỗi người đổi việc 30 phút một lần, lệch nhau theo id.
  Bản web muốn ra cùng kết quả thì chép hàm `mix` và đối chiếu số mẫu trong `ActivityTest.goldenValues`.
- Chỗ ngồi: `android/core/.../RestLayout.kt`, mỗi chỗ vừa cho cả người nằm, ngồi, đứng; test so từng cặp 1–10 người.
- Giờ của giao diện: `ui/Now.kt` (`rememberNow`, đọc lại đầu mỗi phút). Màn hình không gọi thẳng `Instant.now()`; ảnh chụp thử thay `LocalNowSource`.
- Hình từng việc: bảng `RestArt` trong `ui/CaveArt.kt`. Nền ngày `cave_day`: sáng dần 05:30–07:00, tối dần 17:00–18:30.
- Ảnh hang vuông theo cùng luật; cảnh ngủ vẽ sẵn chỉ dùng khi trời tối **và** cả hội đều ngủ.
- Chưa thử trên máy thật: độ mượt, chuyển động, tự cập nhật theo phút.

## Đang làm: chạy thử với hội 3 (tên "test")
- Hội 3 đã bật `is_demo: true`. Đã replay `atletico-2026-10-13` → fixture 5, hang 3 đang **OPEN**.
- Thông báo không hiện ngay vì app hoãn khi màn hình tắt / giờ làm / Không làm phiền
  (`PresenceRules`, `DeliveryRules`). Đây là đúng thiết kế, không phải lỗi.
- Bước tiếp: vào hang trong app → `draw-demo` → `win-demo`. Giữ điện thoại sáng màn hình khi chạy.
- **Trước 25/10 23:00 giờ Tokyo (MU–Bournemouth):** đặt hội 3 (và hội 2 nếu còn demo) về `is_demo: false`.
- Trận thật kế tiếp sau đó: MU–Roma 3/11/2026 20:00 GMT (pilot).
- Sau pilot (từ 5/11): bản web cho anh em iPhone, kế hoạch ở `docs/PLAN.md` §9.

## Ảnh hang vuông để chia sẻ (23/10)
**Xong (đã đẩy, commit cuối `38a0b5b`, đều `[skip ci]`):**
- Nút "📸 Ảnh hang" trên màn hang (chỉ khi đang trong hang) → màn xem trước ảnh vuông 1080×1080, nút "⬇ Lưu vào máy"
  (Android 10+, thư mục Ảnh/Vào Hang) và "📤 Chia sẻ" (bảng chia sẻ Android). Không tên, không chữ; màn hang vẫn FLAG_SECURE.
- Lửa cháy = cả hội ngồi quanh lửa; lửa tắt = theo giờ thật (31/12 thay quyết định cũ "cả hội ngủ").
- Code: `android/app/src/main/kotlin/vn/vaohang/ui/CaveSquare.kt` (+ `SquareSheet` trong `Screens.kt`).
  Ảnh Gemini ở `android/app/src/main/assets/square/*.webp` (1080, ~110 KB/ảnh); gốc PNG ở `art/incoming/square/`.
- Cách chọn ảnh (chủ dự án chốt):
  - Hội **≥ 7 người**: luôn dùng ảnh Gemini vẽ sẵn cả cảnh `square_lit_N` / `square_sleep_N`.
  - Hội **1–6 người**: mỗi lần mở chọn **ngẫu nhiên** giữa ảnh vẽ sẵn (nếu có) và cảnh **nhân vật thật** của từng người
    (nền Gemini `square_bg_lit` / `square_bg_out` nếu có, không thì cảnh ghép lớp). Không có nút đổi kiểu, không có câu nhắc (chủ dự án bỏ).
  - Thiếu ảnh nào thì tự dùng cảnh ghép lớp.
- Đã có ảnh: lửa cháy 1–8, lửa tắt 1–7 (ảnh lửa tắt 2: ông hói cởi trần — chủ dự án thích, giữ).
- Màn hang (và cảnh ghép): vòng ngồi đều khoảng cách tới lửa; bóng dưới chân + bóng đổ mềm theo hướng lửa; 7–10 người ngủ không đè nhau.
- Ảnh xem trước mới nhất: `docs/ui-preview/` (8–18 là ảnh vuông).

**Chờ chủ dự án:**
1. **Đẩy nhánh `dem/hoat-dong` và build APK 0.2.0**: APK phải do CI dựng (bản dựng ở máy không có Firebase, cài đè sẽ mất thông báo).
2. Chữ trên nút chưa được duyệt rõ: "📸 Ảnh hang", "⬇ Lưu vào máy" / "✓ Đã lưu", "📤 Chia sẻ".
3. Ảnh còn thiếu (tuỳ chủ dự án làm thêm bằng Gemini, prompt ở `docs/ART_HANDOFF.md` mục 10): lửa tắt 8, lửa cháy 9–10, lửa tắt 9–10
   (dùng câu chia chỗ ngồi "3 sau lửa + 2 trái + 2 phải + …" để Gemini không vẽ thừa người), và 2 ảnh nền trống
   (cách nhanh: bảo Gemini xoá người khỏi `square_lit_1` / `square_sleep_1`). Có ảnh nền thì **đo lại** `BG_FIRE_X`, `BG_FIRE_Y`,
   `BG_FLOOR` trong `CaveSquare.kt` rồi chạy UI preview.
4. Đề xuất chưa trả lời: thêm **4 nhân vật** (đủ 10, không ai trùng trong hội; đổi cách gán nhân vật) — trước 1/11 hoặc sau pilot.
5. ~~Bóng đi theo nhân vật lúc đổi chỗ~~: đã làm 31/12.

Cách xem trước không build APK: đẩy commit có `[skip ci]`, chạy workflow **UI preview** (workflow_dispatch) → ảnh vào `docs/ui-preview/`.

## Lệnh cho người trực (chạy trong Cloud Shell)
Token lấy thẳng từ Cloud Run, không dán tay, không in ra:
```bash
API=https://vaohang-673963989819.asia-northeast1.run.app
ADMIN_TOKEN=$(gcloud run services describe vaohang --region asia-northeast1 --format=export | grep -A1 'name: ADMIN_TOKEN' | sed -n 's/ *value: //p')
H="X-Admin-Token: $ADMIN_TOKEN"
curl -s -H "$H" -H 'content-type: application/json' -X POST $API/v1/admin/groups/3/demo -d '{"is_demo":true}'; echo
curl -s -H "$H" -H 'content-type: application/json' -X POST $API/v1/admin/replay -d '{"scenario":"win-demo","speed":95}'; echo
curl -s -H "$H" -X POST $API/v1/admin/tick; echo
curl -s -H "$H" $API/v1/admin/status; echo
```
Kịch bản replay: `atletico-2026-10-13` (thua), `draw-demo`, `win-demo`. Hội demo chỉ nhận trận replay.
Không chạy lại `deploy/cloudrun.sh` chỉ để lấy token (nó sinh token mới).

Kiểm tra nhanh trong Supabase SQL Editor (không lộ mã FCM):
```sql
select 'fixture' t, id::text, status a, result b, coalesce(processed_at::text,'chưa xử lý') c
  from (select * from fixtures order by id desc limit 3) f
union all
select 'cave', id::text, status, opened_at::text, null from caves where group_id = 3
union all
select 'member', u.id::text || ' ' || u.nickname, gm.status, 'fcm_len=' || coalesce(length(u.fcm_token),0)::text, null
  from group_members gm join users u on u.id = gm.user_id where gm.group_id = 3;
```

## Sổ tay ngắn: làm gì ở đâu

### Cloud Shell (console.cloud.google.com → nút `>_` góc trên phải)
| Việc | Lệnh |
|---|---|
| Nạp token + địa chỉ (đầu mỗi lần mở) | 3 dòng đầu ở mục "Lệnh cho người trực" phía trên |
| Hội thử bật/tắt | `curl -s -H "$H" -H 'content-type: application/json' -X POST $API/v1/admin/groups/<id>/demo -d '{"is_demo":true}'` (`false` để về hội thật) |
| Trận giả lập | `... /v1/admin/replay -d '{"scenario":"<tên>","speed":95}'` → khoảng 1–2 phút sau có kết quả |
| Xử lý ngay, không chờ 1 phút | `curl -s -H "$H" -X POST $API/v1/admin/tick` |
| Xem tình trạng | `curl -s -H "$H" $API/v1/admin/status` (lịch, lỗi nguồn dữ liệu, số hang mở) |
| Lấy lịch MU ngay | `curl -s -H "$H" -X POST $API/v1/admin/schedule/refresh` |
| Nhập kết quả tay khi API lỗi | `curl -s -H "$H" -H 'content-type: application/json' -X POST $API/v1/admin/fixtures/<id>/result -d '{"mu_goals":1,"opp_goals":2}'` |
| Xem log lỗi 30 phút gần nhất | `gcloud logging read 'resource.type="cloud_run_revision" AND resource.labels.service_name="vaohang" AND severity>=WARNING' --limit 10 --freshness 30m --format='value(timestamp,textPayload)'` |
| Lịch gọi tick có chạy không | `gcloud scheduler jobs describe vaohang-tick --location asia-northeast1 --format='value(state,lastAttemptTime,status)'` |
| Cập nhật máy chủ theo code mới | `cd ~/mu-agent && git pull && bash deploy/cloudrun.sh` (hỏi lại chuỗi DB + token football-data, **sinh ADMIN_TOKEN mới**) |

### Supabase (supabase.com → project → SQL Editor)
- Kiểm tra hội / trận / hang / thành viên: câu SQL ở trên (đổi `group_id = 3` nếu cần).
- Danh sách hội: `select id, name, is_demo from groups order by id desc;`
- Chuỗi kết nối cho script deploy: nút **Connect** → **Session pooler**, thay `[YOUR-PASSWORD]` bằng mật khẩu DB.
  Quên mật khẩu: Project Settings → Database → Reset database password (rồi chạy lại deploy).
- Chỉ đọc là chính. Đổi dữ liệu thì dùng lệnh admin ở Cloud Shell, không sửa bảng tay.

### Firebase (console.firebase.google.com)
- Thường **không cần làm gì**: máy chủ gửi thông báo bằng tài khoản `vaohang-run` (quyền FCM do script deploy gắn).
- APK không nhận được thông báo nào (kể cả khi màn hình sáng): kiểm tra secret `GOOGLE_SERVICES_JSON` trong
  GitHub → Settings → Secrets and variables → Actions. File lấy ở Firebase → Project settings → app Android
  `com.vnext.muagent` → tải `google-services.json`. Đổi secret xong thì build lại APK.
- Mã nhận thông báo của từng máy: SQL `fcm_len` > 0 là app đã gửi lên máy chủ.

### GitHub (APK)
- Actions → workflow **CI** → lần chạy mới nhất của nhánh → Artifacts → `vaohang-release-unsigned` (từ 0.2.1).
  APK này **chưa ký**: ký bằng `android/ky-apk.sh` trên máy chủ dự án (cách làm: `android/README.md`). Phiên cloud không ký được.

## Bản web iPhone (31/12/2026, nhánh `dem/web-iphone`, chưa deploy)
Kế hoạch gốc: `docs/PLAN.md` §9. Người dùng mở địa chỉ máy chủ bằng Safari → Chia sẻ → Thêm vào MH chính → mở từ icon → Bật thông báo.

**Đã có**
- Trang ở `server/vaohang/web/`, FastAPI phục vụ ở `/`. JS thuần, không build, không thư viện ngoài.
  Màn: hướng dẫn cài (Safari iOS thường), đăng ký, hội anh em, trong hang, ăn mừng. Chung database với app; mỗi máy là một tài khoản.
- API mới `/v1/web-push` (xem `server/vaohang/api/web_push.py`). API cũ và app Android không đổi.
- Ba bảng mới (`web_push_subscriptions`, `web_push_settings`, `scheduled_pushes`) tự được tạo khi máy chủ khởi động, tự bật RLS.
  Không phải chạy SQL.
- "Báo luôn" hoặc "Để sáng báo" (mặc định, 07:00 giờ của từng người). Để sáng báo thì không nhận lời rủ, câu Zô, nhắc trận.
- Câu thông báo ở `server/vaohang/copy.py`, test so với `NotificationCopy.kt`: đổi câu thì đổi cả hai.
- Lửa tắt thì nhân vật sống theo giờ máy người xem: `web/js/activity.js` chép luật `Activity.kt`, `RestLayout.kt` của nhánh
  `dem/hoat-dong`, test so số mẫu. Đổi luật bên nào thì đổi cả hai.

**Khoá VAPID**
- `deploy/cloudrun.sh` tự lo: đang có khoá thì dùng lại, chưa có thì sinh, không đọc được cấu hình thì dừng.
- **Đừng đổi hay xoá `VAPID_PRIVATE_KEY` trên Cloud Run**: mọi iPhone đã bật sẽ mất thông báo cho tới khi mở lại trang.
- Sinh tay khi cần: `bash -c '. deploy/vapid.sh; new_vapid_key'`. Không commit khoá. Biến môi trường: `server/README.md`.

**Deploy**
1. Đẩy nhánh, đợi CI xanh (có bước chạy trên Postgres), gộp vào nhánh chính.
2. Cloud Shell: `cd ~/mu-agent && git pull && bash deploy/cloudrun.sh` (hỏi lại chuỗi DB và token như mọi lần).
3. Mở `$API/` bằng Safari trên iPhone. Thử với một hội demo: `atletico-2026-10-13` → `draw-demo` → `win-demo`.

**Còn lại**
- Chưa thử trên iPhone thật, Web Push thật qua Apple, Postgres thật, và `cloudrun.sh` với Google Cloud thật.
- Chữ mới trên trang chờ chủ dự án duyệt.
- Chưa nối được app Android và web vào cùng một tài khoản. Xoá icon khỏi màn hình chính là mất tài khoản web.
- Chưa đo tỉ lệ nhận tin Web Push.

Xem bảng nào trong Supabase chưa bật RLS (bảng chưa bật có thể bị đọc bằng khoá công khai; câu này chỉ đọc):
```sql
select relname, relrowsecurity from pg_class
where relnamespace = 'public'::regnamespace and relkind = 'r' order by 2, 1;
```

## Cách làm việc với chủ dự án
- Câu chữ hiển thị cho người dùng (thông báo, nút, màn hình): **đưa bảng cũ → mới để duyệt trước**, chỉ commit/đẩy sau khi đồng ý.
- Không bảo chủ dự án dán token/bí mật vào chat. Phiên cloud không có quyền gcloud hay token admin:
  đưa lệnh để chủ dự án tự chạy trong Cloud Shell / Supabase rồi đọc kết quả họ gửi lại.
- Tránh câu khô cứng, dài dòng; giọng anh em, tự nhiên. Không nêu tên ai đang ở trong hang với người ở ngoài.
