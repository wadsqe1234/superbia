"""
刀身星空贴图生成器（沿刃轴流动 + 均匀密度 + 无缝循环）。

关键设计（都是踩出来的）：
  1. **不做星云、不做外发光**：两者在 64x64 里会被遮罩裁成方块或形成大片薄雾，
     观感像"透明玻璃"。只保留锐利星点（大星加十字星芒）。
  2. **缩图后做 alpha 阈值化**：LANCZOS 的抗锯齿淡边（alpha 1~64）上百颗叠起来就是薄雾。
  3. **沿刃轴移动**，而不是竖直移动：刀身是斜带，竖直移动会让星星很快移出带子
     （表现为"一波过去、空一阵"）。沿刃轴移动则永远留在带内，密度恒定。
  4. **按行均匀分层**取点：任何时刻星点分布都均匀。
  5. **无缝循环**：位移为行数的整数倍、闪烁周期取整数。

输出：textures/item/superbia_sword_stars.png   64 x (64*48)，无 mcmeta
"""

from __future__ import annotations

import math
import random
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(r"C:\SD\DSH\superbia")
ITEM = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures" / "item"
MASK = ITEM / "superbia_sword_blade_mask.png"

SIZE = 192            # 越大星点越细腻（游戏内最近邻过滤，64 会显得块状）
SS = 2                # 超采样倍数：SIZE*SS 保持 256，生成速度不变
FRAMES = 48
ALPHA_CUT = 110     # 更高的阈值：把半透明星点也清掉，星点更实

FAR = [(90, 140, 255), (150, 110, 255), (70, 190, 255)]
NEAR = [(140, 225, 255), (200, 170, 255), (120, 255, 235)]
BIG = [(255, 255, 255), (120, 250, 255), (205, 170, 255)]


def build_mask() -> tuple[Image.Image, list[tuple[int, int, int]]]:
    """返回 mask 与"逐行区间"表 [(y, xmin, xmax), ...]（只含有遮罩的行）。"""
    m = Image.open(MASK).convert("RGBA").resize((SIZE, SIZE), Image.NEAREST)
    out = Image.new("L", (SIZE, SIZE), 0)
    op, mp = out.load(), m.load()
    rows: dict[int, list[int]] = {}
    for y in range(SIZE):
        for x in range(SIZE):
            if mp[x, y][3] > 0:
                op[x, y] = 255
                rows.setdefault(y, []).append(x)
    table = [(y, min(xs), max(xs)) for y, xs in sorted(rows.items())]
    return out, table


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
    mask, table = build_mask()
    mk = mask.load()
    rng = random.Random(20261124)
    nrows = len(table)
    print(f"mask rows: {nrows}")

    def spawn(n, colors, rmin, rmax, amin, amax, spike=False):
        """按行均匀分层：第 i 颗星落在第 i*(nrows/n) 行附近，lateral 随机。"""
        out = []
        band = nrows / n
        for i in range(n):
            row_idx = (i * band + rng.random() * band) % nrows
            # 速度：整行为单位，取 1 或 2 个"整圈"，保证无缝循环
            k = rng.choice((1, 2)) * nrows
            out.append((row_idx, rng.random(),                # 行位置、横向位置 0..1
                        rng.uniform(rmin, rmax),
                        k,
                        colors[rng.randrange(len(colors))],
                        rng.randint(amin, amax),
                        rng.choice((1, 2, 3)),
                        rng.random() * math.tau,
                        spike))
        return out

    far = spawn(52, FAR, 0.34, 0.62, 200, 245)
    near = spawn(18, NEAR, 0.62, 1.00, 248, 255)
    big = spawn(6, BIG, 1.00, 1.50, 255, 255, spike=True)

    strip = Image.new("RGBA", (SIZE, SIZE * FRAMES), (0, 0, 0, 0))
    for f in range(FRAMES):
        canvas = Image.new("RGBA", (SIZE * SS, SIZE * SS), (0, 0, 0, 0))
        d = ImageDraw.Draw(canvas)
        for group in (far, near, big):
            for (row_idx, lat, r, k, col, a, tw, ph, spike) in group:
                # 沿刃轴推进：行索引前进，列取该行的遮罩区间
                idx = (row_idx + f * k / FRAMES) % nrows
                y, xmin, xmax = table[int(idx)]
                x = xmin + lat * (xmax - xmin)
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

    out_path = ITEM / "superbia_sword_stars.png"
    strip.save(out_path)
    print(f"wrote {out_path}  {SIZE}x{SIZE * FRAMES}  far={len(far)} near={len(near)} big={len(big)}")


if __name__ == "__main__":
    main()
