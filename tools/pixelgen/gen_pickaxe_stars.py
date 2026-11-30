"""生成「地壳崩坏之镐」镐头星空叠加层（与傲慢之剑同一套渲染管线）。

产出：
  assets/superbia/textures/item/superbia_pickaxe_head_mask.png   16x16 遮罩
  assets/superbia/textures/item/superbia_pickaxe_stars.png       192 x (192*48)，无 mcmeta

设计沿用 gen_stars.py 的经验：
  1. 只画锐利星点（大星加十字星芒），不做星云/外发光；
  2. 缩小后做 alpha 阈值化，避免抗锯齿淡边叠成薄雾；
  3. 沿镐头**横向**流动（镐头是横向长条，纵向流动会很快离开遮罩）；
  4. 横向位移取"整圈数的整数倍"，保证第 48 帧与第 0 帧像素级一致（无缝循环）。
"""
from __future__ import annotations

import math
import random
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(r"C:\SD\DSH\superbia")
ITEM = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures" / "item"

BASE = ITEM / "superbia_pickaxe.png"          # 192 x (16*12) 竖条，取第 0 帧作为形状来源
SIZE = 192
SS = 2
FRAMES = 48
ALPHA_CUT = 110

FAR = [(90, 140, 255), (150, 110, 255), (70, 190, 255)]
NEAR = [(140, 225, 255), (200, 170, 255), (120, 255, 235)]
BIG = [(255, 255, 255), (120, 250, 255), (205, 170, 255)]


def build_head_mask() -> tuple[Image.Image, list[tuple[int, int, int]]]:
    """读取用户圈选的镐头遮罩（16x16），放大后返回遮罩与逐行区间表。"""
    small = Image.open(ITEM / "superbia_pickaxe_head_mask.png").convert("L")
    mask = small.resize((SIZE, SIZE), Image.NEAREST)
    mp = mask.load()
    rows: dict[int, list[int]] = {}
    for y in range(SIZE):
        for x in range(SIZE):
            if mp[x, y] > 0:
                rows.setdefault(y, []).append(x)
    table = [(y, min(xs), max(xs)) for y, xs in sorted(rows.items())]
    return mask, table


def star_blob(d: ImageDraw.ImageDraw, cx: float, cy: float, r: float, color, alpha: int,
              spikes: bool) -> None:
    x, y = cx * SS, cy * SS
    rr = max(0.7, r) * SS
    d.ellipse([x - rr, y - rr, x + rr, y + rr], fill=(*color, alpha))
    if spikes:
        arm = rr * 3.4
        d.line([x - arm, y, x + arm, y], fill=(*color, max(90, alpha // 2)), width=1)
        d.line([x, y - arm, x, y + arm], fill=(*color, max(90, alpha // 2)), width=1)


def main() -> None:
    mask, table = build_head_mask()
    mk = mask.load()
    nrows = len(table)
    print(f"镐头遮罩行数: {nrows}")
    if not table:
        raise SystemExit("镐头遮罩为空，检查 superbia_pickaxe_head_mask.png")

    rng = random.Random(20261201)

    def spawn(n, colors, rmin, rmax, amin, amax, spike=False):
        out = []
        for _ in range(n):
            y, xmin, xmax = table[rng.randrange(nrows)]
            out.append((y, xmin, xmax,
                        rng.random(),                       # 横向相位 0..1
                        rng.choice((-2, -1, 1, 2)),          # 每循环整圈数（正负=方向）
                        rng.uniform(rmin, rmax),
                        colors[rng.randrange(len(colors))],
                        rng.randint(amin, amax),
                        rng.choice((1, 2, 3)),               # 闪烁周期（整圈）
                        rng.random() * math.tau,
                        spike))
        return out

    far = spawn(30, FAR, 0.34, 0.62, 200, 245)
    near = spawn(14, NEAR, 0.62, 1.00, 248, 255)
    big = spawn(4, BIG, 1.00, 1.50, 255, 255, spike=True)

    strip = Image.new("RGBA", (SIZE, SIZE * FRAMES), (0, 0, 0, 0))
    for f in range(FRAMES):
        canvas = Image.new("RGBA", (SIZE * SS, SIZE * SS), (0, 0, 0, 0))
        d = ImageDraw.Draw(canvas)
        for group in (far, near, big):
            for (y, xmin, xmax, phase, loops, r, col, a, tw, ph, spike) in group:
                span = max(1, xmax - xmin)
                t = (phase + loops * f / FRAMES) % 1.0
                x = xmin + t * span
                s = 0.55 + 0.45 * math.sin(math.tau * tw * f / FRAMES + ph)
                star_blob(d, x, y, r, col, int(a * s), spike)

        frame = canvas.resize((SIZE, SIZE), Image.LANCZOS)
        fpx = frame.load()
        for yy in range(SIZE):
            for xx in range(SIZE):
                r, g, b, a = fpx[xx, yy]
                if a < ALPHA_CUT:
                    fpx[xx, yy] = (0, 0, 0, 0)
                else:
                    fpx[xx, yy] = (r, g, b, min(255, int(a * 1.9)))

        out = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
        op = out.load()
        for yy in range(SIZE):
            for xx in range(SIZE):
                if mk[xx, yy]:
                    op[xx, yy] = fpx[xx, yy]
        strip.alpha_composite(out, (0, f * SIZE))

    out_path = ITEM / "superbia_pickaxe_stars.png"
    strip.save(out_path)
    print(f"wrote {out_path}  {strip.width}x{strip.height}")


if __name__ == "__main__":
    main()
