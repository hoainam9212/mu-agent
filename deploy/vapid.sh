# Khoá Web Push (VAPID) cho cloudrun.sh. Chỉ định nghĩa hàm, không tự chạy gì.
#
# Đổi khoá là mọi iPhone đã bật thông báo mất tin mà không ai biết. Vì vậy: đang có khoá thì dùng lại,
# chỉ sinh khoá mới khi chắc chắn chưa có, còn không đọc được cấu hình thì dừng.

# Sinh khoá riêng P-256: 32 byte, base64url.
new_vapid_key() {
  # DER kiểu SEC1: 7 byte đầu (30 77 02 01 01 04 20) rồi tới 32 byte khoá.
  local key
  key="$(openssl ecparam -name prime256v1 -genkey -noout -outform DER | tail -c +8 | head -c 32 |
    openssl base64 -A | tr '+/' '-_' | tr -d '=')" || return 1
  [ "${#key}" -eq 43 ] || { echo "Không sinh được khoá VAPID." >&2; return 1; }
  printf '%s' "$key"
}

# vapid_key <dịch vụ> <vùng>: in khoá đang dùng, hoặc khoá mới nếu chưa có. Lỗi thì trả mã khác 0.
vapid_key() {
  local service="$1" region="$2" found config key
  found="$(gcloud run services list --region "$region" --filter="metadata.name=$service" --format='value(metadata.name)')" ||
    { echo "Không xem được danh sách dịch vụ Cloud Run; dừng để khỏi đổi khoá VAPID." >&2; return 1; }
  if [ -n "$found" ]; then
    config="$(gcloud run services describe "$service" --region "$region" --format=export)" && [ -n "$config" ] ||
      { echo "Không đọc được cấu hình máy chủ đang chạy; dừng để khỏi đổi khoá VAPID." >&2; return 1; }
    if grep -q 'name: VAPID_PRIVATE_KEY *$' <<<"$config"; then
      key="$(grep -A1 'name: VAPID_PRIVATE_KEY *$' <<<"$config" | sed -n "s/^ *value: *//p" | tr -d "\"' \r")"
      [ -n "$key" ] || { echo "Có VAPID_PRIVATE_KEY nhưng không đọc được giá trị; dừng để khỏi đổi khoá." >&2; return 1; }
      printf '%s' "$key"
      return 0
    fi
  fi
  echo "(Chưa có khoá VAPID: sinh khoá mới, các lần sau dùng lại khoá này.)" >&2
  new_vapid_key
}
