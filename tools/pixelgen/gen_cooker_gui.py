"""重画 GUI：液位条背景改浅色。"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw

GUI = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\gui")
PREV = Path(r"C:\SD\DSH\superbia\tools\pixelgen\out")

W, H = 190, 216
PANEL = (198, 198, 198)
LIGHT = (255, 255, 255)
DARK = (85, 85, 85)
WELL = (139, 139, 139)


def well(d, x0, y0, w=18, h=18):
    d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=(*WELL, 255))
    d.line([(x0, y0), (x0 + w - 1, y0)], fill=(*DARK, 255))
    d.line([(x0, y0), (x0, y0 + h - 1)], fill=(*DARK, 255))
    d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=(*LIGHT, 255))
    d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=(*LIGHT, 255))


def main() -> None:
    img = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    d.rectangle([0, 0, W - 1, H - 1], fill=(*PANEL, 255))
    d.line([(0, 0), (W - 1, 0)], fill=(*LIGHT, 255))
    d.line([(0, 0), (0, H - 1)], fill=(*LIGHT, 255))
    d.line([(0, H - 1), (W - 1, H - 1)], fill=(*DARK, 255))
    d.line([(W - 1, 0), (W - 1, H - 1)], fill=(*DARK, 255))
    d.line([(1, H - 2), (W - 2, H - 2)], fill=(*DARK, 255))
    d.line([(W - 2, 1), (W - 2, H - 2)], fill=(*DARK, 255))

    # 左侧竖向岩浆槽：内底色改成**浅灰**，这样空槽时也能看清刻度线
    well(d, 8, 30, 12, 64)
    d.rectangle([10, 32, 17, 91], fill=(176, 176, 176, 255))

    for sx in (38, 90, 146):
        well(d, sx - 1, 30 - 1)

    ax, ay = 116, 36
    d.rectangle([ax, ay + 3, ax + 14, ay + 5], fill=(*DARK, 255))
    for i, half in enumerate((4, 3, 2, 1, 1, 0)):
        d.line([(ax + 14 + i, ay + 4 - half), (ax + 14 + i, ay + 4 + half)], fill=(*DARK, 255))
    d.line([(ax, ay + 3), (ax + 14, ay + 3)], fill=(150, 150, 150, 255))

    well(d, 8, 98, 168, 8)
    d.rectangle([10, 100, 173, 103], fill=(48, 48, 48, 255))

    for row in range(3):
        for col in range(9):
            well(d, 8 + col * 18 - 1, 134 + row * 18 - 1)
    for col in range(9):
        well(d, 8 + col * 18 - 1, 192 - 1)

    img.save(GUI / "nether_pressure_core.png")
    S = 3
    img.crop((0, 0, W, H)).resize((W * S, H * S), Image.NEAREST).save(PREV / "cooker_gui_preview.png")
    print("gui rewritten (lighter lava background)")


if __name__ == "__main__":
    main()
