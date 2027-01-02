# Đánh giá trải nghiệm (31/12/2026, bản 0.2.2)

Cách làm: chạy máy chủ tạm với trận giả lập, đi hết các luồng trên bản web bằng Chromium giả lập iPhone (390×844 và 375×667).
Android xem qua ảnh Paparazzi và code.

**Bản 0.2.3 đã làm năm việc ở mục 1** (dòng 1–6 của bảng). **Bản 0.2.4 đã làm dòng 7–17.** Mục 4 còn chờ chủ dự án quyết.

## 1. Năm việc đáng làm nhất

1. **Màn chính tự cập nhật, và báo cho chủ hội khi có người xin vào.** Hiện chủ hội không hề biết có người đang chờ, người xin cũng không
   biết mình đã được duyệt, trừ khi tự bấm ↻ hoặc mở lại app. Phần tự cập nhật nhỏ; phần thông báo cần một câu mới, phải duyệt.
2. **"Rủ anh em" đừng mất lượt khi không gọi được ai.** Bản web mặc định "Để sáng báo" nên phần lớn lời rủ tới iPhone không gọi được ai,
   app lại nói "đều đang ngủ cả rồi" và khoá nút cả trận.
3. **Lời mời có link và mang sẵn mã.** Android gửi mã mà không có link nào. Web có link nhưng người nhận vẫn phải tự nhớ và gõ mã sau khi cài.
4. **Mở app khi mạng chậm hoặc mất mạng: đừng để màn đen.** Hiện hội đã lưu từ lần trước và một nút "Thử lại".
5. **Màn chính của người mới: Tạo hội / Nhập mã lên trên, thẻ thông báo xuống dưới** cho tới khi có hội. Chỉ đổi thứ tự, không thêm chữ.

## 2. Bảng đầy đủ

Mức: **chặn** (không đi tiếp được nếu không ai chỉ), **khó chịu**, **nhỏ**. Ảnh ở `docs/ui-preview/`.

