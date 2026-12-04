"""研发界面静态视觉稿 v2（420×300 逻辑尺寸，2 倍预览）。

布局调整：
  * 顶部：4 个等级页签
  * 中部：星空网格区（6 列 × 4 行，节点 32×32，间隔 56 ≈ 原版 2 倍）
  * 底部：详情面板（标题 / 描述 / 目标与进度 / 解锁内容）
"""
import math
import random
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

OUT = Path(r"C:\SD\DSH\superbia\tools\pixelgen\out")
ASSETS_GUI = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\gui\research")
ITEM_TEX = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\item")
BLOCK_TEX = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\block")

S = 2
W, H = 440, 300
HEADER = 26
DETAIL_H = 76
ICON = 32
STEP = 56
ORIGIN_X, ORIGIN_Y = 26, 22

FONT_PATHS = [r"C:\Windows\Fonts\msyh.ttc", r"C:\Windows\Fonts\simhei.ttf"]


def font(size: int) -> ImageFont.FreeTypeFont:
    for p in FONT_PATHS:
        if Path(p).exists():
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()


def starfield(w: int, h: int, seed: int = 11) -> Image.Image:
    rng = random.Random(seed)
    img = Image.new("RGBA", (w, h), (10, 11, 22, 255))
    px = img.load()
    for y in range(h):
        for x in range(w):
            d = math.hypot(x - w * 0.32, y - h * 0.35) / (w * 0.8)
            k = max(0.0, 1.0 - d)
            px[x, y] = (int(10 + 20 * k), int(11 + 16 * k), int(22 + 38 * k), 255)
    d = ImageDraw.Draw(img)
    for _ in range(int(w * h / 200)):
        x, y = rng.randrange(w), rng.randrange(h)
        v = rng.randint(60, 190)
        d.point((x, y), fill=(v, v, min(255, v + 30), 255))
    for _ in range(22):
        x, y = rng.randrange(w), rng.randrange(h)
        d.ellipse((x - 1, y - 1, x + 1, y + 1), fill=(225, 235, 255, 255))
    return img


def icon(name: str, size: int) -> Image.Image:
    for folder in (ITEM_TEX, BLOCK_TEX):
        p = folder / f"{name}.png"
        if p.exists():
            img = Image.open(p).convert("RGBA")
            if img.height > 16:
                img = img.crop((0, 0, 16, 16))
            return img.resize((size, size), Image.NEAREST)
    return Image.new("RGBA", (size, size), (90, 90, 100, 255))


def grey(img: Image.Image) -> Image.Image:
    alpha = img.split()[3]
    g = img.convert("L").convert("RGBA")
    g.putalpha(alpha)
    # 压暗
    px = g.load()
    for y in range(g.height):
        for x in range(g.width):
            r, gg, b, a = px[x, y]
            px[x, y] = (int(r * 0.55), int(gg * 0.55), int(b * 0.6), a)
    return g


