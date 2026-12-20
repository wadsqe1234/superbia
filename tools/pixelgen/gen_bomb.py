"""生成「不稳定星辰物质湮灭弹」16×16 物品贴图与放大预览。"""
from pathlib import Path

from PIL import Image

OUT = Path(r"C:\SD\DSH\superbia\tools\pixelgen\out")
ITEM = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\item")

PALETTE = {
    "K": (16, 14, 24, 255),      # 外轮廓
    "s": (34, 30, 52, 255),      # 暗部
    "m": (64, 58, 96, 255),      # 弹体中调
    "l": (102, 94, 144, 255),    # 弹体亮部
    "h": (172, 164, 214, 255),   # 高光
    "F": (38, 34, 56, 255),      # 尾翼暗
    "f": (82, 74, 112, 255),     # 尾翼亮
    "Y": (246, 198, 82, 255),    # 警示带亮黄
    "y": (184, 132, 46, 255),    # 警示带暗黄
    "P": (214, 152, 255, 255),   # 星辰能量亮紫
    "p": (132, 78, 196, 255),    # 星辰能量深紫
    ".": (0, 0, 0, 0),
}


def build() -> Image.Image:
    grid = [["."] * 16 for _ in range(16)]

    def put(x: int, y: int, c: str) -> None:
        if 0 <= x < 16 and 0 <= y < 16:
            grid[y][x] = c

    # 尾翼：向两侧上方掠起的三角稳定翼
    left_fin = {1: (1, 3), 2: (1, 4), 3: (2, 5), 4: (3, 5)}
    for y, (x0, x1) in left_fin.items():
        for x in range(x0, x1 + 1):
            if y == 1:
                c = "h" if x == 1 else "f"
            elif y == 2:
                c = "f" if x <= 2 else "F"
            elif y == 3:
                c = "f" if x <= 3 else "F"
            else:
                c = "F"
            put(x, y, c)
            put(15 - x, y, c)

    # 弹体（Fat Man 式：尾部收束、弹腹宽、弹头圆钝）
    body = {
        1: (6, 9),
        2: (6, 9),
        3: (6, 9),
        4: (6, 9),
        5: (6, 9),
        6: (5, 10),
        7: (5, 10),
        8: (4, 11),
        9: (4, 11),
        10: (4, 11),
        11: (4, 11),
        12: (4, 11),
        13: (5, 10),
        14: (6, 9),
    }
    for y, (x0, x1) in body.items():
        for x in range(x0, x1 + 1):
            rel = x - x0
            width = x1 - x0 + 1
            if rel >= width - 2:
                c = "s"
            elif rel == 0:
                c = "l"
            elif rel == 1 and y >= 8:
                c = "h" if y in (9, 10) else "l"
            else:
                c = "m"
            put(x, y, c)

    # 连接段高光
    put(6, 5, "h")
    put(6, 6, "h")
    put(6, 7, "h")

    # 弹腹的黄色警示带
    for x in range(4, 12):
        put(x, 8, "Y")
        put(x, 9, "y")
    put(4, 8, "Y")
    put(4, 9, "y")

    # 弹头处的星辰能量核心
    for x in range(5, 11):
        put(x, 12, "p")
        put(x, 13, "p")
    put(6, 12, "P")
    put(7, 12, "P")
    put(8, 12, "P")
    put(9, 12, "P")
    for x in range(6, 10):
        put(x, 13, "P" if x in (7, 8) else "p")
    put(7, 13, "h")

    # 外轮廓：为空且四邻有实体的像素描边
    filled = [[grid[y][x] != "." for x in range(16)] for y in range(16)]
    for y in range(16):
        for x in range(16):
            if filled[y][x]:
                continue
            near = False
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < 16 and 0 <= ny < 16 and filled[ny][nx]:
                    near = True
                    break
            if near:
                grid[y][x] = "K"

    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = PALETTE[grid[y][x]]
    # 物品图标要求弹头朝上、尾翼朝下（生成坐标原本为弹头在下）。
    return img.transpose(Image.Transpose.FLIP_TOP_BOTTOM)


def preview(img: Image.Image) -> Image.Image:
    bg = Image.new("RGBA", (16, 16), (48, 52, 60, 255))
    bg.alpha_composite(img)
    return bg.resize((256, 256), Image.Resampling.NEAREST)


def main() -> None:
    img = build()
    OUT.mkdir(parents=True, exist_ok=True)
    ITEM.mkdir(parents=True, exist_ok=True)
    img.save(ITEM / "unstable_superbia_bomb.png")
    preview(img).save(OUT / "unstable_superbia_bomb_preview.png")


if __name__ == "__main__":
    main()
