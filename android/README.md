# App Android Vào Hang

- `core/` – logic thuần Kotlin, không cần Android SDK: luật thức/ngủ, giờ báo nhẹ (báo thức / 07:00 / hết giờ làm),
  dòng "Còn kịp ngủ 2 tiếng", nhắc trận đêm, đọc FCM data message, lời thông báo tiếng Việt.
- `app/` – Jetpack Compose: đăng ký + màn đồng ý, hội anh em (mã mời, duyệt), màn hang (FLAG_SECURE, chỉ hiện người
  đang trong hang, vỗ vai, rủ anh em, ra khỏi hang, tắt đèn), màn "RA KHỎI HANG!", nhận FCM (`PushService`),
  báo sáng qua WorkManager, đo "tắt máy sau còi" (`ScreenWatchService`, chỉ khi người dùng đồng ý).

## Build

```bash
cd android
./gradlew -p core test               # test logic (24 test), không cần Android SDK
./gradlew assembleDebug -Pvaohang.serverUrl=https://<máy-chủ>
```

Cần Android SDK (compileSdk 35) và JDK 17+. Muốn nhận thông báo đẩy: tạo Firebase project, tải
`google-services.json` vào `app/` (file này không commit). Thiếu file này app vẫn mở được nhưng không nhận FCM.

Không có Android SDK thì để GitHub Actions build: mỗi lần push, workflow `CI` chạy test `core` và build APK release **chưa ký**,
tải về ở trang của lần chạy, mục Artifacts → `vaohang-release-unsigned`.
Trong Settings → Secrets and variables → Actions của repo:
- secret `GOOGLE_SERVICES_JSON` = nội dung file `google-services.json` → APK nhận được thông báo đẩy;
- variable `VAOHANG_SERVER_URL` = địa chỉ HTTPS của máy chủ → APK trỏ về máy chủ đó.

## Ký APK phát hành

Khoá riêng `android/vaohang.keystore` + `android/keystore.properties` chỉ nằm trên máy chủ dự án (không commit, phải có bản
sao lưu: mất khoá là không ra bản cập nhật cài đè được nữa). Trên máy đó:

```bash
gh run download <run-id> -n vaohang-release-unsigned -D <thư-mục>
android/ky-apk.sh <thư-mục>/app-release-unsigned.apk VaoHang-<phiên-bản>.apk
```

Bản 0.2.0 trở về trước ký bằng `app/debug.keystore` (công khai). Script kèm chứng nhận xoay khoá nên Android 9+ cài đè được,
không mất tài khoản. Android 8 không hỗ trợ xoay khoá, vẫn dùng chữ ký cũ.

Mặc định `vaohang.serverUrl` trỏ về máy chủ pilot trên Cloud Run; thử với máy chủ trên máy tính + emulator: `-Pvaohang.serverUrl=http://10.0.2.2:8000`.
Chỉ địa chỉ này và `localhost` được dùng HTTP thường; pilot phải dùng HTTPS.
