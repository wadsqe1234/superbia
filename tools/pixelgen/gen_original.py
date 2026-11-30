"""
"完全自主"版剑贴图：剪影与明暗都不再取自原版。

与旧版的差别：
  * **剪影**：4~2 格宽的刀身 + 平口刀尖（不是尖角）、叉形护手（中间留出刀身缺口）、
    菱形剑首 —— 与 vanilla iron_sword 的 alpha 占位不再一致；
  * **明暗**：全部程序化 —— 按「横向分带 s = x + y」+「轴向渐变 t = 沿刃轴归一化」计算，
    不再使用从原版提取的亮度表；
  * 保留：色板、刀身呼吸（12 帧）、剑首宝石闪烁、星空叠加（星空读 mask，自动跟随新剪影）。

输出：textures/item/superbia_sword.png(+mcmeta)、superbia_sword_blade_mask.png
"""

from __future__ import annotations

import json
from pathlib import Path

from PIL import Image

ITEM = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\item")

# 新剪影（第 2 轮：加粗）：B=刀身 G=护手 R=握柄 P=剑首
# 刀身 5 格宽（旧版 3~5 且更细），护手加大，握柄 3 格，剑首菱形
PARTS = [
    "................",
    "...........BBBBB",
    "..........BBBBB.",
    ".........BBBBB..",
    "........BBBBB...",
    ".......BBBBB....",
    "......BBBBB.....",
    ".....BBBBB......",
    "....BBBBB.......",
    "...BBBBB........",
    ".GGGGG..........",
    ".GGGG...........",
    "..GGG...........",
    "...RRR..........",
    "..PPRR..........",
    "..PPP...........",
]

FRAMES = 12
FRAMETIME = 3
PULSE = 0.7

# 色板（与旧版一致的蓝黑体系）
OUTER = [(214, 226, 250), (190, 204, 238), (168, 182, 220), (146, 160, 202),
         (124, 138, 182), (104, 118, 160), (84, 96, 134), (64, 74, 106)]
MIDDLE = (44, 52, 88)
CENTER = (8, 10, 20)
GUARD = [(236, 244, 255), (196, 210, 236), (150, 164, 196), (104, 116, 150)]
GRIP = [(46, 49, 58), (70, 74, 86), (104, 110, 126)]
POMMEL = (150, 164, 196)
GEM = [(206, 184, 255), (120, 96, 190), (52, 44, 80)]


def cells(kind: str) -> list[tuple[int, int]]:
    return [(x, y) for y, row in enumerate(PARTS) for x, ch in enumerate(row) if ch == kind]


def main() -> None:
    blade = cells("B")
    dmax = max(x - y for (x, y) in blade)
    dmin = min(x - y for (x, y) in blade)

    def blade_tone(x: int, y: int) -> tuple[int, int, int]:
        s = x + y
        d = x - y
        # 刀尖两格归外围（与旧版规则一致，但阈值由几何自动算出）
        if d >= dmax - 1:
            return OUTER[0]
        if s == 15:
            return CENTER
        if s in (14, 16):
            return MIDDLE
        t = (d - dmin) / max(1, dmax - dmin)          # 0=近护手, 1=刀尖
        idx = min(len(OUTER) - 1, int((1.0 - t) * len(OUTER)))
        return OUTER[idx]

    def guard_tone(x: int, y: int) -> tuple[int, int, int]:
        # 护手：沿横档方向对称渐变，靠近刀身一侧更亮
        dist = abs((x + y) - 15)
        idx = min(len(GUARD) - 1, dist // 2)
        return GUARD[idx]

    def grip_tone(x: int, y: int) -> tuple[int, int, int]:
        return GRIP[(x + y) % len(GRIP)]

    base: dict[tuple[int, int], tuple[int, int, int]] = {}
    for (x, y) in blade:
        base[(x, y)] = blade_tone(x, y)
    for (x, y) in cells("G"):
        base[(x, y)] = guard_tone(x, y)
    for (x, y) in cells("R"):
        base[(x, y)] = grip_tone(x, y)
    for (x, y) in cells("P"):
        base[(x, y)] = POMMEL

    gem_cell = (2, 15) if (2, 15) in cells("P") else cells("P")[0]

    strip = Image.new("RGBA", (16, 16 * FRAMES), (0, 0, 0, 0))
    for f in range(FRAMES):
        pulse = (1.0 - __import__("math").cos(2.0 * __import__("math").pi * f / FRAMES)) / 2.0
        t = abs(((f % 8) / 8.0) * 2.0 - 1.0)
        gem = GEM[0] if t > 0.66 else (GEM[1] if t > 0.33 else GEM[2])

        frame = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        px = frame.load()
        for (x, y), col in base.items():
            if (x, y) == gem_cell:
                px[x, y] = (*gem, 255)
                continue
            if (x, y) in blade and pulse > 0:
                m = PULSE * pulse
                col = tuple(int(c + (255 - c) * m) for c in col)
            px[x, y] = (*col, 255)
        strip.alpha_composite(frame, (0, f * 16))

    strip.save(ITEM / "superbia_sword.png")
    (ITEM / "superbia_sword.png.mcmeta").write_text(json.dumps(
        {"animation": {"frametime": FRAMETIME, "interpolate": False,
                       "frames": [{"index": i} for i in range(FRAMES)]}}, indent=2) + "\n",
        encoding="utf-8")

    # 遮罩（供星空使用）
    mask = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    mp = mask.load()
    for (x, y) in blade:
        mp[x, y] = (255, 255, 255, 255)
    mask.save(ITEM / "superbia_sword_blade_mask.png")

    print(f"wrote sword ({len(base)} cells, blade={len(blade)}) + mask")


if __name__ == "__main__":
    main()
