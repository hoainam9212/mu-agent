#!/usr/bin/env bash
# Thử deploy/vapid.sh với `gcloud` giả (hàm bash, luôn được gọi trước chương trình thật). Không chạm tới Google Cloud.
set -euo pipefail
. "$(dirname "$0")/vapid.sh"

LIST="" CONFIG="" LIST_FAILS="" DESCRIBE_FAILS=""
gcloud() {
  case "$3" in
    list) [ -z "$LIST_FAILS" ] || return 1; printf '%s' "$LIST" ;;
    describe) [ -z "$DESCRIBE_FAILS" ] || return 1; printf '%s\n' "$CONFIG" ;;
    *) echo "gcloud giả không biết lệnh: $*" >&2; return 99 ;;
  esac
}
fail() { echo "HỎNG: $1"; exit 1; }
running_with() { LIST=vaohang; CONFIG="      containers:
      - env:
        - name: DATABASE_URL
          value: postgresql://x
$1
        - name: FCM_ENABLED
          value: '1'"; }

first="$(vapid_key vaohang tokyo 2>/dev/null)"
[[ "$first" =~ ^[A-Za-z0-9_-]{43}$ ]] || fail "khoá mới sai dạng"
[ "$first" != "$(vapid_key vaohang tokyo 2>/dev/null)" ] || fail "hai lần sinh phải ra hai khoá"

for quote in "" "'" '"'; do
  running_with "        - name: VAPID_PRIVATE_KEY
          value: $quote$first$quote
        - name: VAPID_SUBJECT
          value: https://example.com"
  [ "$(vapid_key vaohang tokyo)" = "$first" ] || fail "deploy lại phải giữ khoá"
done

DESCRIBE_FAILS=1
! vapid_key vaohang tokyo >/dev/null 2>&1 || fail "không đọc được cấu hình thì phải dừng"
DESCRIBE_FAILS="" LIST_FAILS=1
! vapid_key vaohang tokyo >/dev/null 2>&1 || fail "không xem được danh sách thì phải dừng"
LIST_FAILS="" CONFIG=""
! vapid_key vaohang tokyo >/dev/null 2>&1 || fail "cấu hình rỗng thì phải dừng"
running_with "        - name: VAPID_PRIVATE_KEY
          valueFrom:
            secretKeyRef: {}"
! vapid_key vaohang tokyo >/dev/null 2>&1 || fail "có tên mà không có giá trị thì phải dừng"

running_with "        - name: ADMIN_TOKEN
          value: abc"
[ "$(vapid_key vaohang tokyo 2>/dev/null | wc -c)" -eq 43 ] || fail "máy chủ cũ chưa có khoá thì sinh khoá"
echo "vapid.sh: đạt"
