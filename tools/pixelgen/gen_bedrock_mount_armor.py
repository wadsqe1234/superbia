"""Artificial Bedrock horse / wolf armor textures.

Recolors vanilla diamond horse armor and wolf armor to the same eight-step grey palette and
30% adjacent-step grain used by the existing Artificial Bedrock armor icons. Entity armor
textures keep their vanilla dimensions, UV layout and alpha, and use the same palette mapping
as ``build_armor_layer`` in ``gen_bedrock_gear.py`` without extra grain.

The gold/yellow saddle region of the vanilla diamond horse armor (both icon and entity texture)
is mapped onto the three darkest grey steps instead, so it remains distinguishable from the
surrounding armour plates after losing the original warm hue contrast.

Run with a Python that has Pillow:
    python gen_bedrock_mount_armor.py
"""
from __future__ import annotations

import io
import random
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "superbia"
TEXTURES = ASSETS / "textures"
PREVIEW = HERE / "out" / "bedrock_mount_armor_preview.png"
VANILLA = ROOT / "build" / "moddev" / "artifacts" / "neoforge-21.1.249-client-extra-aka-minecraft-resources.jar"

# Same palette as gen_bedrock_gear.py (the existing Artificial Bedrock tools / armor icons).
GREY = [
    (28, 28, 30), (46, 46, 48), (66, 66, 68), (88, 88, 90),
    (110, 110, 112), (134, 134, 136), (162, 162, 164), (196, 196, 198),
]

# The vanilla diamond horse armor art uses warm gold/yellow for the saddle area and turquoise
# for the plates. Plain luminance conversion made both nearly the same grey. Keep the saddle on
# the three darkest Bedrock steps so it stays visually distinct from the armour plates.
SADDLE_RAMP = GREY[:3]
SADDLE_GAMMA = 0.8

# The two vanilla sources are saturated (turquoise/gold and warm red) and mostly darker than the
# diamond armor icons used for the humanoid set. A mild lift in normalized luminance keeps their
# converted grey mid-tones in the same readable range as the existing Artificial Bedrock icons.
GAMMA = 0.6


def vanilla(name: str) -> Image.Image:
    with zipfile.ZipFile(VANILLA) as z:
        raw = z.read(f"assets/minecraft/textures/{name}.png")
    return Image.open(io.BytesIO(raw)).convert("RGBA")


def lum(r: int, g: int, b: int) -> float:
    return (0.299 * r + 0.587 * g + 0.114 * b) / 255.0


def lookup(t: float) -> tuple[int, int, int]:
    n = len(GREY) - 1
    return GREY[min(n, max(0, round(t * n)))]


def is_saddle_pixel(r: int, g: int, b: int) -> bool:
    """True only for the vanilla gold/yellow saddle colours (never turquoise/white)."""
    return r > b * 2 and g > b * 3 and r > 80 and g > 80


def saddle_color(lum_value: float, lo: float, hi: float) -> tuple[int, int, int]:
    t = ((lum_value - lo) / max(1e-6, hi - lo)) ** SADDLE_GAMMA
    return SADDLE_RAMP[min(len(SADDLE_RAMP) - 1, max(0, round(t * (len(SADDLE_RAMP) - 1))))]


def recolor_icon(base: Image.Image, seed: int, grain_chance: float = 0.30) -> Image.Image:
    assert base.size == (16, 16), f"unexpected item icon size {base.size}"
    bp = base.load()
    vals = [lum(*bp[x, y][:3]) for y in range(16) for x in range(16) if bp[x, y][3]]
    lo, hi = min(vals), max(vals)
    span = max(1e-6, hi - lo)
    saddle = [[False] * 16 for _ in range(16)]
    warm_vals = []
    for y in range(16):
        for x in range(16):
            r, g, b, a = bp[x, y]
            if a and is_saddle_pixel(r, g, b):
                saddle[y][x] = True
                warm_vals.append(lum(r, g, b))
    warm_lo, warm_hi = (min(warm_vals), max(warm_vals)) if warm_vals else (0.0, 1.0)
    out = Image.new("RGBA", base.size, (0, 0, 0, 0))
    op = out.load()
    for y in range(16):
        for x in range(16):
            r, g, b, a = bp[x, y]
            if a:
                if saddle[y][x]:
                    op[x, y] = (*saddle_color(lum(r, g, b), warm_lo, warm_hi), 255)
                else:
                    op[x, y] = (*lookup(((lum(r, g, b) - lo) / span) ** GAMMA), 255)
    # Same deterministic grain as build_armor_icon: jitter only opaque palette pixels by one step.
    rng = random.Random(seed)
    for y in range(16):
        for x in range(16):
            r, g, b, a = op[x, y]
            if a == 0:
                continue
            idx = min(range(len(GREY)), key=lambda i: sum(abs(GREY[i][k] - (r, g, b)[k]) for k in range(3)))
            if rng.random() < grain_chance:
                idx = max(0, min(len(GREY) - 1, idx + rng.choice((-1, 1))))
                if saddle[y][x]:
                    idx = min(len(SADDLE_RAMP) - 1, idx)
                op[x, y] = (*GREY[idx], a)
    return out


