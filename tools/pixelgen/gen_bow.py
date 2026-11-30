"""生成「弓」四套贴图：原版弓轮廓 + 我们的配色；除弓弦外的部分叠加白色闪烁。"""
import io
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
STATES = ["bow", "bow_pulling_0", "bow_pulling_1", "bow_pulling_2"]


def load_vanilla(name: str) -> Image.Image:
    with zipfile.ZipFile(CLIENT) as z:
        raw = z.read(f"assets/minecraft/textures/item/{name}.png")
    im = Image.open(io.BytesIO(raw)).convert("RGBA")
    return im if im.size == (SIZE, SIZE) else im.resize((SIZE, SIZE), Image.NEAREST)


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


def wood_mask(vanilla: Image.Image) -> Image.Image:
    """弓弦是灰色（r==g==b），木头是棕色 → 遮罩取"非灰"的像素。"""
    m = Image.new("L", (SIZE, SIZE), 0)
    mp, vp = m.load(), vanilla.load()
    for y in range(SIZE):
        for x in range(SIZE):
            r, g, b, a = vp[x, y]
            if a == 0:
                continue
            if abs(r - g) > 8 or abs(g - b) > 8:
                mp[x, y] = 255
    return m


def bake(base: Image.Image, mask: Image.Image) -> Image.Image:
    mp, bp = mask.load(), base.load()
    cells = [(x, y) for y in range(SIZE) for x in range(SIZE) if mp[x, y] and bp[x, y][3]]
    strip = Image.new("RGBA", (SIZE, SIZE * FRAMES), (0, 0, 0, 0))
    for f in range(FRAMES):
        pulse = (1.0 - math.cos(2.0 * math.pi * f / FRAMES)) / 2.0
        frame = base.copy()
        fp = frame.load()
        mix = PEAK * pulse
        for (x, y) in cells:
            r, g, b, a = fp[x, y]
            fp[x, y] = (int(r + (WHITE[0] - r) * mix),
                        int(g + (WHITE[1] - g) * mix),
                        int(b + (WHITE[2] - b) * mix), a)
        strip.alpha_composite(frame, (0, f * SIZE))
    return strip


def main() -> None:
    masks = {}
    for name in STATES:
        vanilla = load_vanilla(name)
        m = wood_mask(vanilla)
        masks[name] = m
        base = recolor(vanilla)
        strip = bake(base, m)
        out = A / f"superbia_{name}.png"
        strip.save(out)
        (A / f"superbia_{name}.png.mcmeta").write_text(json.dumps({
            "animation": {"frametime": FRAMETIME, "interpolate": False,
                          "frames": [{"index": i} for i in range(FRAMES)]}
        }, indent=2) + "\n", encoding="utf-8")
        n = sum(1 for y in range(SIZE) for x in range(SIZE) if m.getpixel((x, y)))
        print(f"{name}: 木头像素 {n}")

    masks["bow"].save(A / "superbia_bow_head_mask.png")

    # 预览
    S = 14
    tile = Image.new("RGBA", (SIZE * S, SIZE * S), (28, 30, 38, 255))
    base = Image.open(A / "superbia_bow.png").crop((0, 0, SIZE, SIZE))
    tile.alpha_composite(base.resize((SIZE * S, SIZE * S), Image.NEAREST))
    d = ImageDraw.Draw(tile)
    m = masks["bow"]
    for y in range(SIZE):
        for x in range(SIZE):
            if m.getpixel((x, y)):
                d.rectangle([x * S, y * S, x * S + S - 1, y * S + S - 1], outline=(255, 60, 60))
    tile.save(PREV / "bow_mask_preview.png")
    print("done")


if __name__ == "__main__":
    main()
