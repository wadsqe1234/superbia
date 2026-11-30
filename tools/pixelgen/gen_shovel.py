"""生成「大地重塑之铲」基础贴图（原版铲轮廓 + 我们的配色），并输出铲头遮罩候选。"""
import json
import math
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw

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
        raw = z.read("assets/minecraft/textures/item/netherite_shovel.png")
    tmp = PREV / "vanilla_shovel_src.png"
    tmp.write_bytes(raw)
    vanilla = Image.open(tmp).convert("RGBA")
    if vanilla.size != (SIZE, SIZE):
        vanilla = vanilla.resize((SIZE, SIZE), Image.NEAREST)

    base = recolor(vanilla)
    bp = base.load()

    print("铲头不透明像素分布：")
    for y in range(SIZE):
        row = "".join("#" if bp[x, y][3] else "." for x in range(SIZE))
        width = sum(1 for x in range(SIZE) if bp[x, y][3])
        print(f"  y={y:2d} {row}  w={width}")

    # 铲刃：上半部分的宽刃（原版铲的刃在右上，手柄向左下延伸）
    head = [(x, y) for y in range(SIZE) for x in range(SIZE)
            if bp[x, y][3] and y <= 7]
    print("铲头候选像素:", len(head))

    mask = Image.new("L", (SIZE, SIZE), 0)
    mp = mask.load()
    for (x, y) in head:
        mp[x, y] = 255
    mask.save(A / "superbia_shovel_head_mask.png")

    # 基底（无闪烁）先落一张，随后用 bake_flicker.py 烘焙
    base.save(A / "superbia_shovel.png")

    S = 14
    tile = Image.new("RGBA", (SIZE * S, SIZE * S), (28, 30, 38, 255))
    tile.alpha_composite(base.resize((SIZE * S, SIZE * S), Image.NEAREST))
    d = ImageDraw.Draw(tile)
    for (x, y) in head:
        d.rectangle([x * S, y * S, x * S + S - 1, y * S + S - 1], outline=(255, 60, 60))
    tile.save(PREV / "shovel_mask_preview.png")
    print("done")


if __name__ == "__main__":
    main()
