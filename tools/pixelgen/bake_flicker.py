"""按遮罩给任意 16x16 工具贴图重新烘焙"白色呼吸闪烁"（12 帧，参数与剑一致）。"""
import json
import math
from pathlib import Path

from PIL import Image

ITEM = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\item")
FRAMES = 12
FRAMETIME = 3
PEAK = 0.7
WHITE = (250, 252, 255)


def bake(png: Path, mask_png: Path, out_name: str | None = None) -> int:
    strip = Image.open(png).convert("RGBA")
    base = strip.crop((0, 0, 16, 16))                  # 第 0 帧 = 无闪烁的基底
    mask = Image.open(mask_png).convert("L")
    mp, bp = mask.load(), base.load()

    cells = [(x, y) for y in range(16) for x in range(16)
             if mp[x, y] > 0 and bp[x, y][3] > 0]

    out = Image.new("RGBA", (16, 16 * FRAMES), (0, 0, 0, 0))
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
        out.alpha_composite(frame, (0, f * 16))

    target = png.with_name(out_name) if out_name else png
    out.save(target)
    (target.with_suffix(".png.mcmeta")).write_text(json.dumps({
        "animation": {"frametime": FRAMETIME, "interpolate": False,
                      "frames": [{"index": i} for i in range(FRAMES)]}
    }, indent=2) + "\n", encoding="utf-8")
    return len(cells)


if __name__ == "__main__":
    n_axe = bake(ITEM / "superbia_axe.png", ITEM / "superbia_axe_head_mask.png")
    print("axe flicker cells:", n_axe)
