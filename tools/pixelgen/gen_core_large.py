"""生成「成型结构」用的方块模型贴图：顶盖 32×32、底面 32×32、侧面动画竖条 32×(32*8)。"""
from pathlib import Path

from PIL import Image, ImageDraw

BLOCK = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\block")
PREV = Path(r"C:\SD\DSH\superbia\tools\pixelgen\out")

S = 32
METAL = (112, 118, 124)
METAL_HI = (150, 157, 164)
METAL_DARK = (78, 84, 90)
RIVET = (176, 183, 190)
BUBBLE = (198, 208, 216)
FRAMES = 8


def plate(shift: int = 0) -> Image.Image:
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for y in range(S):
        for x in range(S):
            band = (x + 2 * y + shift) % 9
            c = METAL_DARK if band == 0 else (METAL_HI if band == 1 else METAL)
            d.point((x, y), (*c, 255))
    d.rectangle([0, 0, S - 1, S - 1], outline=(*METAL_DARK, 255))
    d.rectangle([1, 1, S - 2, S - 2], outline=(*METAL_HI, 255))
    for (x, y) in ((3, 3), (26, 3), (3, 26), (26, 26)):
        d.rectangle([x, y, x + 2, y + 2], fill=(*RIVET, 255), outline=(*METAL_DARK, 255))
        d.point((x + 1, y + 1), fill=(*METAL_DARK, 255))
    return img


def top_lid() -> Image.Image:
    img = plate(0)
    d = ImageDraw.Draw(img)
    d.ellipse([4, 4, 27, 27], outline=(*METAL_DARK, 255))
    d.ellipse([5, 5, 26, 26], outline=(*METAL_HI, 255))
    d.ellipse([9, 9, 22, 22], outline=(*METAL_DARK, 255))
    d.rectangle([13, 2, 18, 6], fill=(*METAL_HI, 255), outline=(*METAL_DARK, 255))
    d.rectangle([14, 5, 17, 8], fill=(*METAL, 255), outline=(*METAL_DARK, 255))
    for i, y in enumerate((13, 16, 19, 22)):
        d.line([(10 + i % 2, y), (21 - i % 2, y)], fill=(*METAL_DARK, 255))
    return img


def side_frame(frame: int) -> Image.Image:
    img = plate(4)
    d = ImageDraw.Draw(img)
    d.rectangle([6, 4, 25, 27], fill=(96, 104, 112, 255), outline=(*METAL_DARK, 255))
    d.line([(7, 5), (24, 5)], fill=(*METAL_HI, 255))
    tracks = [(9, 3), (13, 7), (17, 11), (21, 15), (11, 19), (19, 23), (15, 1)]
    for (bx, by) in tracks:
        y = 26 - ((by + frame * 3) % 22)
        if 5 <= y <= 26:
            d.point((bx, y), fill=(*BUBBLE, 255))
            if bx + 1 <= 24:
                d.point((bx + 1, y), fill=(BUBBLE[0] - 24, BUBBLE[1] - 24, BUBBLE[2] - 24, 255))
    return img


def main() -> None:
    top = top_lid()
    bottom = plate(7)
    ImageDraw.Draw(bottom).rectangle([8, 8, 23, 23], outline=(*METAL_DARK, 255))
    ImageDraw.Draw(bottom).rectangle([10, 10, 21, 21], outline=(*METAL_HI, 255))

    top.save(BLOCK / "cooker_formed_top.png")
    bottom.save(BLOCK / "cooker_formed_bottom.png")

    strip = Image.new("RGBA", (S, S * FRAMES), (0, 0, 0, 0))
    for f in range(FRAMES):
        strip.alpha_composite(side_frame(f), (0, f * S))
    strip.save(BLOCK / "cooker_formed_side.png")
    (BLOCK / "cooker_formed_side.png.mcmeta").write_text(
        '{\n  "animation": {\n    "frametime": 4,\n    "interpolate": false,\n'
        '    "frames": [' + ", ".join(str(i) for i in range(FRAMES)) + ']\n  }\n}\n', encoding="utf-8")

    S2 = 8
    sheet = Image.new("RGBA", (S * S2 * 3 + 40, S * S2 + 20), (40, 42, 48, 255))
    for i, im in enumerate((top, strip.crop((0, 0, S, S)), bottom)):
        sheet.alpha_composite(im.resize((S * S2, S * S2), Image.NEAREST), (10 + i * (S * S2 + 10), 10))
    sheet.save(PREV / "core_large_preview.png")
    print("formed textures written")


if __name__ == "__main__":
    main()
