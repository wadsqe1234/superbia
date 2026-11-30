"""盔甲贴图对称规则（已确认，固化）。

规则：
  * 头部 / 躯干的 顶/底/前/后：各自左右镜像（左半 -> 右半）
  * 侧面：躯干侧面 **4 像素宽**（16,20)-(19,31) 与 (28,20)-(31,31)，右 -> 左翻转
          头部侧面 8 像素宽（0,8)-(7,15) 与 (16,8)-(23,15)，右 -> 左翻转
  * 手臂：原版运行时镜像，不要动
  * 护腿 / 靴子（layer_2）本就对称，不要动
执行顺序：先侧面，再顶/底/前/后（避免侧面覆盖正面/背面）。
"""
from pathlib import Path
from PIL import Image

RES = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\models\armor")


def mirror_in_place(im, x, y, w, h):
    px = im.load()
    half = w // 2
    for row in range(y, y + h):
        for i in range(half):
            px[x + half + i, row] = px[x + half - 1 - i, row]


def mirror_onto(im, sx, sy, w, h, dx, dy):
    im.paste(im.crop((sx, sy, sx + w, sy + h)).transpose(Image.FLIP_LEFT_RIGHT), (dx, dy))


def symmetrize(im):
    mirror_onto(im, 16, 20, 4, 12, 28, 20)      # 躯干右 -> 左（宽 4！）
    mirror_onto(im, 0, 8, 8, 8, 16, 8)          # 头部右 -> 左
    for rect in ((8, 0, 8, 8), (16, 0, 8, 8), (8, 8, 8, 8), (24, 8, 8, 8),
                 (28, 16, 8, 4), (36, 16, 8, 4), (20, 20, 8, 12), (32, 20, 8, 12)):
        mirror_in_place(im, *rect)
    return im


if __name__ == "__main__":
    for name in ("superbia_layer_1.png",):
        p = RES / name
        symmetrize(Image.open(p).convert("RGBA")).save(p)
        print("symmetrized", name)
