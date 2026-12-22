"""Deterministic placeholder art generator for the storage system (16x16 RGBA PNGs).

Run from anywhere:  python tools/pixelgen/gen_storage_assets.py
Requires Pillow. Only writes the two PNG files listed in OUTPUTS; never touches other files.
Replace the PNGs with hand-made art later if desired - this script is optional.
"""
from pathlib import Path

try:
    from PIL import Image
except ImportError as exc:  # pragma: no cover
    raise SystemExit("Pillow is required: pip install Pillow") from exc

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures"
OUTPUTS = {
    "block": ASSETS / "block" / "artificial_blackhole_drive_array.png",
    "item": ASSETS / "item" / "artificial_blackhole_drive.png",
}


def lerp(a, b, t):
    return round(a + (b - a) * t)


def block_pixel(x, y):
    shade = (x * 3 + y * 5) % 7
    r, g, b = 16 + shade, 9 + shade, 34 + shade * 2
    if y in (7, 8):
        r, g, b = 12, 7, 26
    if x in (0, 15) or y in (0, 15):
        r, g, b = 8, 5, 16
    elif x == 1 or y == 1:
        r, g, b = 62, 42, 110
    elif x == 14 or y == 14:
        r, g, b = 28, 16, 50
    if (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)):
        r, g, b = 120, 96, 190
    if y in (3, 12):
        for i in range(5):
            cx = 3 + i * 2
            if x == cx:
                r, g, b = 182, 142, 255
            elif x in (cx - 1, cx + 1) and r < 70:
                r, g, b = 72, 48, 132
    dx, dy = x - 7.5, y - 7.5
    dist = (dx * dx + dy * dy) ** 0.5
    if dist <= 1.6:
        r, g, b = 3, 2, 8
    elif dist <= 2.55:
        r, g, b = (255, 150, 64) if (x + y) % 2 == 0 else (255, 96, 176)
    elif dist <= 3.35:
        r, g, b = 102, 44, 158
    elif dist <= 3.9:
        r, g, b = 44, 22, 84
    return (r, g, b, 255)


def drive_pixel(x, y):
    if x < 3 or x > 12 or y < 2 or y > 13:
        return (0, 0, 0, 0)
    if (x in (3, 12)) and (y in (2, 13)):
        return (0, 0, 0, 0)
    t = (x - 3) / 9
    r, g, b = lerp(24, 44, t), lerp(18, 36, t), lerp(46, 84, t)
    if x == 3:
        r, g, b = 80, 68, 140
    if x == 12:
        r, g, b = 14, 11, 26
    if y == 2:
        r, g, b = 64, 52, 118
    if y == 13:
        r, g, b = 12, 9, 24
    if x == 4:
        r, g, b = max(r, 48), max(g, 40), max(b, 92)
    if y in (2, 3) and 5 <= x <= 10:
        r, g, b = (232, 178, 72) if y == 2 else (180, 128, 44)
    dx, dy = x - 7.5, y - 8.5
    dist = (dx * dx + dy * dy) ** 0.5
    if dist <= 1.15:
        r, g, b = 4, 2, 10
    elif dist <= 2.05:
        r, g, b = (255, 156, 70) if (x + y) % 2 == 0 else (255, 104, 186)
    elif dist <= 2.75:
        r, g, b = 128, 62, 196
    elif dist <= 3.25:
        r, g, b = 62, 32, 112
    if x == 4 and y == 5:
        r, g, b = 96, 224, 255
    if y == 12 and 5 <= x <= 10:
        r, g, b = 96, 72, 160
    return (r, g, b, 255)


def render(pixel_fn):
    image = Image.new("RGBA", (16, 16))
    data = []
    for y in range(16):
        for x in range(16):
            data.append(pixel_fn(x, y))
    image.putdata(data)
    return image


def main():
    for key, fn in (("block", block_pixel), ("item", drive_pixel)):
        out = OUTPUTS[key]
        out.parent.mkdir(parents=True, exist_ok=True)
        render(fn).save(out, format="PNG")
        print(f"wrote {out}")


if __name__ == "__main__":
    main()
