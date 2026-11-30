"""生成「下界高压锅」的方块贴图（顶/侧/底）与 GUI 贴图。"""
import json
import random
from pathlib import Path

from PIL import Image, ImageDraw

ASSETS = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia")
BLOCK = ASSETS / "textures" / "block"
GUI = ASSETS / "textures" / "gui"
PREV = Path(r"C:\SD\DSH\superbia\tools\pixelgen\out")
for p in (BLOCK, GUI, PREV):
    p.mkdir(parents=True, exist_ok=True)

S = 16
METAL = (126, 132, 138)
METAL_DARK = (96, 101, 106)
METAL_LIGHT = (158, 165, 171)


def metal_plate(seed: int, skull: bool) -> Image.Image:
    rng = random.Random(seed)
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # 底色 + 细噪声
    for y in range(S):
        for x in range(S):
            n = rng.randint(-10, 10)
            base = METAL if (x + y) % 2 == 0 else (METAL[0] - 4, METAL[1] - 4, METAL[2] - 4)
            d.point((x, y), (*[max(0, min(255, c + n)) for c in base], 255))
    # 边框：亮/暗各一边，形成金属质感
    d.line([(0, 0), (S - 1, 0)], fill=(*METAL_LIGHT, 255))
    d.line([(0, 0), (0, S - 1)], fill=(*METAL_LIGHT, 255))
    d.line([(0, S - 1), (S - 1, S - 1)], fill=(*METAL_DARK, 255))
    d.line([(S - 1, 0), (S - 1, S - 1)], fill=(*METAL_DARK, 255))
    # 四角铆钉
    for (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)):
        d.point((x, y), (*METAL_LIGHT, 255))
        d.point((x + 1, y + 1), (*METAL_DARK, 255))

    if skull:
        bone = (222, 217, 205)
        bone_dark = (178, 172, 160)
        socket = (28, 26, 24)
        # 颅骨：上宽下窄
        d.rectangle([5, 4, 10, 8], fill=(*bone, 255))
        d.rectangle([4, 5, 11, 8], fill=(*bone, 255))
        d.rectangle([5, 9, 10, 10], fill=(*bone_dark, 255))
        # 眼窝
        d.rectangle([5, 6, 6, 7], fill=(*socket, 255))
        d.rectangle([9, 6, 10, 7], fill=(*socket, 255))
        # 鼻腔
        d.point((7, 8), fill=(*socket, 255))
        d.point((8, 8), fill=(*socket, 255))
        # 牙缝
        for x in (5, 7, 9):
            d.point((x, 9), fill=(*socket, 255))
        # 上缘高光
        d.line([(5, 4), (10, 4)], fill=(245, 242, 234, 255))
    return img


def glass_side(frames: int = 8) -> Image.Image:
    """灰色玻璃 + 向上浮动气泡（动画竖条）。底噪只生成一次，避免逐帧闪烁。"""
    rng = random.Random(90210)
    glass = (110, 118, 124)
    glass_hi = (146, 155, 162)
    frame = (86, 92, 98)
    bubble = (168, 178, 186)

    plate = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d0 = ImageDraw.Draw(plate)
    for y in range(S):
        for x in range(S):
            n = rng.randint(-6, 6)
            c = glass if (x % 4) else glass_hi
            d0.point((x, y), (max(0, min(255, c[0] + n)),
                              max(0, min(255, c[1] + n)),
                              max(0, min(255, c[2] + n)), 255))
    d0.rectangle([0, 0, S - 1, S - 1], outline=(*frame, 255))
    d0.line([(1, 1), (S - 2, 1)], fill=(*glass_hi, 255))

    tracks = [(rng.randint(3, 12), rng.randint(0, S - 1), rng.choice((1, 2))) for _ in range(5)]

    strip = Image.new("RGBA", (S, S * frames), (0, 0, 0, 0))
    for f in range(frames):
        img = plate.copy()
        d = ImageDraw.Draw(img)
        for (bx, by, speed) in tracks:
            y = (by - f * speed) % S
            d.point((bx, y), fill=(*bubble, 255))
            if bx + 1 < 15:
                d.point((bx + 1, y), fill=(bubble[0] + 16, bubble[1] + 16, bubble[2] + 16, 255))
        strip.alpha_composite(img, (0, f * S))
    return strip


