"""
按"剑的材质语言"重制锭 / 四件套图标 / 盔甲穿戴图层。

风格取自剑（`gen.py` 的刀身规则），简化成两条：
  1. **边缘亮**：紧邻透明区的格子走 RIM 渐变（亮冷银），相当于剑的"外围带"；
  2. **内部蓝黑**：其余格子按原版亮度映射到 BLUE_BODY 4 档（越亮越靠中间亮部）。

输入：原版下界合金图标 / 穿戴图层（只借形状与明暗结构，不复制颜色）。
输出：直接写入模组资源。
"""

from __future__ import annotations

import io
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(r"C:\SD\DSH\superbia")
RES_ITEM = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures" / "item"
RES_ARMOR = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures" / "models" / "armor"
OUT = ROOT / "tools" / "pixelgen" / "out"
JAR = ROOT / "build" / "moddev" / "artifacts" / "neoforge-21.1.249-client-extra-aka-minecraft-resources.jar"

ITEMS = {
    "superbia_ingot": "netherite_ingot.png",
    "superbia_helmet": "netherite_helmet.png",
    "superbia_chestplate": "netherite_chestplate.png",
    "superbia_leggings": "netherite_leggings.png",
    "superbia_boots": "netherite_boots.png",
}
LAYERS = {
    "superbia_layer_1.png": "netherite_layer_1.png",
    "superbia_layer_2.png": "netherite_layer_2.png",
}

# 边缘（亮冷银，与剑外围同源）
RIM = [(214, 226, 250), (186, 200, 232), (156, 170, 206)]
# 内部（蓝黑 4 档，由暗到亮）
BODY = [(10, 14, 24), (28, 34, 58), (58, 68, 106), (104, 118, 168)]


def load(kind: str, name: str) -> Image.Image:
    sub = "item" if kind == "item" else "models/armor"
    with zipfile.ZipFile(JAR) as z:
        return Image.open(io.BytesIO(z.read(f"assets/minecraft/textures/{sub}/{name}"))).convert("RGBA")


def recolor(src: Image.Image) -> Image.Image:
    w, h = src.size
    op = src.load()

    # 亮度的归一化范围（只用不透明像素）
    lums = []
    for y in range(h):
        for x in range(w):
            r, g, b, a = op[x, y]
            if a:
                lums.append(0.299 * r + 0.587 * g + 0.114 * b)
    lo = min(lums) if lums else 0.0
    hi = max(lums) if lums else 1.0
    span = max(1.0, hi - lo)

    def is_opaque(x: int, y: int) -> bool:
        return 0 <= x < w and 0 <= y < h and op[x, y][3] > 0

    def is_edge(x: int, y: int) -> bool:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if not is_opaque(x + dx, y + dy):
                return True
        return False

    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    np_ = out.load()
    for y in range(h):
        for x in range(w):
            r, g, b, a = op[x, y]
            if not a:
                continue
            t = ((0.299 * r + 0.587 * g + 0.114 * b) - lo) / span
            if is_edge(x, y):
                col = RIM[min(len(RIM) - 1, int(t * len(RIM)))]
            else:
                col = BODY[min(len(BODY) - 1, int(t * len(BODY)))]
            np_[x, y] = (*col, a)
    return out


def preview(pairs: list[tuple[str, Image.Image, Image.Image]]) -> None:
    CELL, G = 110, 8
    sheet = Image.new("RGBA", (len(pairs) * (2 * CELL + G) + G, CELL + G + 20), (40, 40, 44, 255))
    d = ImageDraw.Draw(sheet)
    for i, (name, ours, van) in enumerate(pairs):
        for j, (im, label) in enumerate(((van, "vanilla"), (ours, name.replace("superbia_", "")))):
            x = G + i * (2 * CELL + G) + j * (CELL + G)
            big = im.resize((CELL, CELL), Image.NEAREST)
            tile = Image.new("RGBA", (CELL, CELL), (40, 40, 44, 255))
            tile.alpha_composite(big)
            sheet.alpha_composite(tile, (x, G + 14))
            d.text((x, 3), label, fill=(235, 235, 240, 255))
    sheet.save(OUT / "material_style_preview.png")
    print("preview ->", OUT / "material_style_preview.png")


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    RES_ITEM.mkdir(parents=True, exist_ok=True)
    RES_ARMOR.mkdir(parents=True, exist_ok=True)

    pairs = []
    for out_name, sample in ITEMS.items():
        van = load("item", sample)
        ours = recolor(van)
        ours.save(RES_ITEM / f"{out_name}.png")
        pairs.append((out_name, ours, van))
        diff = sum(1 for y in range(16) for x in range(16)
                   if (van.getpixel((x, y))[3] > 0) != (ours.getpixel((x, y))[3] > 0))
        print(f"{out_name:22s} <- {sample:24s} 占位差异 {diff}")

    for out_name, sample in LAYERS.items():
        van = load("layer", sample)
        ours = recolor(van)
        ours.save(RES_ARMOR / out_name)
        print(f"{out_name:22s} <- {sample:24s} 尺寸 {van.size} -> {ours.size}")

    preview(pairs)


if __name__ == "__main__":
    main()
