"""块与锻造模板材质重做：
 1) 块：以原版下界合金块为基础，**按亮度做对比度归一化**后再映射到傲慢锭色板，保住立体明暗
 2) 锻造模板（artificial_bedrock_smithing_template）：灰底 + 亮紫箭头，保留像素格色差
"""
import io
import zipfile
from pathlib import Path

from PIL import Image

CLIENT = Path(r"C:\Users\wadsqe1234\.gradle\caches\neoformruntime\artifacts\minecraft_1.21.1_client.jar")
A = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures")
PREV = Path(r"C:\SD\DSH\superbia\tools\pixelgen\out")

SIZE = 16

# 更"拉得开"的 8 阶蓝紫（含近黑与近白），保证明暗层次
BLOCK_PALETTE = [
    (10, 12, 22), (22, 26, 44), (34, 42, 68), (48, 58, 92),
    (66, 80, 124), (92, 108, 156), (126, 144, 192), (172, 186, 222),
]

GREY_PALETTE = [
    (28, 28, 30), (46, 46, 48), (66, 66, 68), (88, 88, 90),
    (110, 110, 112), (134, 134, 136), (162, 162, 164), (196, 196, 198),
]

ARROW_PALETTE = [
    (74, 30, 120), (112, 44, 176), (150, 62, 224), (190, 92, 255),
    (222, 140, 255), (246, 198, 255),
]


def vanilla(name: str) -> Image.Image:
    with zipfile.ZipFile(CLIENT) as z:
        raw = z.read(f"assets/minecraft/textures/{name}.png")
    img = Image.open(io.BytesIO(raw)).convert("RGBA")
    return img if img.size == (SIZE, SIZE) else img.resize((SIZE, SIZE), Image.NEAREST)


def lums(img: Image.Image) -> list[float]:
    px = img.load()
    out = []
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            if a:
                out.append((0.299 * r + 0.587 * g + 0.114 * b) / 255.0)
    return out


def remap_contrast(img: Image.Image, palette: list[tuple[int, int, int]]) -> Image.Image:
    """把原图亮度拉伸到 0..1 后再映射，避免"整体偏暗/偏亮"导致的扁平。"""
    vals = lums(img)
    lo, hi = min(vals), max(vals)
    span = max(1e-6, hi - lo)
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    src, dst = img.load(), out.load()
    n = len(palette) - 1
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = src[x, y]
            if a == 0:
                continue
            lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            t = (lum - lo) / span
            dst[x, y] = (*palette[min(n, max(0, round(t * n)))], a)
    return out


def build_block() -> None:
    base = vanilla("block/netherite_block")
    block = remap_contrast(base, BLOCK_PALETTE)
    block.save(A / "block" / "superbia_block_base.png")
    print("block base rewritten with contrast normalization")


def build_template() -> None:
    tmpl = vanilla("item/netherite_upgrade_smithing_template")
    tp = tmpl.load()

    def is_arrow(r: int, g: int, b: int) -> bool:
        return g > 110 and b > 120 and r < g - 30 and b > r + 40

    # 先算非箭头部分的亮度范围，用于拉伸
    vals = [((0.299 * tp[x, y][0] + 0.587 * tp[x, y][1] + 0.114 * tp[x, y][2]) / 255.0)
            for y in range(SIZE) for x in range(SIZE)
            if tp[x, y][3] and not is_arrow(*tp[x, y][:3])]
    lo, hi = min(vals), max(vals)
    span = max(1e-6, hi - lo)

    out = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    op = out.load()
    for y in range(SIZE):
        for x in range(SIZE):
            r, g, b, a = tp[x, y]
            if a == 0:
                continue
            if is_arrow(r, g, b):
                lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
                idx = min(len(ARROW_PALETTE) - 1, max(0, round(lum * (len(ARROW_PALETTE) - 1))))
                op[x, y] = (*ARROW_PALETTE[idx], 255)
            else:
                lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
                t = (lum - lo) / span
                idx = min(len(GREY_PALETTE) - 1, max(0, round(t * (len(GREY_PALETTE) - 1))))
                op[x, y] = (*GREY_PALETTE[idx], 255)

    out.save(A / "item" / "artificial_bedrock_smithing_template.png")
    print("smithing template rewritten (grey base)")


def preview() -> None:
    S = 12
    block = Image.open(A / "block" / "superbia_block_base.png").convert("RGBA")
    tmpl = Image.open(A / "item" / "artificial_bedrock_smithing_template.png").convert("RGBA")
    sheet = Image.new("RGBA", (SIZE * S * 2 + 30, SIZE * S + 20), (40, 42, 48, 255))
    sheet.alpha_composite(block.resize((SIZE * S, SIZE * S), Image.NEAREST), (10, 10))
    sheet.alpha_composite(tmpl.resize((SIZE * S, SIZE * S), Image.NEAREST), (SIZE * S + 20, 10))
    sheet.save(PREV / "block_template_preview.png")


if __name__ == "__main__":
    build_block()
    build_template()
    preview()