def recolor_layer(base: Image.Image) -> Image.Image:
    w, h = base.size
    bp = base.load()
    vals = [lum(*bp[x, y][:3]) for y in range(h) for x in range(w) if bp[x, y][3]]
    lo, hi = min(vals), max(vals)
    span = max(1e-6, hi - lo)
    warm_vals = [lum(*bp[x, y][:3]) for y in range(h) for x in range(w)
                 if bp[x, y][3] and is_saddle_pixel(*bp[x, y][:3])]
    warm_lo, warm_hi = (min(warm_vals), max(warm_vals)) if warm_vals else (0.0, 1.0)
    out = Image.new("RGBA", base.size, (0, 0, 0, 0))
    op = out.load()
    for y in range(h):
        for x in range(w):
            r, g, b, a = bp[x, y]
            if a:
                if is_saddle_pixel(r, g, b):
                    op[x, y] = (*saddle_color(lum(r, g, b), warm_lo, warm_hi), a)
                else:
                    op[x, y] = (*lookup(((lum(r, g, b) - lo) / span) ** GAMMA), a)
    return out


def preview(images: list[tuple[str, Image.Image]]) -> None:
    PREVIEW.parent.mkdir(parents=True, exist_ok=True)
    scale = 8
    width = sum(max(32, im.width * scale) + 20 for _, im in images) + 20
    height = max(im.height * scale for _, im in images) + 60
    sheet = Image.new("RGBA", (width, height), (48, 54, 66, 255))
    draw = ImageDraw.Draw(sheet)
    x = 20
    for label, im in images:
        big = im.resize((im.width * scale, im.height * scale), Image.NEAREST)
        sheet.alpha_composite(big, (x, 36))
        draw.text((x, 12), label, fill=(235, 238, 245, 255))
        x += max(32, big.width) + 20
    sheet.save(PREVIEW)


def main() -> None:
    outputs: list[tuple[str, Image.Image, Path]] = []

    horse_icon = recolor_icon(vanilla("item/diamond_horse_armor"), seed=35)
    wolf_icon = recolor_icon(vanilla("item/wolf_armor"), seed=36)
    horse_entity = recolor_layer(vanilla("entity/horse/armor/horse_armor_diamond"))
    wolf_entity = recolor_layer(vanilla("entity/wolf/wolf_armor"))

    outputs.append(("horse icon", horse_icon, TEXTURES / "item" / "artificial_bedrock_horse_armor.png"))
    outputs.append(("wolf icon", wolf_icon, TEXTURES / "item" / "artificial_bedrock_wolf_armor.png"))
    outputs.append(("horse entity", horse_entity,
                    TEXTURES / "entity" / "horse" / "armor" / "horse_armor_artificial_bedrock.png"))
    outputs.append(("wolf entity", wolf_entity,
                    TEXTURES / "entity" / "wolf" / "wolf_armor_artificial_bedrock.png"))

    preview_items: list[tuple[str, Image.Image]] = []
    for label, image, path in outputs:
        path.parent.mkdir(parents=True, exist_ok=True)
        image.save(path)
        print(f"{label}: {image.size} -> {path.relative_to(ROOT)} ({path.stat().st_size} bytes)")
        preview_items.append((label, image))
    preview(preview_items)


if __name__ == "__main__":
    main()
