#!/usr/bin/env bash
# Ký APK phát hành bằng khoá riêng (android/vaohang.keystore + android/keystore.properties, không commit).
#   android/ky-apk.sh app-release-unsigned.apk VaoHang-x.y.z.apk
#
# Bản 0.2.0 trở về trước ký bằng app/debug.keystore (công khai trong repo). Để cài đè không mất tài khoản,
# APK kèm "lineage" chứng nhận khoá cũ đã chuyển sang khoá mới:
#   Android 9+ : nhận khoá mới; từ đó APK chỉ có khoá cũ không cài đè lên được nữa.
#   Android 8  : không hỗ trợ xoay khoá, vẫn dùng chữ ký cũ.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
[ $# -eq 2 ] || { sed -n '2,3p' "$0"; exit 2; }
in="$1"; out="$2"
props="${VAOHANG_KEY_PROPS:-$here/keystore.properties}"
prop() { sed -n "s/^$1=//p" "$props" | tr -d '\r'; }
sdk="${ANDROID_HOME:-${LOCALAPPDATA:-$HOME}/Android/Sdk}"
bt="$(ls -d "$sdk"/build-tools/*/ | sort -V | tail -1)"
w() { if command -v cygpath >/dev/null; then cygpath -m "$1"; else printf '%s' "$1"; fi; }
apksigner() { java -jar "$(w "$bt/lib/apksigner.jar")" "$@"; }

new="$(w "$(cd "$(dirname "$props")" && pwd)/$(prop storeFile)")"; alias="$(prop keyAlias)"
export KS_NEW="$(prop storePassword)" KS_OLD=android   # mật khẩu đi qua biến môi trường, không hiện ở dòng lệnh
old="$(w "$here/app/debug.keystore")"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
lineage="$(w "$tmp")/lineage"

# permission phải là true: app tự khai một quyền nội bộ, để false thì Android 9+ từ chối cài đè (DUPLICATE_PERMISSION).

apksigner rotate --out "$lineage" \
  --old-signer --ks "$old" --ks-key-alias androiddebugkey --ks-pass env:KS_OLD \
    --set-installed-data true --set-shared-uid false --set-permission true --set-rollback false --set-auth false \
  --new-signer --ks "$new" --ks-key-alias "$alias" --ks-pass env:KS_NEW
"$bt/zipalign" -f -p 4 "$(w "$in")" "$(w "$tmp")/aligned.apk"
apksigner sign --min-sdk-version 26 --rotation-min-sdk-version 28 --lineage "$lineage" --v4-signing-enabled false \
  --ks "$old" --ks-key-alias androiddebugkey --ks-pass env:KS_OLD \
  --next-signer --ks "$new" --ks-key-alias "$alias" --ks-pass env:KS_NEW \
  --out "$(w "$out")" "$(w "$tmp")/aligned.apk"
apksigner verify --min-sdk-version 28 --print-certs "$(w "$out")"
