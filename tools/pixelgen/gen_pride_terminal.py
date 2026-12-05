"""生成「私人智能终端」物品贴图（16×16 手机样式，沿用 mod 配色，v2 精修）。"""
from pathlib import Path

from PIL import Image, ImageDraw

OUT = Path(r"C:\SD\DSH\superbia\tools\pixelgen\out")
ITEM = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\item")

OUTLINE = (108, 128, 160)
BODY_HI = (60, 68, 86)
BODY = (38, 42, 54)
BODY_LO = (20, 22, 28)
BEZEL = (16, 18, 24)
SCREEN = (8, 18, 28)
GLOW = (95, 214, 255)
DIM = (44, 98, 140)
DIM2 = (30, 66, 96)


def build() -> Image.Image:
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    # 外轮廓（机身）
    d.rounded_rectangle((4, 0, 11, 15), radius=2, fill=BODY_LO)
    d.rounded_rectangle((4, 1, 11, 14), radius=2, fill=BODY, outline=OUTLINE, width=1)

    # 立体感：顶/左高光，底/右阴影
    d.line((5, 1, 10, 1), fill=BODY_HI)
    d.line((4, 2, 4, 12), fill=BODY_HI)
    d.line((11, 2, 11, 13), fill=BODY_LO)
    d.line((5, 14, 10, 14), fill=BODY_LO)

    # 听筒 + 前置摄像头
    d.line((7, 2, 8, 2), fill=BEZEL)
    d.point((10, 2), fill=(90, 120, 150))

    # 屏幕外框 + 屏幕
    d.rectangle((5, 3, 10, 11), fill=BEZEL)
    d.rectangle((5, 4, 10, 10), fill=SCREEN)

    # 状态栏
    d.line((6, 4, 9, 4), fill=DIM2)
    d.point((9, 4), fill=GLOW)

    # 三条“内容行”：标题条 + 两行正文
    d.line((6, 6, 9, 6), fill=GLOW)
    d.line((6, 7, 8, 7), fill=DIM)
    d.line((6, 9, 9, 9), fill=DIM2)
    d.line((6, 10, 7, 10), fill=DIM2)

    # 底部 Home 条 + 返回点
    d.line((7, 12, 8, 12), fill=BODY_HI)
    d.point((5, 12), fill=BODY_LO)
    d.point((10, 12), fill=BODY_LO)

    # 侧键
    d.point((12, 4), fill=BODY_HI)
    d.point((12, 5), fill=BODY_HI)
    d.point((3, 8), fill=BODY_LO)
    d.point((3, 9), fill=BODY_LO)
    return img


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    ITEM.mkdir(parents=True, exist_ok=True)
    icon = build()
    icon.save(ITEM / "pride_terminal.png")
    icon.resize((16 * 16, 16 * 16), Image.NEAREST).save(OUT / "pride_terminal_preview.png")
    print("wrote item texture + preview")