| # | Vấn đề | Luồng, màn | Bằng chứng | Mức | Đề xuất | Công | Sửa ở |
|---|---|---|---|---|---|---|---|
| 1 | Người xin vào không hiện ra, người được duyệt không biết. Đợi 16 giây màn chính vẫn cũ | Xin vào, duyệt | `web-ux-2-xin-vao-duyet.jpg`; `web/js/app.js:213` chỉ tải lại khi ở trong hang; `services/groups.py:46` không gửi tin | chặn | Màn chính tải lại mỗi 15 giây khi đang mở; báo cho chủ hội khi có người xin | nhỏ (tự tải), vừa (thông báo) | cả ba |
| 2 | Rủ không tới ai vẫn tính là đã rủ; lý do "đang ngủ" có thể sai (họ chọn "Để sáng báo" hoặc chưa bật thông báo) | Trong hang | `web-ux-3-ru-anh-em.jpg`; `services/cave.py:246`; `services/push_schedule.py:35` | khó chịu | Không gọi được ai thì không trừ lượt; đổi câu | nhỏ | máy chủ, chữ ở Android và web |
| 3 | Lời mời từ Android không có link | Gửi mã mời | `Screens.kt:535` | chặn | Thêm địa chỉ trang tải vào lời mời | nhỏ | Android |
| 4 | Link web không mang mã; qua bước cài là phải quay lại tin nhắn tìm mã | Gửi mã mời | `web/js/app.js:108` | khó chịu | Link kèm mã; màn hướng dẫn cài hiện lại mã đó. Safari và app trên màn hình chính không chung bộ nhớ nên chưa tự điền được | vừa | web |
| 5 | Máy chủ chậm: chỉ có vạch 2 px, dưới là nền đen. Mất mạng: bấm OK xong còn màn trống, không có gì để thử lại ngoài ↻ | Mở app | `web-ux-4-mang.jpg` | khó chịu | Hiện danh sách lần trước; khung hội mờ khi đang tải; nút "Thử lại" | vừa | web, Android |
| 6 | Người mới thấy thẻ thông báo to nhất, chưa rõ thông báo gì; việc cần làm (tạo hội, nhập mã) nằm dưới | Lần đầu | `web-ux-1-nguoi-moi.jpg` | khó chịu | Chưa có hội thì đưa hai nút lên đầu, ẩn thẻ thông báo tới khi có hội | nhỏ | web |
| 7 | Hang đóng nhưng không nơi nào nói khi nào mở. Người mới không biết đang chờ MU thua | Màn chính, hang đóng | `web-ux-1-nguoi-moi.jpg` ảnh 4; `29-homeClosedDay.jpg` | khó chịu | Dùng hình: ở thẻ trận tới, "MU thua → 🔥" cạnh cửa hang. Cần duyệt | nhỏ | web, Android |
| 8 | Màn hình nhỏ: bong bóng câu Zô đè lên nút "Zô!" | Trong hang | `web-ux-5-bong-bong-man-nho.jpg` | khó chịu | Màn thấp thì nâng đống lửa hoặc giới hạn bong bóng phía trước | nhỏ | web |
| 9 | Mất mạng trong hang không có dấu hiệu, đồng hồ vẫn chạy như thường | Trong hang | `web-ux-4-mang.jpg` ảnh 4; `web/js/app.js:147` | nhỏ | Làm mờ đống lửa hoặc hiện biểu tượng mất mạng sau hai lần tải hỏng | nhỏ | web, Android |
| 10 | Người chưa vào không thấy tỷ số ở cửa hang | Cửa hang | `web-ux-6-cua-hang.jpg` ảnh 1; `services/cave.py:318` | nhỏ | Trả tỷ số cho cả người chưa vào | nhỏ | máy chủ |
| 11 | Trong hang nhân vật không có tên; hội đông khó biết ai là ai | Trong hang | `7-caveFullCrew.jpg` | nhỏ | Chạm vào nhân vật thì hiện tên vài giây | vừa | web, Android |
| 12 | Chủ hội chỉ duyệt được, không từ chối được; người lạ nằm mãi trong thẻ | Duyệt | `web/js/screens.js:129` | khó chịu | Nút từ chối nhỏ cạnh "Duyệt" | vừa | cả ba |
| 13 | Không đổi được biệt danh, dù máy chủ có sẵn API | Màn chính | `api/routes.py:90` | nhỏ | Chạm vào "Chào Nam" để đổi, dùng lại hộp nhập | nhỏ | web, Android |
| 14 | Hai người trùng biệt danh thì câu Zô hiện nhầm đầu người kia | Trong hang | `web/js/scene.js:91` ghép câu theo tên | nhỏ | Máy chủ trả thêm id người gửi | nhỏ | cả ba |
| 15 | Hướng dẫn cài: đang ở Safari vẫn thấy bước 1 "Mở bằng Safari"; hình 📤 không giống nút Chia sẻ của iPhone | Cài | `web-ux-1-nguoi-moi.jpg` ảnh 1; `web/js/screens.js:33` | khó chịu | Đang ở Safari thì bỏ bước 1; vẽ đúng hình nút Chia sẻ | nhỏ | web |
| 16 | "còn 1 ngày" khi thực ra còn gần 48 giờ | Thẻ trận tới | `web/js/screens.js:64` | nhỏ | Đếm theo ngày trên lịch | nhỏ | web, Android |
| 17 | Lần mở đầu của màn chính tải khoảng 420 KB, trong đó 345 KB là phông; máy chủ không nén | Mở lần đầu | Đo bằng trình duyệt; `web/app.css:2` | nhỏ | Đổi phông sang WOFF2, bật nén gzip | nhỏ | web, máy chủ |

## 3. Đang tốt, nên giữ

- Cảnh hang: lửa cháy, lửa tắt, ăn mừng khác nhau rõ, không cần đọc chữ cũng hiểu.
- Trong hang mỗi lúc chỉ có một nút chính, nằm dưới đáy, bấm được bằng một tay.
- Mọi nút đo được ở các màn đã thử đều cao và rộng từ 44 px. Chữ phụ trên thẻ đạt tương phản 5,5:1, chữ trắng trên nút đỏ 4,9:1.
- Câu Zô chọn sẵn, ít chữ, đúng giọng anh em. Ra khỏi hang lặng lẽ.
- Thông báo bị chặn thì thẻ chỉ đúng đường vào Cài đặt.

## 4. Quyết định đã chốt, nên xem lại

- **Mặc định "Để sáng báo" trên web.** Lý do chọn (không đánh thức ai) vẫn đúng, nhưng người bật thông báo mà không để ý sẽ không nhận được
  gì lúc hang vừa mở, và không ai rủ được họ. Gợi ý: không chọn sẵn, bắt chạm một trong hai rồi mới bật được.

## 5. Chưa kiểm được, cần máy thật

- Cài lên màn hình chính, xin quyền và nhận thông báo trên iPhone (ở đây chỉ giả lập câu trả lời).
- Bàn phím iPhone có che hộp nhập không, tai thỏ và thanh dưới, VoiceOver và TalkBack.
- Thời gian mở đầu khi máy chủ Cloud Run đang ngủ (`deploy/cloudrun.sh:76` để tối thiểu 0 máy).
- Độ sáng, độ đọc được trong phòng tối; độ mượt trên máy cũ.
