"""生成「太虚本源之粒 / 块」的贴图：原版金粒 / 铁块换成傲慢锭配色 + 白色闪烁 + 星空遮罩。"""
import io
import json
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw

CLIENT = Path(r"C:\Users\wadsqe1234\.gradle\caches\neoformruntime\artifacts\minecraft_1.21.1_client.jar")
ASSETS = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia")
ITEM = ASSETS / "textures" / "item"
BLOCK = ASSETS / "textures" / "block"
PREV = Path(r"C:\SD\DSH\superbia\tools\pixelgen\out")

SIZE = 16
# 取自 superbia_ingot.png 的实际配色，并向亮端补两阶
PALETTE = [
    (20, 25, 44),
    (28, 34, 58),
    (44, 52, 84),
    (58, 68, 106),
    (84, 96, 140),
    (104, 118, 168),
    (148, 160, 196),
]


def load_vanilla(name: str) -> Image.Image:
    with zipfile.ZipFile(CLIENT) as z:
        raw = z.read(f"assets/minecraft/textures/{name}.png")
    img = Image.open(io.BytesIO(raw)).convert("RGBA")
    return img if img.size == (SIZE, SIZE) else img.resize((SIZE, SIZE), Image.NEAREST)


def recolor(img: Image.Image) -> Image.Image:
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    src, dst = img.load(), out.load()
    n = len(PALETTE) - 1
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = src[x, y]
            if a == 0:
                continue
            lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            idx = min(n, max(0, round(lum * n)))
            c = PALETTE[idx]
            dst[x, y] = (*c, a)
    return out


def mask_of(img: Image.Image) -> Image.Image:
    m = Image.new("L", img.size, 0)
    mp, ip = m.load(), img.load()
    for y in range(img.height):
        for x in range(img.width):
            if ip[x, y][3] > 0:
                mp[x, y] = 255
    return m


def main() -> None:
    # ---- 粒：基于原版 gold_nugget ----
    nugget = recolor(load_vanilla("item/gold_nugget"))
    nugget_mask = mask_of(nugget)
    nugget.save(ITEM / "superbia_nugget_base.png")
    nugget_mask.save(ITEM / "superbia_nugget_mask.png")

    # ---- 块：基于原版 iron_block ----
    block = recolor(load_vanilla("block/iron_block"))
    block_mask = Image.new("L", (SIZE, SIZE), 255)          # 整块都是"面"
    block.save(BLOCK / "superbia_block_base.png")
    block_mask.save(BLOCK / "superbia_block_mask.png")

    print("base + mask written")
    print("nugget colors:", nugget.getpixel((7, 7)), nugget.getpixel((5, 9)))
    print("block colors:", block.getpixel((2, 2)), block.getpixel((8, 8)))

    # 预览
    S = 10
    sheet = Image.new("RGBA", (SIZE * S * 2 + 30, SIZE * S + 20), (40, 42, 48, 255))
    sheet.alpha_composite(nugget.resize((SIZE * S, SIZE * S), Image.NEAREST), (10, 10))
    sheet.alpha_composite(block.resize((SIZE * S, SIZE * S), Image.NEAREST), (SIZE * S + 20, 10))
    sheet.save(PREV / "nugget_block_base_preview.png")


if __name__ == "__main__":
    main()
