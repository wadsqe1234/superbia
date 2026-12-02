"""生成「本源研究终端」(pride_research_console) 的方块贴图。

三张 16×16：
  * top    —— 屏幕 + 键盘
  * side   —— 类似电脑主机的机箱（散热孔、面板、螺丝）
  * bottom —— 黑灰色金属底

配色与现有机器保持一致（深蓝黑底 + 青色发光），参考 pride_origin_analyst / pride_matter_compressor。
"""
from pathlib import Path

from PIL import Image, ImageDraw

B = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\block")
OUT = Path(r"C:\SD\DSH\superbia\tools\pixelgen\out")

# ── 调色板（与现有机器同一套：深蓝黑 + 青蓝高光） ──
DARK = (12, 14, 20)
BASE = (30, 34, 44)
BASE2 = (44, 50, 64)
EDGE = (96, 120, 150)
SCREEN_DARK = (8, 26, 34)
SCREEN_MID = (16, 60, 78)
GLOW = (95, 214, 255)
GLOW_DIM = (52, 120, 170)
KEY = (58, 64, 84)
KEY_HI = (86, 96, 124)
METAL_D = (26, 28, 34)
METAL = (40, 44, 54)
METAL_HI = (66, 72, 88)
SLOT = (10, 11, 15)


def new() -> Image.Image:
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def frame(draw: ImageDraw.ImageDraw, fill, edge_top=BASE2, edge_side=EDGE) -> None:
    """给整块加一圈立体边框。"""
    draw.rectangle((0, 0, 15, 15), fill=fill)
    draw.line((0, 0, 15, 0), fill=edge_top)
    draw.line((0, 0, 0, 15), fill=edge_side)
    draw.line((15, 1, 15, 15), fill=DARK)
    draw.line((1, 15, 15, 15), fill=DARK)


def top_texture() -> Image.Image:
    img = new()
    d = ImageDraw.Draw(img)
    frame(d, BASE, edge_top=EDGE, edge_side=BASE2)

    # 屏幕：上半部分（x 2..13, y 2..7）
    d.rectangle((2, 2, 13, 7), fill=SCREEN_DARK)
    d.rectangle((3, 3, 12, 6), fill=SCREEN_MID)
    # 屏幕上的"代码行"发光
    for i, (y, x0, x1) in enumerate([(3, 4, 9), (4, 4, 11), (5, 5, 8), (6, 4, 10)]):
        d.line((x0, y, x1, y), fill=GLOW if i % 2 == 0 else GLOW_DIM)
    # 屏幕外框高光
    d.line((2, 1, 13, 1), fill=BASE2)
    d.line((1, 2, 1, 7), fill=BASE2)

    # 键盘区：下半部分（y 9..14），3 排独立按键（每键 1px 宽，留 1px 间隙）
    d.rectangle((2, 8, 13, 14), fill=(18, 20, 28))
    for y in (9, 11, 13):
        d.line((3, y, 12, y), fill=KEY)
        d.line((3, y + 1, 12, y + 1), fill=(30, 33, 42))
        for x in range(3, 13, 2):
            d.point((x, y), fill=KEY_HI)
    # 空格键
    d.rectangle((4, 14, 11, 14), fill=KEY)
    d.line((4, 14, 8, 14), fill=KEY_HI)

    # 屏幕两侧的指示灯
    d.point((14, 3), fill=GLOW)
    d.point((14, 5), fill=GLOW_DIM)

    # 顶面朝向修正：原版 up 面的贴图 v 轴方向与想象相反，整体旋转 180°，
    # 这样玩家放置时「键盘朝向自己、屏幕朝向对面」。
    return img.rotate(180)


def side_texture() -> Image.Image:
    img = new()
    d = ImageDraw.Draw(img)
    frame(d, METAL, edge_top=METAL_HI, edge_side=METAL_HI)

    # 机箱面板：左侧一列竖条 + 右侧散热孔
    d.rectangle((2, 2, 4, 13), fill=METAL_D)
    d.line((2, 2, 2, 13), fill=METAL_HI)
    # 面板上的按钮/指示灯
    d.rectangle((3, 3, 3, 4), fill=GLOW_DIM)
    d.rectangle((3, 6, 3, 6), fill=GLOW)
    d.rectangle((3, 9, 3, 9), fill=(120, 40, 40))

    # 散热孔：横向细槽
    for y in range(3, 13, 2):
        d.line((6, y, 14, y), fill=SLOT)
        d.line((6, y + 1, 14, y + 1), fill=(52, 56, 68))
    # 螺丝
    for (x, y) in ((1, 1), (14, 1), (1, 14), (14, 14)):
        d.point((x, y), fill=METAL_HI)
    return img


def bottom_texture() -> Image.Image:
    img = new()
    d = ImageDraw.Draw(img)
    frame(d, METAL_D, edge_top=METAL, edge_side=METAL)

    # 中间一块略微不同的深色底（设备铭牌感）
    d.rectangle((3, 3, 12, 12), fill=(22, 24, 30))
    # 四角的脚垫
    for (x, y) in ((2, 2), (12, 2), (2, 12), (12, 12)):
        d.rectangle((x, y, x + 1, y + 1), fill=(14, 15, 19))
    # 淡淡的横向纹理
    for y in range(4, 12, 3):
        d.line((4, y, 11, y), fill=(28, 30, 38))
    return img


def preview(images: dict[str, Image.Image]) -> None:
    S = 14
    sheet = Image.new("RGBA", (3 * (16 * S + 12) + 12, 16 * S + 30), (40, 42, 48, 255))
    d = ImageDraw.Draw(sheet)
    for i, (name, img) in enumerate(images.items()):
        x = 12 + i * (16 * S + 12)
        d.text((x, 8), name, fill=(230, 230, 240, 255))
        sheet.alpha_composite(img.resize((16 * S, 16 * S), Image.NEAREST), (x, 22))
    sheet.save(OUT / "research_console_faces.png")


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    faces = {
        "top (screen+keys)": top_texture(),
        "side (pc case)": side_texture(),
        "bottom (metal)": bottom_texture(),
    }
    faces["top (screen+keys)"].save(B / "pride_research_console_top.png")
    faces["side (pc case)"].save(B / "pride_research_console_side.png")
    faces["bottom (metal)"].save(B / "pride_research_console_bottom.png")
    preview(faces)
    print("written 3 textures + preview")
