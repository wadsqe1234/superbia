"""生成四张研发界面背景（按等级区分色调）。"""
import math
import random
from pathlib import Path

from PIL import Image, ImageDraw

OUT = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\gui\research")
W, H = 424, 184

# (底色, 星云主色, 文件名)
THEMES = {
    "basic": ((9, 11, 22), (26, 44, 90)),
    "advanced": ((13, 9, 24), (56, 30, 92)),
    "expert": ((8, 15, 16), (24, 74, 66)),
    "ultimate": ((18, 8, 12), (92, 26, 40)),
}


def make(name: str, base, nebula, seed: int) -> Image.Image:
    rng = random.Random(seed)
    img = Image.new("RGBA", (W, H), (*base, 255))
    px = img.load()
    for y in range(H):
        for x in range(W):
            d = math.hypot(x - W * 0.34, y - H * 0.38) / (W * 0.78)
            k = max(0.0, 1.0 - d) ** 1.3
            px[x, y] = (
                int(base[0] + nebula[0] * k),
                int(base[1] + nebula[1] * k),
                int(base[2] + nebula[2] * k),
                255,
            )
    d = ImageDraw.Draw(img)
    for _ in range(int(W * H / 190)):
        x, y = rng.randrange(W), rng.randrange(H)
        v = rng.randint(55, 175)
        d.point((x, y), fill=(v, v, min(255, v + 36), 255))
    for _ in range(26):
        x, y = rng.randrange(W), rng.randrange(H)
        d.ellipse((x - 1, y - 1, x + 1, y + 1), fill=(228, 238, 255, 255))
    return img


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for i, (name, (base, nebula)) in enumerate(THEMES.items()):
        img = make(name, base, nebula, 100 + i)
        img.save(OUT / f"bg_{name}.png")
        print("wrote", f"bg_{name}.png")