def gui_image() -> Image.Image:
    """176x166 的容器界面，贴在 256x256 画布左上角。"""
    W, H = 176, 166
    img = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    panel = (198, 198, 198)
    light = (255, 255, 255)
    dark = (85, 85, 85)
    well = (139, 139, 139)

    d.rectangle([0, 0, W - 1, H - 1], fill=(*panel, 255))
    # 外框：上左亮、下右暗
    d.line([(0, 0), (W - 1, 0)], fill=(*light, 255))
    d.line([(0, 0), (0, H - 1)], fill=(*light, 255))
    d.line([(0, H - 1), (W - 1, H - 1)], fill=(*dark, 255))
    d.line([(W - 1, 0), (W - 1, H - 1)], fill=(*dark, 255))
    d.line([(1, H - 2), (W - 2, H - 2)], fill=(*dark, 255))
    d.line([(W - 2, 1), (W - 2, H - 2)], fill=(*dark, 255))

    # 三个物品槽的凹陷（菜单坐标 26/71/125, y=35）
    for sx in (26, 71, 125):
        x0, y0 = sx - 1, 35 - 1
        d.rectangle([x0, y0, x0 + 17, y0 + 17], fill=(*well, 255))
        d.line([(x0, y0), (x0 + 17, y0)], fill=(*dark, 255))
        d.line([(x0, y0), (x0, y0 + 17)], fill=(*dark, 255))
        d.line([(x0, y0 + 17), (x0 + 17, y0 + 17)], fill=(*light, 255))
        d.line([(x0 + 17, y0), (x0 + 17, y0 + 17)], fill=(*light, 255))

    # 进度条框：x 8..167, y 62..69
    bx0, by0, bx1, by1 = 8, 62, 167, 69
    d.rectangle([bx0, by0, bx1, by1], fill=(*well, 255))
    d.line([(bx0, by0), (bx1, by0)], fill=(*dark, 255))
    d.line([(bx0, by0), (bx0, by1)], fill=(*dark, 255))
    d.line([(bx0, by1), (bx1, by1)], fill=(*light, 255))
    d.line([(bx1, by0), (bx1, by1)], fill=(*light, 255))

    # 玩家背包区：3x9 + 快捷栏的槽位
    for row in range(3):
        for col in range(9):
            x0, y0 = 8 + col * 18 - 1, 84 + row * 18 - 1
            d.rectangle([x0, y0, x0 + 17, y0 + 17], fill=(*well, 255))
            d.line([(x0, y0), (x0 + 17, y0)], fill=(*dark, 255))
            d.line([(x0, y0), (x0, y0 + 17)], fill=(*dark, 255))
    for col in range(9):
        x0, y0 = 8 + col * 18 - 1, 142 - 1
        d.rectangle([x0, y0, x0 + 17, y0 + 17], fill=(*well, 255))
        d.line([(x0, y0), (x0 + 17, y0)], fill=(*dark, 255))
        d.line([(x0, y0), (x0, y0 + 17)], fill=(*dark, 255))
    return img


def main() -> None:
    top = metal_plate(1, skull=True)
    bottom = metal_plate(2, skull=False)
    side = glass_side(8)

    top.save(BLOCK / "nether_pressure_cooker_top.png")
    bottom.save(BLOCK / "nether_pressure_cooker_bottom.png")
    side.save(BLOCK / "nether_pressure_cooker_side.png")
    (BLOCK / "nether_pressure_cooker_side.png.mcmeta").write_text(json.dumps({
        "animation": {"frametime": 4, "interpolate": False,
                      "frames": [{"index": i} for i in range(8)]}
    }, indent=2) + "\n", encoding="utf-8")

    gui_image().save(GUI / "nether_pressure_cooker.png")

    # 预览：顶 / 侧(第0帧) / 底 / GUI
    scale = 8
    sheet = Image.new("RGBA", (S * scale * 3 + 40, S * scale + 20), (40, 42, 48, 255))
    for i, im in enumerate((top, side.crop((0, 0, S, S)), bottom)):
        sheet.alpha_composite(im.resize((S * scale, S * scale), Image.NEAREST), (10 + i * (S * scale + 10), 10))
    sheet.save(PREV / "cooker_block_preview.png")
    print("textures written")


if __name__ == "__main__":
    main()
