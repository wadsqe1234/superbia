"""生成斧头贴图：原版斧轮廓 + 我们的配色 + 斧刃白色闪烁（12 帧），并输出遮罩供叠加层使用。"""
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
        raw = z.read("assets/minecraft/textures/item/netherite_axe.png")
    tmp = PREV / "vanilla_axe_src.png"
    tmp.write_bytes(raw)
    vanilla = Image.open(tmp).convert("RGBA")
    if vanilla.size != (SIZE, SIZE):
        vanilla = vanilla.resize((SIZE, SIZE), Image.NEAREST)

    base = recolor(vanilla)
    bp = base.load()

    # 先看原版斧头形状：打印不透明像素分布，用于确定"斧刃"区域
    print("斧头不透明像素分布：")
    for y in range(SIZE):
        row = "".join("#" if bp[x, y][3] else "." for x in range(SIZE))
        print(f"  y={y:2d} {row}")

    # 斧刃区域：上半部分（斧头）+ 右侧（刃口）。取 y<=8 且 x>=6 的不透明像素，
    # 再并上 y<=5 的全部不透明像素（横跨刃顶）。
    head = []
    for y in range(SIZE):
        for x in range(SIZE):
            if bp[x, y][3] == 0:
                continue
            if y <= 5 or (y <= 8 and x >= 6):
                head.append((x, y))
    print("斧刃候选像素:", len(head))

    mask = Image.new("L", (SIZE, SIZE), 0)
    mp = mask.load()
    for (x, y) in head:
        mp[x, y] = 255
    mask.save(A / "superbia_axe_head_mask.png")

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

    strip.save(A / "superbia_axe.png")
    (A / "superbia_axe.png.mcmeta").write_text(json.dumps({
        "animation": {"frametime": FRAMETIME, "interpolate": False,
                      "frames": [{"index": i} for i in range(FRAMES)]}
    }, indent=2) + "\n", encoding="utf-8")

    S = 14
    tile = Image.new("RGBA", (SIZE * S, SIZE * S), (28, 30, 38, 255))
    tile.alpha_composite(base.resize((SIZE * S, SIZE * S), Image.NEAREST))
    d = ImageDraw.Draw(tile)
    for (x, y) in head:
        d.rectangle([x * S, y * S, x * S + S - 1, y * S + S - 1], outline=(255, 60, 60))
    tile.save(PREV / "axe_mask_preview.png")
    print("done")


if __name__ == "__main__":
    main()
