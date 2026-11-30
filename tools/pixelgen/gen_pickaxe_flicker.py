"""重生成「地壳崩坏之镐」基础贴图：镐头 = 与剑刃同款的白色呼吸闪烁（12 帧）。

闪烁参数与傲慢之剑完全一致（取自 tools/pixelgen/gen.py）：
  · 12 帧，frametime 3（≈100ms/帧，1.2 秒一轮）
  · pulse = (1 - cos(2πf/12)) / 2   → 0 → 1 → 0
  · 混合峰值 BLADE_PULSE_PEAK = 0.7
  · 目标白色 (250, 252, 255)
  · 只作用于镐头（上 7 行的非透明像素），并跳过最暗的两级轮廓色，保持剪影清晰

星空部分**不再烘焙进基础贴图**（已由 superbia_pickaxe_stars.png 独立叠加层负责）。
"""
from __future__ import annotations

import json
import math
import zipfile
from pathlib import Path

from PIL import Image

CLIENT = Path(r"C:\Users\wadsqe1234\.gradle\caches\neoformruntime\artifacts\minecraft_1.21.1_client.jar")
A = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\item")
PREV = Path(r"C:\SD\DSH\superbia\tools\pixelgen\out")

SIZE = 16
FRAMES = 12
FRAMETIME = 3
PEAK = 0.7
WHITE = (250, 252, 255)

PALETTE = [
    (16, 22, 34), (30, 40, 58), (46, 60, 84), (68, 86, 116), (96, 120, 156),
    (134, 162, 200), (176, 202, 234), (214, 232, 250), (246, 251, 255),
]


def recolor(img: Image.Image) -> Image.Image:
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    src, dst = img.load(), out.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = src[x, y]
            if a == 0:
                continue
            lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            idx = min(len(PALETTE) - 1, max(0, round(lum ** 0.85 * (len(PALETTE) - 1))))
            dst[x, y] = (*PALETTE[idx], a)
    return out


def main() -> None:
    with zipfile.ZipFile(CLIENT) as z:
        raw = z.read("assets/minecraft/textures/item/netherite_pickaxe.png")
    tmp = PREV / "vanilla_pickaxe_src.png"
    tmp.write_bytes(raw)
    vanilla = Image.open(tmp).convert("RGBA")
    if vanilla.size != (SIZE, SIZE):
        vanilla = vanilla.resize((SIZE, SIZE), Image.NEAREST)

    base = recolor(vanilla)
    bp = base.load()

    # 闪烁范围 = 用户圈选的遮罩（superbia_pickaxe_head_mask.png）**全部格子**，
    # 不再排除最暗两级轮廓 —— 按用户要求覆盖整个镐头。
    mask = Image.open(A / "superbia_pickaxe_head_mask.png").convert("L")
    mk = mask.load()
    head: list[tuple[int, int]] = []
    for y in range(SIZE):
        for x in range(SIZE):
            if mk[x, y] == 0 or bp[x, y][3] == 0:
                continue
            head.append((x, y))
    print("闪烁像素数:", len(head), "/ 镐头总像素:", sum(1 for y in range(7) for x in range(SIZE) if bp[x, y][3] > 0))

    strip = Image.new("RGBA", (SIZE, SIZE * FRAMES), (0, 0, 0, 0))
    for f in range(FRAMES):
        pulse = (1.0 - math.cos(2.0 * math.pi * f / FRAMES)) / 2.0
        frame = base.copy()
        fp = frame.load()
        mix = PEAK * pulse
        for (x, y) in head:
            r, g, b, a = fp[x, y]
            fp[x, y] = (int(r + (WHITE[0] - r) * mix),
                        int(g + (WHITE[1] - g) * mix),
                        int(b + (WHITE[2] - b) * mix), a)
        strip.alpha_composite(frame, (0, f * SIZE))

    strip.save(A / "superbia_pickaxe.png")
    (A / "superbia_pickaxe.png.mcmeta").write_text(json.dumps({
        "animation": {"frametime": FRAMETIME, "interpolate": False,
                      "frames": [{"index": i} for i in range(FRAMES)]}
    }, indent=2) + "\n", encoding="utf-8")

    # 预览 4 帧
    S = 10
    sheet = Image.new("RGBA", (4 * (SIZE * S + 12) + 12, SIZE * S + 34), (30, 32, 40, 255))
    from PIL import ImageDraw
    dr = ImageDraw.Draw(sheet)
    for i, fi in enumerate((0, 3, 6, 9)):
        tile = Image.new("RGBA", (SIZE * S, SIZE * S), (30, 32, 40, 255))
        tile.alpha_composite(strip.crop((0, fi * SIZE, SIZE, fi * SIZE + SIZE))
                             .resize((SIZE * S, SIZE * S), Image.NEAREST))
        x = 12 + i * (SIZE * S + 12)
        dr.text((x, 8), f"frame {fi} pulse={((1 - math.cos(2*math.pi*fi/FRAMES))/2):.2f}", fill=(230, 230, 240, 255))
        sheet.alpha_composite(tile, (x, 22))
    sheet.save(PREV / "pickaxe_flicker_preview.png")
    print("done")


if __name__ == "__main__":
    main()
