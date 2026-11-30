"""通用：按给定遮罩生成星空叠加层（供镐/斧复用）。"""
from __future__ import annotations

import math
import random
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(r"C:\SD\DSH\superbia")
ITEM = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures" / "item"

SIZE = 192
SS = 2
FRAMES = 48
ALPHA_CUT = 110

FAR = [(90, 140, 255), (150, 110, 255), (70, 190, 255)]
NEAR = [(140, 225, 255), (200, 170, 255), (120, 255, 235)]
BIG = [(255, 255, 255), (120, 250, 255), (205, 170, 255)]


def build_mask(mask_path: Path):
    small = Image.open(mask_path).convert("L")
    mask = small.resize((SIZE, SIZE), Image.NEAREST)
    mp = mask.load()
    rows: dict[int, list[int]] = {}
    for y in range(SIZE):
        for x in range(SIZE):
            if mp[x, y] > 0:
                rows.setdefault(y, []).append(x)
    return mask, [(y, min(xs), max(xs)) for y, xs in sorted(rows.items())]


def star_blob(d: ImageDraw.ImageDraw, cx: float, cy: float, r: float, color, alpha: int,
              spikes: bool) -> None:
    x, y = cx * SS, cy * SS
    rr = max(0.7, r) * SS
    d.ellipse([x - rr, y - rr, x + rr, y + rr], fill=(*color, alpha))
    if spikes:
        arm = rr * 3.4
        d.line([x - arm, y, x + arm, y], fill=(*color, max(90, alpha // 2)), width=1)
        d.line([x, y - arm, x, y + arm], fill=(*color, max(90, alpha // 2)), width=1)


def generate(mask_path: Path, out_path: Path, seed: int,
             far_n: int = 30, near_n: int = 14, big_n: int = 4) -> None:
    mask, table = build_mask(mask_path)
    mk = mask.load()
    nrows = len(table)
    if not table:
        raise SystemExit(f"遮罩为空: {mask_path}")
    rng = random.Random(seed)

    def spawn(n, colors, rmin, rmax, amin, amax, spike=False):
        out = []
        for _ in range(n):
            y, xmin, xmax = table[rng.randrange(nrows)]
            out.append((y, xmin, xmax, rng.random(), rng.choice((-2, -1, 1, 2)),
                        rng.uniform(rmin, rmax), colors[rng.randrange(len(colors))],
                        rng.randint(amin, amax), rng.choice((1, 2, 3)),
                        rng.random() * math.tau, spike))
        return out

    far = spawn(far_n, FAR, 0.34, 0.62, 200, 245)
    near = spawn(near_n, NEAR, 0.62, 1.00, 248, 255)
    big = spawn(big_n, BIG, 1.00, 1.50, 255, 255, spike=True)

    strip = Image.new("RGBA", (SIZE, SIZE * FRAMES), (0, 0, 0, 0))
    for f in range(FRAMES):
        canvas = Image.new("RGBA", (SIZE * SS, SIZE * SS), (0, 0, 0, 0))
        d = ImageDraw.Draw(canvas)
        for group in (far, near, big):
            for (y, xmin, xmax, phase, loops, r, col, a, tw, ph, spike) in group:
                span = max(1, xmax - xmin)
                x = xmin + ((phase + loops * f / FRAMES) % 1.0) * span
                s = 0.55 + 0.45 * math.sin(math.tau * tw * f / FRAMES + ph)
                star_blob(d, x, y, r, col, int(a * s), spike)

        frame = canvas.resize((SIZE, SIZE), Image.LANCZOS)
        fpx = frame.load()
        for yy in range(SIZE):
            for xx in range(SIZE):
                r, g, b, a = fpx[xx, yy]
                fpx[xx, yy] = (0, 0, 0, 0) if a < ALPHA_CUT else (r, g, b, min(255, int(a * 1.9)))

        out = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
        op = out.load()
        for yy in range(SIZE):
            for xx in range(SIZE):
                if mk[xx, yy]:
                    op[xx, yy] = fpx[xx, yy]
        strip.alpha_composite(out, (0, f * SIZE))

    strip.save(out_path)
    print(f"wrote {out_path.name}  {strip.width}x{strip.height}  rows={nrows}")


if __name__ == "__main__":
    generate(ITEM / "superbia_pickaxe_head_mask.png", ITEM / "superbia_pickaxe_stars.png", 20261201)
    generate(ITEM / "superbia_axe_head_mask.png", ITEM / "superbia_axe_stars.png", 20261202,
             far_n=26, near_n=12, big_n=4)
