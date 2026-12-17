"""傲慢性胸甲飞行背饰贴图生成器（定稿版，对应美术资源会话 2026-12-18 的最终贴图）。

外观：两片"厚新月弧"翼形（深海军蓝底 + 冷青蓝星点/亮边），翼形只占 64x64 贴图的
左下方 32x32 象限（零厚度盒子的侧面 UV 区域）。

输出：
  src/main/resources/assets/superbia/textures/models/armor/superbia_wings_mask.png
      白色 RGB + alpha 翼形（底面与星空遮罩共用）
  src/main/resources/assets/superbia/textures/models/armor/superbia_wings_glow.png
      亮边/星点（冷青蓝 + 白），加色脉冲层使用
  tools/pixelgen/out/wings_preview.png
      预览：遮罩 / 光晕 / 深色底合成示意（8 倍最近邻）
"""

from __future__ import annotations

import random
from pathlib import Path

from PIL import Image

ROOT = Path(r"C:\SD\DSH\superbia")
TEX = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures" / "models" / "armor"
OUT_PREVIEW = ROOT / "tools" / "pixelgen" / "out"

SIZE = 32
QUAD_X, QUAD_Y = 0, 32   # 64x64 贴图的左下方 32x32 象限

# 翼形 alpha（32x32）。'#' = 不透明；含主体弧与周围 11 个散点。
MASK_ROWS = [
    "................................",
    ".................#..............",
    "............#...###.............",
    "...............#####..#.........",
    "..............#######...........",
    "..............########..........",
    ".............##########.........",
    ".........#..##########..........",
    "............#########...........",
    "............########............",
    ".......#...#########............",
    "........#..########.............",
    "...........########.............",
    "...........########.............",
    "..........########..............",
    "..........########..............",
    ".......#..########..............",
    "..........########..............",
    "..........########..............",
    "...........########.............",
    "...........########.............",
    "........#..########.............",
    ".......#...#########............",
    "............########............",
    "............#########...........",
    ".........#..##########..........",
    ".............##########.........",
    "..............########..........",
    "..............#######...........",
    "...............#####..#.........",
    "............#...###.............",
    ".................#..............",
]

# 亮边贴图（同区域，按像素分类）。
GLOW_PALETTE = {
    "A": (230, 246, 255, 255),   # 轮廓
    "B": (165, 212, 255, 216),   # 散点
    "C": (153, 216, 255, 30),    # 内部淡填充
    "D": (255, 255, 255, 140),   # 散点
    "E": (150, 212, 255, 216),   # 散点
    "F": (255, 255, 255, 216),   # 亮点
    "G": (150, 212, 255, 255),   # 十字星臂
    "H": (255, 255, 255, 255),   # 十字星心
}

GLOW_ROWS = [
    "................................",
    ".................A..............",
    "............B...ACA.............",
    "...............ACCCA..D.........",
    "..............ACCCCCA...........",
    "..............ACCCCCCA..........",
    ".............ACCCCCCCCA.........",
    ".........E..ACCCCFCCCA..........",
    "............ACCCCCCCA...........",
    "............ACCCCCCA............",
    ".......D...ACCCGCCCA............",
    "........E..ACCGHGCA.............",
    "...........ACCCGCCA.............",
    "...........ACCCCCCA.............",
    "..........ACCCCCCA..............",
    "..........ACCCGCCA..............",
    ".......E..ACCGHGCA..............",
    "..........ACCCGCCA..............",
    "..........ACCCCCCA..............",
    "...........ACCCCCCA.............",
    "...........ACCCCCCA.............",
    "........E..ACCCFCCA.............",
    ".......D...ACCCCCCCA............",
    "............ACCCCCCA............",
    "............ACCCCGCCA...........",
    ".........E..ACCCGHGCCA..........",
    ".............ACCCGCCCCA.........",
    "..............ACCCCCCA..........",
    "..............ACCCCCA...........",
    "...............ACCCA..D.........",
    "............B...ACA.............",
    ".................A..............",
]


def build_mask() -> Image.Image:
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(MASK_ROWS):
        for x, ch in enumerate(row):
            px[QUAD_X + x, QUAD_Y + y] = (255, 255, 255, 255 if ch == "#" else 0)
    return img


def build_glow() -> Image.Image:
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(GLOW_ROWS):
        for x, ch in enumerate(row):
            if ch != ".":
                px[QUAD_X + x, QUAD_Y + y] = GLOW_PALETTE[ch]
    return img


def build_preview(mask: Image.Image, glow: Image.Image) -> Image.Image:
    s = 8
    w = SIZE * s
    out = Image.new("RGB", (w * 3 + 16, w), (22, 22, 26))
    m = mask.crop((QUAD_X, QUAD_Y, QUAD_X + SIZE, QUAD_Y + SIZE))
    g = glow.crop((QUAD_X, QUAD_Y, QUAD_X + SIZE, QUAD_Y + SIZE))

    # 1) 遮罩
    p1 = Image.new("RGB", (SIZE, SIZE), (0, 0, 0))
    p1.paste((235, 235, 235), mask=m.getchannel("A"))
    out.paste(p1.resize((w, w), Image.NEAREST), (0, 0))

    # 2) 光晕（加色示意：黑底上贴图颜色）
    p2 = Image.new("RGB", (SIZE, SIZE), (0, 0, 0))
    p2.paste(g.convert("RGB"), mask=g.getchannel("A"))
    out.paste(p2.resize((w, w), Image.NEAREST), (w + 8, 0))

    # 3) 深色底合成：深海军蓝翼面 + 光晕 + 少量示意星点（真实星空由着色器生成）
    bg = Image.new("RGBA", (SIZE, SIZE), (16, 18, 28, 255))
    base = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    base.paste((40, 48, 76, 255), mask=m.getchannel("A"))
    bg.alpha_composite(base)
    bg.alpha_composite(g)
    rnd = random.Random(20261218)
    alpha = m.getchannel("A").load()
    px = bg.load()
    for _ in range(18):
        x, y = rnd.randrange(SIZE), rnd.randrange(SIZE)
        if alpha[x, y] > 0:
            px[x, y] = (235, 240, 255, 255)
    out.paste(bg.convert("RGB").resize((w, w), Image.NEAREST), (w * 2 + 16, 0))
    return out


def main() -> None:
    mask = build_mask()
    glow = build_glow()
    TEX.mkdir(parents=True, exist_ok=True)
    OUT_PREVIEW.mkdir(parents=True, exist_ok=True)
    mask.save(TEX / "superbia_wings_mask.png")
    glow.save(TEX / "superbia_wings_glow.png")
    build_preview(mask, glow).save(OUT_PREVIEW / "wings_preview.png")
    print("written: superbia_wings_mask.png, superbia_wings_glow.png, out/wings_preview.png")


if __name__ == "__main__":
    main()
