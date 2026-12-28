"""Superbia-series horse / wolf armor textures: Starflow Horse Armor and Stellar Hunter Wolf Armor.

The icons and entity textures start from vanilla diamond horse armor (horse) / vanilla wolf armor
(wolf), keep their exact dimensions, UV layout and alpha, and are recolored to the four colors of
the first frame of ``textures/item/superbia_ingot.png``. The gold/yellow saddle block of the
horse base is kept on the two darkest Superbia steps so it stays distinguishable from the plates.

The animated starfield is NOT baked here: SuperbiaHorseArmorLayer / SuperbiaWolfArmorLayer render
the existing cosmic_armor shader over this base texture at runtime (alpha is the star mask).
For inventory/hand icons the script also writes white 16x16 silhouette masks under ``textures/mask``;
SuperbiaClient registers them in the same CosmicBakedModel / cosmic_shell GUI overlay table as the
other Superbia items.
"""
from __future__ import annotations

import io
import random
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
TEXTURES = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures"
MASK_DIR = TEXTURES / "mask"
INGOT = TEXTURES / "item" / "superbia_ingot.png"
PREVIEW = HERE / "out" / "superbia_mount_armor_preview.png"
VANILLA = ROOT / "build" / "moddev" / "artifacts" / "neoforge-21.1.249-client-extra-aka-minecraft-resources.jar"

ARMOR_GAMMA = 0.65
SADDLE_GAMMA = 0.8
GRAIN_CHANCE = 0.30


def ingot_palette() -> list[tuple[int, int, int]]:
    """The four opaque colors of the first Superbia ingot animation frame, dark -> bright."""
    frame = Image.open(INGOT).convert("RGBA").crop((0, 0, 16, 16))
    colors = {frame.getpixel((x, y))[:3] for y in range(16) for x in range(16) if frame.getpixel((x, y))[3]}
    ramp = sorted(colors, key=lambda rgb: 0.299 * rgb[0] + 0.587 * rgb[1] + 0.114 * rgb[2])
    assert len(ramp) == 4, f"expected four Superbia ingot frame colors, got {ramp}"
    return ramp


def vanilla(name: str) -> Image.Image:
    with zipfile.ZipFile(VANILLA) as z:
        raw = z.read(f"assets/minecraft/textures/{name}.png")
    return Image.open(io.BytesIO(raw)).convert("RGBA")


def lum(r: int, g: int, b: int) -> float:
    return (0.299 * r + 0.587 * g + 0.114 * b) / 255.0


def is_saddle_pixel(r: int, g: int, b: int) -> bool:
    return r > b * 2 and g > b * 3 and r > 80 and g > 80


def pick(ramp: list[tuple[int, int, int]], t: float) -> tuple[int, int, int]:
    return ramp[min(len(ramp) - 1, max(0, round(t * (len(ramp) - 1))))]


def recolor_icon(base: Image.Image, ramp: list[tuple[int, int, int]], seed: int) -> Image.Image:
    assert base.size == (16, 16)
    bp = base.load()
    vals = [lum(*bp[x, y][:3]) for y in range(16) for x in range(16) if bp[x, y][3]]
    lo, hi = min(vals), max(vals)
    span = max(1e-6, hi - lo)
    saddle_mask = [[False] * 16 for _ in range(16)]
    warm_vals = []
    for y in range(16):
        for x in range(16):
            r, g, b, a = bp[x, y]
            if a and is_saddle_pixel(r, g, b):
                saddle_mask[y][x] = True
                warm_vals.append(lum(r, g, b))
    wlo, whi = (min(warm_vals), max(warm_vals)) if warm_vals else (0.0, 1.0)
    dark = ramp[:2]
    out = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    op = out.load()
    rng = random.Random(seed)
    for y in range(16):
        for x in range(16):
            r, g, b, a = bp[x, y]
            if not a:
                continue
            if saddle_mask[y][x]:
                palette = dark
                t = ((lum(r, g, b) - wlo) / max(1e-6, whi - wlo)) ** SADDLE_GAMMA
            else:
                palette = ramp
                t = ((lum(r, g, b) - lo) / span) ** ARMOR_GAMMA
            idx = min(len(palette) - 1, max(0, round(t * (len(palette) - 1))))
            if rng.random() < GRAIN_CHANCE:
                idx = max(0, min(len(palette) - 1, idx + rng.choice((-1, 1))))
            op[x, y] = (*palette[idx], 255)
    return out


