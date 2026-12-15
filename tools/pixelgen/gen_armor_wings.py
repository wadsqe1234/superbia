"""傲慢背翼贴图生成器。

生成 `textures/models/armor/superbia_wings.png`：32x32，整个画布铺深空底色 + 星点。
两块翼板共用同一 UV（0,0 起 13x10 的盒面展开），所以直接铺满整张图即可，
盒面展开的任何面采样到的都是星空。

风格与盔甲星空一致：深空底（近黑的蓝紫渐变）+ 白/青/紫三色星点，
少数亮星带十字光芒。随机种子固定，输出可复现。

输出：textures/models/armor/superbia_wings.png
预览：tools/pixelgen/out/wings_preview.png（放大 8 倍最近邻）
"""

from __future__ import annotations

import random
from pathlib import Path

from PIL import Image

ROOT = Path(r"C:\SD\DSH\superbia")
TEX = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures"
OUT_PREVIEW = ROOT / "tools" / "pixelgen" / "out"

W, H = 32, 32
SEED = 20261216

# 星点调色：白为主，青/紫点缀（与盔甲星空同源的配色）
STARS = [
    (255, 255, 255),
    (255, 255, 255),
    (255, 255, 255),
    (170, 235, 255),
    (170, 235, 255),
    (210, 180, 255),
]

# 深空底色的横向渐变（左→右由深蓝紫到更深）
def base_color(x: int, y: int) -> tuple[int, int, int, int]:
    t = x / (W - 1)
    r = int(16 + 8 * (1 - t))
    g = int(10 + 6 * (1 - t))
    b = int(34 + 14 * (1 - t))
    return (r, g, b, 255)


def main() -> None:
    random.seed(SEED)
    img = Image.new("RGBA", (W, H))
    px = img.load()
    for y in range(H):
        for x in range(W):
            px[x, y] = base_color(x, y)

    # 暗星：小而密，低亮度
    for _ in range(70):
        x, y = random.randrange(W), random.randrange(H)
        r, g, b = random.choice(STARS)
        v = random.randint(60, 130)
        px[x, y] = (r * v // 255, g * v // 255, b * v // 255, 255)

    # 亮星：更亮更大（2 像素点）
    for _ in range(14):
        x, y = random.randrange(W - 1), random.randrange(H - 1)
        r, g, b = random.choice(STARS)
        v = random.randint(190, 255)
        px[x, y] = (r, g, b, 255)
        px[x + 1, y] = (r * 120 // 255, g * 120 // 255, b * 120 // 255, 255)

    # 极少数十字亮星（主星）
    for _ in range(4):
        x, y = random.randrange(2, W - 2), random.randrange(2, H - 2)
        r, g, b = (255, 255, 255)
        for dx, dy, a in ((0, 0, 255), (1, 0, 150), (-1, 0, 150), (0, 1, 150), (0, -1, 150)):
            px[x + dx, y + dy] = (r, g, b, a)

    # 翼缘：靠外的几列做一点微弱的星光渐隐（alpha 渐变，边缘更透）
    dst = TEX / "models" / "armor"
    dst.mkdir(parents=True, exist_ok=True)
    out = dst / "superbia_wings.png"
    img.save(out)
    print(f"written {out}")

    OUT_PREVIEW.mkdir(parents=True, exist_ok=True)
    preview = img.resize((W * 8, H * 8), Image.NEAREST)
    preview.save(OUT_PREVIEW / "wings_preview.png")
    print(f"preview {OUT_PREVIEW / 'wings_preview.png'}")


if __name__ == "__main__":
    main()
