"""量用户截图里 GUI 的实际位置，反推 GUI scale 与裁剪量。

原理：背景图最外圈是金色边框 (201,162,39) 与内圈 (107,78,18)。
找到这些颜色构成的矩形边界，就能算出：
  * 贴图在屏幕上被画了多大（=> GUI scale）
  * 相对于窗口是否超出（=> 被裁多少）
  * 网格的实际间距（=> 槽位与格子是否真的错位）
"""

import sys
from collections import Counter
from pathlib import Path

from PIL import Image

GOLD = (201, 162, 39)
GOLD_DIM = (107, 78, 18)


def close(c, target, tol=26):
    return all(abs(c[i] - target[i]) <= tol for i in range(3))


def main() -> None:
    path = Path(sys.argv[1])
    img = Image.open(path).convert("RGB")
    w, h = img.size
    px = img.load()
    print(f"image: {w}x{h}")

    # 金色像素的包围盒 = 背景图外框
    xs, ys = [], []
    for y in range(0, h, 2):
        for x in range(0, w, 2):
            if close(px[x, y], GOLD, 30):
                xs.append(x)
                ys.append(y)
    if not xs:
        print("no gold pixels found")
        return
    left, right = min(xs), max(xs)
    top, bottom = min(ys), max(ys)
    print(f"gold bbox: x {left}..{right} (w={right-left+1})   y {top}..{bottom} (h={bottom-top+1})")

    # 沿一条水平线统计金色竖线的 x 位置，得到格距
    probe_y = top + (bottom - top) // 3
    runs = []
    in_run = False
    for x in range(left - 5, min(right + 6, w)):
        g = close(px[x, probe_y], GOLD, 30)
        if g and not in_run:
            runs.append(x)
            in_run = True
        elif not g:
            in_run = False
    diffs = Counter(runs[i + 1] - runs[i] for i in range(len(runs) - 1))
    print(f"vertical gold lines at y={probe_y}: {len(runs)} lines")
    print(f"most common spacing: {diffs.most_common(5)}")

    if len(runs) > 2:
        pitch = diffs.most_common(1)[0][0]
        print(f"measured pitch ~ {pitch}px  => GUI scale ~ {pitch / 18:.2f}")

    # 窗口尺寸已知（截图即窗口），算背景图逻辑尺寸在屏幕上的期望高度
    print(f"window: {w}x{h}")
    for scale in (2, 3, 4, 5, 6):
        need_w, need_h = 218 * scale, 274 * scale
        fits = "fits" if (need_w <= w and need_h <= h) else "CLIPPED"
        print(f"  GUI scale {scale}: bg {need_w}x{need_h} -> {fits} (overflow y={max(0, need_h - h)}px)")


if __name__ == "__main__":
    main()