def recolor_layer(base: Image.Image, ramp: list[tuple[int, int, int]]) -> Image.Image:
    w, h = base.size
    bp = base.load()
    vals = [lum(*bp[x, y][:3]) for y in range(h) for x in range(w) if bp[x, y][3]]
    lo, hi = min(vals), max(vals)
    span = max(1e-6, hi - lo)
    warm_vals = [lum(*bp[x, y][:3]) for y in range(h) for x in range(w)
                 if bp[x, y][3] and is_saddle_pixel(*bp[x, y][:3])]
    wlo, whi = (min(warm_vals), max(warm_vals)) if warm_vals else (0.0, 1.0)
    dark = ramp[:2]
    out = Image.new("RGBA", base.size, (0, 0, 0, 0))
    op = out.load()
    for y in range(h):
        for x in range(w):
            r, g, b, a = bp[x, y]
            if not a:
                continue
            if is_saddle_pixel(r, g, b):
                color = pick(dark, ((lum(r, g, b) - wlo) / max(1e-6, whi - wlo)) ** SADDLE_GAMMA)
            else:
                color = pick(ramp, ((lum(r, g, b) - lo) / span) ** ARMOR_GAMMA)
            op[x, y] = (*color, a)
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


def write_gui_mask(icon: Image.Image, path: Path) -> None:
    """White RGBA silhouette consumed by CosmicBakedModel/cosmic_shell as the GUI star mask."""
    mask = Image.new("RGBA", icon.size, (0, 0, 0, 0))
    src = icon.load()
    dst = mask.load()
    for y in range(icon.height):
        for x in range(icon.width):
            if src[x, y][3] != 0:
                dst[x, y] = (255, 255, 255, 255)
    path.parent.mkdir(parents=True, exist_ok=True)
    mask.save(path)
    print(f"GUI star mask: {mask.size} -> {path.relative_to(ROOT)} ({path.stat().st_size} bytes)")


def main() -> None:
    ramp = ingot_palette()
    print("Superbia ingot frame-0 palette (dark -> bright):", ramp)
    horse_icon = recolor_icon(vanilla("item/diamond_horse_armor"), ramp, seed=41)
    wolf_icon = recolor_icon(vanilla("item/wolf_armor"), ramp, seed=42)
    outputs = [
        ("horse icon", horse_icon,
         TEXTURES / "item" / "superbia_horse_armor.png"),
        ("wolf icon", wolf_icon,
         TEXTURES / "item" / "superbia_wolf_armor.png"),
        ("horse entity", recolor_layer(vanilla("entity/horse/armor/horse_armor_diamond"), ramp),
         TEXTURES / "entity" / "horse" / "armor" / "horse_armor_superbia.png"),
        ("wolf entity", recolor_layer(vanilla("entity/wolf/wolf_armor"), ramp),
         TEXTURES / "entity" / "wolf" / "wolf_armor_superbia.png"),
    ]
    preview_items = []
    for label, image, path in outputs:
        path.parent.mkdir(parents=True, exist_ok=True)
        image.save(path)
        print(f"{label}: {image.size} -> {path.relative_to(ROOT)} ({path.stat().st_size} bytes)")
        preview_items.append((label, image))
    # Same mechanism as the other Superbia items: SuperbiaClient.addCosmicOverlay wraps the baked
    # item model in CosmicBakedModel; cosmic_shell lights the white silhouette in GUI and hand contexts.
    write_gui_mask(horse_icon, MASK_DIR / "superbia_horse_armor_mask.png")
    write_gui_mask(wolf_icon, MASK_DIR / "superbia_wolf_armor_mask.png")
    preview(preview_items)


if __name__ == "__main__":
    main()
