"""Generate the 16x16 pixel art of the Black Hole Information Reader assets.

Usage (Pillow required): python tools/pixelgen/gen_reader_assets.py

Writes the item and block textures below src/main/resources and 16x upscaled previews
under tools/pixelgen/out. Palette: deep blue / indigo device bodies with a violet and
cyan accretion-ring display.
"""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
TEXTURES = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures"
OUT = Path(__file__).resolve().parent / "out"

# d dark shell, o/O low/high periwinkle rim, b/B low/high indigo body, k near-black
# bezel / event horizon, s navy screen glass, g speaker grille, p/P/V purple glow steps,
# c cyan photon ring, C dim cyan UI accent, w white-hot inner ring, "." transparent.
PALETTE = {
    "d": (22, 22, 46, 255),
    "o": (94, 100, 178, 255),
    "O": (140, 150, 226, 255),
    "b": (40, 40, 84, 255),
    "B": (76, 82, 148, 255),
    "k": (8, 10, 24, 255),
    "s": (8, 14, 36, 255),
    "g": (146, 152, 204, 255),
    "p": (68, 54, 136, 255),
    "P": (118, 92, 228, 255),
    "V": (162, 138, 255, 255),
    "c": (92, 208, 255, 255),
    "C": (46, 122, 172, 255),
    "w": (212, 240, 255, 255),
}

# Portable handheld reader: rounded portrait device with a violet/cyan ring display.
MOBILE_READER = [
    "................",
    "....OOOOOOOO....",
    "...OBBgggVBbo...",
    "..OBsCpsspCsbo..",
    "..OBspPVVPpsbo..",
    "..OBpPVccVPpbo..",
    "..OBPVckkcVPbo..",
    "..OBVckkkkcVbo..",
    "..OBPVckkcVPbo..",
    "..OBpPVccVPpbo..",
    "..OBspPVVPpsbo..",
    "..OBsCpsspCsbo..",
    "..OBkkkVVkkkbo..",
    "...OddPVVPddo...",
    "....oooooooo....",
    "................",
]

# Wall reader item icon: square glowing panel seen from the front.
WALL_READER_ITEM = [
    "................",
    "...OOOOOOOOOO...",
    "..OBkkkVVkkkBo..",
    ".OksCppssppCsko.",
    ".OkspPVVVVPpsko.",
    ".OkpPVccccVPpko.",
    ".OkPVcwkkwcVPko.",
    ".OkPVwkkkkwVPko.",
    ".OkPVwkkkkwVPko.",
    ".OkPVcwkkwcVPko.",
    ".OkpPVccccVPpko.",
    ".OkspPVVVVPpsko.",
    ".OksCppssppCsko.",
    "..odkkPVVPkkdo..",
    "...oooooooooo...",
    "................",
]

# Block screen face (mapped onto the 14x14 px plate): bezel rim, status LEDs, radial disk.
SCREEN = [
    "dOOOOOOOOOOOOOOd",
    "OkkkkkkVVkkkkkko",
    "Okssssppppssssko",
    "OkssppPPPPppssko",
    "OkspPVVccVVPpsko",
    "OkspVccwwccVpsko",
    "OkpPVcwkkwcVPpko",
    "OkpPcwkkkkwcPpko",
    "OkpPcwkkkkwcPpko",
    "OkpPVcwkkwcVPpko",
    "OkspVccwwccVpsko",
    "OkspPVVccVVPpsko",
    "OkssppPPPPppssko",
    "Okssssppppssssko",
    "okkkkkPVVPkkkkko",
    "dooooooooooooood",
]

# Thin edges and back of the plate: dark indigo shell with subtle vent marks.
SHELL = [
    "bbbbbbbbbbbbbbbb",
    "bddddddddddddddk",
    "bbddddddddddddkk",
    "bbddddddddddddkk",
    "bbddbddddddbddkk",
    "bbddddddddddddkk",
    "bbddddddddddddkk",
    "bbddddddddddddkk",
    "bbddbddddddbddkk",
    "bbddddddddddddkk",
    "bbddddddddddddkk",
    "bbddddddddddddkk",
    "bbddbddddddbddkk",
    "bbddddddddddddkk",
    "bddddddddddddddk",
    "kkkkkkkkkkkkkkkk",
]

ART = {
    "mobile_reader": MOBILE_READER,
    "wall_reader_item": WALL_READER_ITEM,
    "screen": SCREEN,
    "shell": SHELL,
}

TARGETS = {
    "mobile_reader": (
        Path("item") / "artificial_blackhole_mobile_reader.png",
        "artificial_blackhole_mobile_reader_preview.png",
    ),
    "wall_reader_item": (
        Path("item") / "artificial_blackhole_reader.png",
        "artificial_blackhole_reader_item_preview.png",
    ),
    "screen": (
        Path("block") / "artificial_blackhole_reader_screen.png",
        "artificial_blackhole_reader_screen_preview.png",
    ),
    "shell": (
        Path("block") / "artificial_blackhole_reader_shell.png",
        "artificial_blackhole_reader_shell_preview.png",
    ),
}


def build(rows):
    height = len(rows)
    width = len(rows[0])
    image = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    pixels = image.load()
    for y, row in enumerate(rows):
        if len(row) != width:
            raise ValueError(f"row {y}: expected {width} pixels, got {len(row)}")
        for x, char in enumerate(row):
            if char != ".":
                pixels[x, y] = PALETTE[char]
    return image


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for key, (relative, preview_name) in TARGETS.items():
        image = build(ART[key])
        target = TEXTURES / relative
        target.parent.mkdir(parents=True, exist_ok=True)
        image.save(target)
        image.resize((image.width * 16, image.height * 16), Image.NEAREST).save(OUT / preview_name)
        print(f"wrote {target.relative_to(ROOT)} ({image.width}x{image.height})")


if __name__ == "__main__":
    main()
