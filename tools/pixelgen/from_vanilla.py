"""
按"原版下界合金图标"为样板，生成 Superbia 的锭与四件套盔甲图标。

做法（与剑同一套思路）：
  * 剪影：直接沿用原版贴图的 alpha 占位（逐像素对齐，不做外描边）；
  * 明暗：读原版每一格的亮度，按**分位**映射到我们寰宇色阶的 5 档
    （分位映射保证暗部/亮部都用满，不会因为下界合金本身很暗而糊成一团）；
  * 颜色：全部换成寰宇蓝紫色系，不含金。

用法：
  python from_vanilla.py            # 生成 + 写入模组资源
  python from_vanilla.py --preview  # 只出对比图，不写资源
"""

from __future__ import annotations

import argparse
import io
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
RES_ITEM = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures" / "item"
OUT = HERE / "out"

JAR = ROOT / "build" / "moddev" / "artifacts" / "neoforge-21.1.249-client-extra-aka-minecraft-resources.jar"

# 我们的输出名 -> 原版样板文件
SAMPLES = {
    "superbia_ingot": "netherite_ingot.png",
    "superbia_helmet": "netherite_helmet.png",
    "superbia_chestplate": "netherite_chestplate.png",
    "superbia_leggings": "netherite_leggings.png",
    "superbia_boots": "netherite_boots.png",
}

# 寰宇色阶（1=最暗 … 5=最亮），蓝紫冷色系。
RAMP = [
    (10, 12, 20),
    (20, 26, 44),
    (34, 42, 74),
    (64, 76, 124),
    (138, 158, 208),
]
# 亮度映射的 gamma：>1 把中间调压暗，只有真正的亮点才到最亮档
GAMMA = 1.55


def load_vanilla(name: str) -> Image.Image:
    with zipfile.ZipFile(JAR) as z:
        data = z.read(f"assets/minecraft/textures/item/{name}")
    return Image.open(io.BytesIO(data)).convert("RGBA")


def recolor(src: Image.Image) -> Image.Image:
    """把原版图标重着色到我们的色阶。

    映射方式：亮度归一化到 0..1，再用 gamma 压低中间调（GAMMA > 1），
    这样只有原图真正的亮点才落到最亮档——分位映射会把 20% 的格子都推到最亮，整体发白。
    剪影（alpha）原样保留。
    """
    w, h = src.size
    px = src.load()
    cells = []
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            cells.append((0.299 * r + 0.587 * g + 0.114 * b, x, y))
    if not cells:
        return Image.new("RGBA", (w, h), (0, 0, 0, 0))

    lo = min(c[0] for c in cells)
    hi = max(c[0] for c in cells)
    span = max(1.0, hi - lo)

    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    op = out.load()
    for lum, x, y in cells:
        t = ((lum - lo) / span) ** GAMMA
        level = max(0, min(len(RAMP) - 1, round(t * (len(RAMP) - 1))))
        op[x, y] = (*RAMP[level], 255)
    return out


def preview(pairs: list[tuple[str, Image.Image, Image.Image]]) -> None:
    CELL, G = 128, 10
    sheet = Image.new("RGBA", (len(pairs) * (2 * CELL + G) + G, CELL + G + 22), (40, 40, 44, 255))
    d = ImageDraw.Draw(sheet)
    for i, (name, ours, van) in enumerate(pairs):
        for j, (im, label) in enumerate(((van, "vanilla"), (ours, name.replace("superbia_", "")))):
            x = G + i * (2 * CELL + G) + j * (CELL + G)
            big = im.resize((CELL, CELL), Image.NEAREST)
            bg = Image.new("RGBA", (CELL, CELL), (40, 40, 44, 255))
            bg.alpha_composite(big)
            sheet.alpha_composite(bg, (x, G + 16))
            d.text((x, 4), label, fill=(235, 235, 240, 255))
    sheet.save(OUT / "ingot_armor_preview.png")
    print("preview ->", OUT / "ingot_armor_preview.png")


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--preview", action="store_true", help="只出对比图，不写资源")
    args = ap.parse_args()

    OUT.mkdir(parents=True, exist_ok=True)
    RES_ITEM.mkdir(parents=True, exist_ok=True)

    pairs = []
    for out_name, sample in SAMPLES.items():
        van = load_vanilla(sample)
        ours = recolor(van)
        pairs.append((out_name, ours, van))
        if not args.preview:
            ours.save(RES_ITEM / f"{out_name}.png")
        # 占位自检：alpha 必须与原版逐格一致
        vp, op = van.load(), ours.load()
        diff = [(x, y) for y in range(16) for x in range(16) if (vp[x, y][3] > 0) != (op[x, y][3] > 0)]
        print(f"{out_name:20s} <- {sample:26s} 占位差异 {len(diff)}")

    preview(pairs)
    if not args.preview:
        print(f"已写入 {RES_ITEM}")


if __name__ == "__main__":
    main()
