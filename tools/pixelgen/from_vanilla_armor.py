"""
按"原版下界合金穿戴图层"为样板，生成 Superbia 的盔甲穿戴贴图（64x32）。

  * layer_1：头盔 + 胸甲 + 靴子（原版 netherite_layer_1.png）
  * layer_2：护腿（原版 netherite_layer_2.png）

做法与物品图标一致：沿用原版 alpha 占位，逐格亮度归一化 + gamma 压缩后映射到寰宇色阶。
注意：穿戴图的分辨率与 UV 是"模型约定"，**不能改尺寸**（必须保持 64x32），只能改颜色。

用法：
  python from_vanilla_armor.py            # 生成并写入模组资源
  python from_vanilla_armor.py --preview  # 只出对比图
"""

from __future__ import annotations

import argparse
import io
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
RES = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures" / "models" / "armor"
OUT = HERE / "out"
JAR = ROOT / "build" / "moddev" / "artifacts" / "neoforge-21.1.249-client-extra-aka-minecraft-resources.jar"

SAMPLES = {
    "superbia_layer_1.png": "netherite_layer_1.png",
    "superbia_layer_2.png": "netherite_layer_2.png",
}

RAMP = [
    (10, 12, 20),
    (20, 26, 44),
    (34, 42, 74),
    (64, 76, 124),
    (138, 158, 208),
]
GAMMA = 1.55


def load(name: str) -> Image.Image:
    with zipfile.ZipFile(JAR) as z:
        data = z.read(f"assets/minecraft/textures/models/armor/{name}")
    return Image.open(io.BytesIO(data)).convert("RGBA")


def recolor(src: Image.Image) -> Image.Image:
    w, h = src.size
    px = src.load()
    cells = []
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            cells.append((0.299 * r + 0.587 * g + 0.114 * b, x, y))
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    if not cells:
        return out
    lo = min(c[0] for c in cells)
    hi = max(c[0] for c in cells)
    span = max(1.0, hi - lo)
    op = out.load()
    for lum, x, y in cells:
        t = ((lum - lo) / span) ** GAMMA
        level = max(0, min(len(RAMP) - 1, round(t * (len(RAMP) - 1))))
        op[x, y] = (*RAMP[level], 255)
    return out


def preview(pairs: list[tuple[str, Image.Image, Image.Image]]) -> None:
    S = 6   # 放大倍数（原图 64x32）
    sheet = Image.new("RGBA", (2 * 64 * S + 30, len(pairs) * (32 * S + 24) + 12), (40, 40, 44, 255))
    d = ImageDraw.Draw(sheet)
    for row, (name, ours, van) in enumerate(pairs):
        top = 12 + row * (32 * S + 24)
        d.text((10, top - 8), name, fill=(235, 235, 240, 255))
        for col, (im, label) in enumerate(((van, "vanilla"), (ours, "ours"))):
            x = 10 + col * (64 * S + 10)
            big = im.resize((64 * S, 32 * S), Image.NEAREST)
            bg = Image.new("RGBA", big.size, (40, 40, 44, 255))
            bg.alpha_composite(big)
            sheet.alpha_composite(bg, (x, top))
            d.text((x, top + 32 * S + 1), label, fill=(220, 220, 228, 255))
    sheet.save(OUT / "armor_layers_preview.png")
    print("preview ->", OUT / "armor_layers_preview.png")


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--preview", action="store_true")
    args = ap.parse_args()

    OUT.mkdir(parents=True, exist_ok=True)
    RES.mkdir(parents=True, exist_ok=True)

    pairs = []
    for out_name, sample in SAMPLES.items():
        van = load(sample)
        assert van.size == (64, 32), f"样板尺寸异常 {van.size}"
        ours = recolor(van)
        pairs.append((out_name, ours, van))
        vp, op = van.load(), ours.load()
        diff = sum(1 for y in range(32) for x in range(64) if (vp[x, y][3] > 0) != (op[x, y][3] > 0))
        print(f"{out_name:22s} <- {sample:24s} 占位差异 {diff}")
        if not args.preview:
            ours.save(RES / out_name)

    preview(pairs)
    if not args.preview:
        print("已写入", RES)


if __name__ == "__main__":
    main()
