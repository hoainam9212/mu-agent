"""Ghép ba ảnh bãi cỏ trước cửa hang vào app Android và bản web.

  python3 android/tools/art/outside.py art/incoming/outside

Cần outside_day.png, outside_night.png, outside_ajar.png trong thư mục đó. Kéo về 1536x2752, lưu WebP ở cả hai nơi,
và báo nếu ảnh sai tỉ lệ hoặc ba ảnh không cùng khung hình.
"""

import pathlib
import sys

import numpy as np
from PIL import Image, ImageFilter

ROOT = pathlib.Path(__file__).resolve().parents[3]
OUT = [ROOT / "android/app/src/main/res/drawable-nodpi", ROOT / "server/vaohang/web/img"]
SIZE = (1536, 2752)
NAMES = ("outside_day", "outside_night", "outside_ajar")


def edges(im: Image.Image) -> np.ndarray:
    """Nét vẽ của ảnh, không phụ thuộc sáng tối: chia cho độ tương phản quanh đó."""
    small = np.asarray(im.convert("L").resize((384, 688)).filter(ImageFilter.FIND_EDGES), dtype=float)[4:-4, 4:-4]
    around = np.asarray(Image.fromarray(np.clip(small, 0, 255).astype("uint8")).filter(ImageFilter.BoxBlur(12)), dtype=float)
    e = small / (around + 4)
    return (e - e.mean()) / (e.std() + 1e-6)


def shift(a: np.ndarray, b: np.ndarray) -> tuple[int, int]:
    """b lệch a bao nhiêu điểm (trên ảnh 1536 px), tính bằng tương quan chéo."""
    corr = np.fft.ifft2(np.fft.fft2(b) * np.conj(np.fft.fft2(a))).real
    y, x = np.unravel_index(corr.argmax(), corr.shape)
    h, w = corr.shape
    return int((x + w // 2) % w - w // 2) * 4, int((y + h // 2) % h - h // 2) * 4


def main() -> int:
    src = pathlib.Path(sys.argv[1])
    images, bad = {}, False
    for name in NAMES:
        im = Image.open(src / f"{name}.png").convert("RGB")
        ratio = im.width / im.height
        if abs(ratio - SIZE[0] / SIZE[1]) > 0.02:
            bad = True
            print(f"SAI TỈ LỆ {name}: {im.width}x{im.height}, cần dọc 9:16")
        images[name] = im.resize(SIZE, Image.LANCZOS)
    base = edges(images["outside_day"])
    for name in NAMES[1:]:
        dx, dy = shift(base, edges(images[name]))
        ok = abs(dx) <= 8 and abs(dy) <= 8
        bad |= not ok
        print(f"{'ok' if ok else 'LỆCH KHUNG'} {name}: lệch {dx}, {dy} px so với outside_day")
    if bad and "--force" not in sys.argv:
        print("Chưa ghép. Bảo Gemini vẽ lại, hoặc thêm --force nếu nhìn bằng mắt thấy ổn.")
        return 1
    for name, im in images.items():
        for out in OUT:
            im.save(out / f"{name}.webp", quality=82, method=6)
    print("Đã ghép. Chạy workflow UI preview để xem trên Android.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
