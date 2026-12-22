"""Generate the 16x16 cold-steel barrel textures of the Black Hole Interface.

Usage (Pillow required): python tools/pixelgen/gen_interface_assets.py

Writes three RGBA PNGs under src/main/resources/assets/superbia/textures/block:
  artificial_blackhole_interface_side.png    horizontal planks between two riveted hoops
  artificial_blackhole_interface_top.png     hoop rim, plank lid and glowing port
  artificial_blackhole_interface_bottom.png  darker lid with the port in shadow
and 16x nearest-neighbour previews under tools/pixelgen/out. Deterministic: no random state.
"""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
BLOCK_TEXTURES = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures" / "block"
OUT = Path(__file__).resolve().parent / "out"

OUTPUTS = {
    "side": "artificial_blackhole_interface_side.png",
    "top": "artificial_blackhole_interface_top.png",
    "bottom": "artificial_blackhole_interface_bottom.png",
}


def clamp(value):
    return max(0, min(255, int(round(value))))


def tint(base, delta):
    return (clamp(base[0] + delta), clamp(base[1] + delta), clamp(base[2] + delta), 255)


def brushed(x, y, seed=0):
    """Small deterministic blue-grey brush offset for metallic planks."""
    return ((x * 7 + y * 13 + seed * 5) % 7 - 3) * 2


def side_pixel(x, y):
    # Outer dark rims.
    if y == 0:
        return tint((42, 54, 70), (x % 3) * 2)
    if y == 15:
        return tint((26, 34, 46), (x % 2) * 2)
    # Two horizontal cold-steel hoops with bevels and rivets.
    if y in (1, 2) or y in (13, 14):
        top_of_hoop = y in (1, 13)
        base = (122, 148, 174) if top_of_hoop else (86, 108, 132)
        delta = 0
        if x == 0 or x == 15:
            delta -= 42
        elif x == 1 or x == 14:
            delta -= 16
        elif x == 2 or x == 13:
            delta += 8
        else:
            delta += brushed(x, y, 2) // 2
        rivet_rows = (1, 2, 13, 14)
        if y in rivet_rows and x in (4, 8, 11) and (y in (1, 13) or x in (8,)):
            return (204, 222, 240, 255) if top_of_hoop else (152, 174, 198, 255)
        return tint(base, delta)
    # Middle horizontal planks: rows 3..12 in three staves.
    if y <= 5:
        group, local, last = 0, y - 3, 2
    elif y <= 8:
        group, local, last = 1, y - 6, 2
    else:
        group, local, last = 2, y - 9, 3
    bases = [(84, 104, 128), (72, 90, 114), (92, 112, 136)]
    base = bases[group]
    if local == 0:
        delta = 18
    elif local == last:
        delta = -26
    else:
        delta = 2
    delta += brushed(x, y, group)
    if x == 0 or x == 15:
        delta -= 30
    elif x == 1:
        delta += 10
    elif x == 14:
        delta -= 10
    # Brushed streaks along a few plank columns.
    if (y + group) % 3 == 0 and x % 5 in (1, 2):
        delta += 5
    # Small recessed indicator plate in the middle stave.
    if y in (7, 8) and x in (7, 8):
        return (116, 206, 236, 255) if (x + y) % 2 == 0 else (72, 142, 180, 255)
    if y in (6, 9) and x in (6, 9):
        delta -= 36
    return tint(base, delta)


def lid_pixel(x, y, bottom):
    d = min(x, y, 15 - x, 15 - y)
    if d == 0:
        return (20, 26, 36, 255) if bottom else (26, 34, 46, 255)
    if d in (1, 2):
        if bottom:
            base = (106, 128, 150) if d == 1 else (76, 94, 114)
        else:
            base = (150, 174, 198) if d == 1 else (104, 128, 152)
        delta = 0
        # Light from the top-left corner.
        if x < 8 and y < 8:
            delta += 12 if d == 1 else 6
        if x > 7 and y > 7:
            delta -= 14 if d == 1 else 8
        if (d == 2 and ((y in (2, 13) and x in (4, 8, 11)) or (x in (2, 13) and y in (4, 8, 11)))):
            return (182, 204, 226, 255) if not bottom else (136, 158, 182, 255)
        return tint(base, delta)
    if d == 3:
        return (34, 44, 58, 255)
    # Inner lid: vertical cold-steel planks.
    local = x - 4
    group = local // 2
    pos = local % 2
    if bottom:
        bases = [(54, 68, 86), (64, 80, 100), (50, 64, 82), (60, 76, 96)]
    else:
        bases = [(80, 100, 124), (98, 118, 142), (76, 94, 118), (90, 110, 134)]
    base = bases[group % len(bases)]
    delta = 10 if pos == 0 else -14
    if y == 4:
        delta += 8
    elif y == 11:
        delta -= 10
    delta += brushed(x, y, group + (7 if bottom else 0)) // 2
    # Recessed circular port with a cool glow in the centre.
    dx, dy = x - 7.5, y - 7.5
    dist2 = dx * dx + dy * dy
    if dist2 <= 1.2:
        return (70, 132, 164, 255) if bottom else (158, 228, 250, 255)
    if dist2 <= 3.3:
        return (32, 64, 86, 255) if bottom else (84, 168, 210, 255)
    if dist2 <= 7.3:
        return (18, 26, 38, 255) if bottom else (30, 42, 58, 255)
    return tint(base, delta)


def top_pixel(x, y):
    return lid_pixel(x, y, False)


def bottom_pixel(x, y):
    return lid_pixel(x, y, True)


def render(pixel_fn):
    image = Image.new("RGBA", (16, 16))
    pixels = []
    for y in range(16):
        for x in range(16):
            pixels.append(pixel_fn(x, y))
    image.putdata(pixels)
    return image


def main():
    BLOCK_TEXTURES.mkdir(parents=True, exist_ok=True)
    OUT.mkdir(parents=True, exist_ok=True)
    generators = {"side": side_pixel, "top": top_pixel, "bottom": bottom_pixel}
    for key, fn in generators.items():
        image = render(fn)
        target = BLOCK_TEXTURES / OUTPUTS[key]
        image.save(target, format="PNG")
        preview = image.resize((256, 256), Image.NEAREST)
        preview.save(OUT / ("artificial_blackhole_interface_%s_preview.png" % key), format="PNG")
        print("wrote %s (%dx%d)" % (target.relative_to(ROOT), image.width, image.height))


if __name__ == "__main__":
    main()
