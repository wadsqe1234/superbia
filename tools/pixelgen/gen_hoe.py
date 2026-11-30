"""生成「绿洲再临之锄」基础贴图与锄头遮罩。"""
import json
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw

CLIENT = Path(r"C:\Users\wadsqe1234\.gradle\caches\neoformruntime\artifacts\minecraft_1.21.1_client.jar")
A = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\item")
PREV = Path(r"C:\SD\DSH\superbia\tools\pixelgen\out")

SIZE = 16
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
        raw = z.read("assets/minecraft/textures/item/netherite_hoe.png")
    tmp = PREV / "vanilla_hoe_src.png"
    tmp.write_bytes(raw)
    vanilla = Image.open(tmp).convert("RGBA")
    if vanilla.size != (SIZE, SIZE):
        vanilla = vanilla.resize((SIZE, SIZE), Image.NEAREST)

    base = recolor(vanilla)
    bp = base.load()

    print("锄头不透明像素分布：")
    for y in range(SIZE):
        row = "".join("#" if bp[x, y][3] else "." for x in range(SIZE))
        w = sum(1 for x in range(SIZE) if bp[x, y][3])
        print(f"  y={y:2d} {row}  w={w}")

    # 锄头 = 顶部横刃（原版锄的刃在上方，手柄向左下）
    head = [(x, y) for y in range(SIZE) for x in range(SIZE) if bp[x, y][3] and y <= 4]
    print("锄头候选像素:", len(head))

    mask = Image.new("L", (SIZE, SIZE), 0)
    mp = mask.load()
    for (x, y) in head:
        mp[x, y] = 255
    mask.save(A / "superbia_hoe_head_mask.png")

    base.save(A / "superbia_hoe.png")

    S = 14
    tile = Image.new("RGBA", (SIZE * S, SIZE * S), (28, 30, 38, 255))
    tile.alpha_composite(base.resize((SIZE * S, SIZE * S), Image.NEAREST))
    d = ImageDraw.Draw(tile)
    for (x, y) in head:
        d.rectangle([x * S, y * S, x * S + S - 1, y * S + S - 1], outline=(255, 60, 60))
    tile.save(PREV / "hoe_mask_preview.png")
    print("done")


if __name__ == "__main__":
    main()
