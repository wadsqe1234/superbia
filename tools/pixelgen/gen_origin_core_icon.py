"""Generate the Origin Core (pride_origin_core) item icon.

The icon is a seamlessly looping 32-frame animated texture: a single cold-steel
mass whose silhouette continuously changes shape, while lighter and darker
metallic bands flow through its interior. Output is a vertical Minecraft
texture strip plus its .png.mcmeta, matching the existing animated core icons.

Run with any Python that has Pillow:
    python tools/pixelgen/gen_origin_core_icon.py
"""

from __future__ import annotations

import json
import math
from pathlib import Path

from PIL import Image


ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "superbia"
ITEM_TEXTURES = ASSETS / "textures" / "item"
OUT = Path(__file__).resolve().parent / "out"

SIZE = 16
FRAMES = 32
FRAMETIME = 2

# Cold steel: near-black blue steel in the folds, slate blue-grey through the
# body, and icy silver on the moving highlights.
PALETTE = [
    (12, 18, 27),     # 0 deep outline / deepest fold
    (24, 36, 49),     # 1 dark cold steel
    (40, 58, 76),     # 2 shadowed steel
    (61, 86, 105),    # 3 mid slate steel
    (87, 119, 139),   # 4 lit steel
    (129, 163, 181),  # 5 cold silver highlight
    (190, 216, 226),  # 6 icy specular glint
]


def frame_image(index: int) -> Image.Image:
    t = 2.0 * math.pi * index / FRAMES
    # A slow wander of the whole mass keeps consecutive frames distinct even
    # when the outline harmonics happen to align.
    cx = 0.085 * math.sin(t + 0.35)
    cy = 0.075 * math.sin(2.0 * t + 1.1)
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    px = img.load()

    for y in range(SIZE):
        for x in range(SIZE):
            dx = ((x + 0.5) / SIZE) * 2.0 - 1.0 - cx
            dy = ((y + 0.5) / SIZE) * 2.0 - 1.0 - cy
            r = math.hypot(dx, dy)
            theta = math.atan2(dy, dx)

            # Integer angular/radial frequencies and integer time multiples
            # make frame 31 flow back into frame 0 without a visible jump.
            radius = (
                0.67
                + 0.100 * math.sin(3.0 * theta + t)
                + 0.075 * math.sin(5.0 * theta - 2.0 * t + 0.6)
                + 0.055 * math.sin(2.0 * theta + 3.0 * t + 1.1)
                + 0.035 * math.sin(7.0 * theta + t + 2.0)
            )
            if r >= radius:
                continue

            edge = radius - r
            # Liquid-metal bands: two interfering wave fields drift in
            # different directions, so the interior never holds one shape.
            bands = (
                math.sin(4.2 * r + 3.0 * theta + 2.0 * t)
                + 0.80 * math.sin(6.5 * r - 4.0 * theta - t + 1.7)
                + 0.45 * math.sin(11.0 * r + 5.0 * theta + 2.0 * t + 0.3)
            )
            # Directional light from the upper-left gives the mass a metallic
            # read instead of a flat coloured silhouette.
            light = 0.50 - 0.32 * dx - 0.32 * dy
            lum = 0.43 + 0.205 * bands + 0.18 * light

            level = max(0, min(6, int(round(lum * 6.0))))
            if r > radius - 0.055:
                # One-pixel-class dark contour.
                level = 0
            elif r > radius - 0.135:
                # Rim: bright on the upper-left, shaded on the lower-right.
                level = 5 if (dx + dy) < -0.05 else 1
            elif bands > 1.05 and edge > 0.16:
                # Sharp icy glints riding the flowing bands.
                level = max(level, 5)
            elif bands < -1.20 and edge > 0.16:
                level = min(level, 1)

            px[x, y] = (*PALETTE[level], 255)
    return img


def main() -> None:
    frames = [frame_image(i) for i in range(FRAMES)]
    strip = Image.new("RGBA", (SIZE, SIZE * FRAMES), (0, 0, 0, 0))
    for i, frame in enumerate(frames):
        strip.alpha_composite(frame, (0, i * SIZE))

    ITEM_TEXTURES.mkdir(parents=True, exist_ok=True)
    strip.save(ITEM_TEXTURES / "pride_origin_core.png", optimize=False)
    meta = {
        "animation": {
            "frametime": FRAMETIME,
            "interpolate": False,
            "frames": [{"index": i} for i in range(FRAMES)],
        }
    }
    (ITEM_TEXTURES / "pride_origin_core.png.mcmeta").write_text(
        json.dumps(meta, indent=2) + "\n", encoding="utf-8"
    )

    # Preview materials (not shipped in the mod jar): an 8 x 4 contact sheet
    # scaled with nearest-neighbour so the individual pixels stay inspectable,
    # plus a looping GIF for checking the shape morph.
    OUT.mkdir(parents=True, exist_ok=True)
    scale = 8
    cols, rows = 8, 4
    sheet = Image.new("RGBA", (cols * SIZE * scale, rows * SIZE * scale), (24, 26, 31, 255))
    for i, frame in enumerate(frames):
        big = frame.resize((SIZE * scale, SIZE * scale), Image.Resampling.NEAREST)
        sheet.alpha_composite(big, ((i % cols) * SIZE * scale, (i // cols) * SIZE * scale))
    sheet.save(OUT / "pride_origin_core_preview.png")
    gif_frames = [
        f.resize((SIZE * scale, SIZE * scale), Image.Resampling.NEAREST) for f in frames
    ]
    gif_frames[0].save(
        OUT / "pride_origin_core_preview.gif",
        save_all=True,
        append_images=gif_frames[1:],
        duration=FRAMETIME * 50,
        loop=0,
        disposal=2,
    )
    areas = [SIZE * SIZE - f.getchannel("A").histogram()[0] for f in frames]
    print(f"wrote {SIZE}x{SIZE * FRAMES}, frames={FRAMES}, frametime={FRAMETIME}")
    print(f"opaque pixels per frame: min={min(areas)} max={max(areas)}")


if __name__ == "__main__":
    main()