def lock(d: ImageDraw.ImageDraw, cx: int, cy: int):
    col = (215, 215, 225, 255)
    d.arc((cx - 5 * S, cy - 9 * S, cx + 5 * S, cy + 3 * S), 180, 360, fill=col, width=2 * S)
    d.rectangle((cx - 7 * S, cy - 2 * S, cx + 7 * S, cy + 8 * S), fill=(18, 19, 26, 235),
                outline=col, width=2 * S)


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    ASSETS_GUI.mkdir(parents=True, exist_ok=True)

    grid_h = H - HEADER - 10 - DETAIL_H - 8
    bg = starfield(W - 16, grid_h)
    bg.save(ASSETS_GUI / "bg_basic.png")

    canvas = Image.new("RGBA", (W * S, H * S), (0, 0, 0, 0))
    d = ImageDraw.Draw(canvas)
    d.rounded_rectangle((0, 0, W * S - 1, H * S - 1), radius=8, fill=(36, 36, 42, 255),
                        outline=(120, 120, 132, 255), width=3)

    # ── 页签 ──
    tabs = ["初级研发", "进阶研发", "高级研发", "终极研发"]
    tw = 100
    for i, label in enumerate(tabs):
        x = 8 + i * (tw + 5)
        active = i == 0
        d.rounded_rectangle((x * S, 4 * S, (x + tw) * S, (HEADER + 2) * S), radius=5,
                            fill=(62, 62, 74, 255) if active else (28, 28, 34, 255),
                            outline=(160, 160, 175, 255) if active else (78, 78, 90, 255), width=2)
        d.text(((x + tw / 2) * S, (4 + (HEADER - 2) / 2 + 1) * S), label, font=font(13 * S),
               anchor="mm", fill=(242, 242, 252, 255) if active else (145, 145, 158, 255))

    # ── 网格区 ──
    gx0, gy0 = 8, HEADER + 8
    canvas.alpha_composite(bg.resize(((W - 16) * S, grid_h * S), Image.NEAREST), (gx0 * S, gy0 * S))
    d.rectangle((gx0 * S, gy0 * S, (W - 8) * S, (gy0 + grid_h) * S),
                outline=(110, 110, 124, 255), width=2)

    def pos(col: int, row: int) -> tuple[int, int]:
        return (gx0 + ORIGIN_X + col * STEP) * S, (gy0 + ORIGIN_Y + row * STEP) * S

    nodes = {
        "forge": ("pride_crafting_table", 0, 0, "completed"),
        "bedrock": ("artificial_bedrock", 1, 0, "completed"),
        "core": ("pride_gold_core", 2, 0, "available"),
        "compressor": ("pride_matter_compressor", 1, 1, "available"),
        "hole": ("tiny_artificial_blackhole", 2, 1, "progress"),
        "lab": ("dark_matter_lab", 3, 1, "locked"),
        "darkmatter": ("artificial_dark_matter", 4, 1, "locked"),
        "galaxy": ("galaxy_in_jar", 5, 1, "locked"),
        "sword": ("superbia_sword", 1, 2, "locked"),
        "armor": ("superbia_helmet", 2, 2, "locked"),
    }
    edges = [
        ("forge", "bedrock"), ("bedrock", "core"),
        ("forge", "compressor"), ("compressor", "hole"),
        ("forge", "lab"), ("lab", "darkmatter"), ("darkmatter", "galaxy"),
        ("compressor", "sword"), ("sword", "armor"),
    ]

    for a, b in edges:
        ax, ay = pos(nodes[a][1], nodes[a][2])
        bx, by = pos(nodes[b][1], nodes[b][2])
        col = (170, 170, 182, 255) if nodes[a][3] == "completed" else (78, 78, 92, 255)
        if ay == by:
            d.line((ax + ICON * S, (ay + ICON // 2) * S, bx, (by + ICON // 2) * S), fill=col, width=2 * S)
        else:
            d.line(((ax + ICON // 2) * S, (ay + ICON) * S, (bx + ICON // 2) * S, by), fill=col, width=2 * S)

    for name, (icon_name, col, row, state) in nodes.items():
        x, y = pos(col, row)
        size = ICON * S
        if state == "completed":
            fill, outline = (54, 47, 30, 240), (226, 184, 76, 255)
        elif state in ("available", "progress"):
            fill, outline = (32, 34, 44, 240), (205, 205, 216, 255)
        else:
            fill, outline = (22, 23, 30, 240), (88, 88, 100, 255)
        d.rounded_rectangle((x, y, x + size, y + size), radius=4, fill=fill, outline=outline, width=2 * S)

        img = icon(icon_name, int(size * 0.66))
        if state == "locked":
            img = grey(img)
        canvas.alpha_composite(img, (x + (size - img.width) // 2, y + (size - img.height) // 2))

        if state == "locked":
            lock(d, x + size - 9 * S, y + size - 9 * S)
        if state == "progress":
            bx0, by0 = x + 3 * S, y + size + 3 * S
            bw = size - 6 * S
            d.rectangle((bx0, by0, bx0 + bw, by0 + 5 * S), fill=(18, 18, 24, 255))
            d.rectangle((bx0, by0, bx0 + int(bw * 0.6), by0 + 5 * S), fill=(126, 222, 142, 255))
            d.rectangle((bx0, by0, bx0 + bw, by0 + 5 * S), outline=(90, 90, 102, 255), width=1)

    # ── 底部详情面板 ──
    dy = H - DETAIL_H - 6
    d.rounded_rectangle((8 * S, dy * S, (W - 8) * S, (H - 6) * S), radius=6,
                        fill=(20, 21, 28, 240), outline=(118, 118, 130, 255), width=2)
    f_title, f_small = font(13 * S), font(10 * S)
    d.text((16 * S, (dy + 8) * S), "核心的解析", font=f_title, fill=(240, 214, 120, 255))
    d.text((16 * S, (dy + 26) * S), "拆解并理解核心的构造。", font=f_small, fill=(165, 165, 178, 255))

    lines = [("收集 金核心", "1 / 1", True), ("击杀 僵尸", "13 / 20", False),
             ("望远镜观察 末影人（2 秒）", "0 / 3", False)]
    yy = dy + 42
    for label, prog, done in lines:
        col = (128, 220, 148, 255) if done else (198, 198, 210, 255)
        d.text((16 * S, yy * S), ("✔ " if done else "• ") + label, font=f_small, fill=col)
        w = d.textlength(("✔ " if done else "• ") + label, font=f_small)
        d.text((16 * S + w + 6 * S, yy * S), prog, font=f_small, fill=col)
        yy += 11

    d.text(((W - 16) * S, (dy + 8) * S), "解锁：核心配方组", font=f_small, anchor="ra",
           fill=(150, 200, 242, 255))
    d.text(((W - 16) * S, (dy + 24) * S), "状态：进行中", font=f_small, anchor="ra",
           fill=(205, 205, 216, 255))

    canvas.save(OUT / "research_gui_mockup.png")
    print("saved", OUT / "research_gui_mockup.png", canvas.size)
    print("bg", bg.size)


if __name__ == "__main__":
    main()
