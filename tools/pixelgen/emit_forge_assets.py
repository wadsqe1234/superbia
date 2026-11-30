"""生成傲慢工坊（9x9 合成台）的全部资源：方块贴图、GUI 背景、blockstate/模型、配方、语言。

**单一坐标来源**：GUI 几何量不再手抄，而是从 Java 侧
`src/main/java/com/superbia/menu/PrideForgeMenu.java` 里解析 `public static final int` 常量。
这样贴图与槽位不可能对不上——改布局只改 Java，然后重跑本脚本。
"""

import json
import re
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "src" / "main" / "resources"
ASSETS = RES / "assets" / "superbia"
DATA = RES / "data" / "superbia"
MENU_JAVA = ROOT / "src" / "main" / "java" / "com" / "superbia" / "menu" / "PrideForgeMenu.java"

# 寰宇冷色调（与物品材质统一）：暗蓝底 + 冷银描边 + 近黑凹槽
BORDER = (0, 0, 0)          # 外框：冷银
BORDER_BRIGHT = (255, 255, 255)   # 高光/产物格
BORDER_DIM = (85, 85, 85)        # 内框
OUTLINE_DARK = (55, 55, 55)        # 面板内衬
PANEL = (198, 198, 198)
PANEL_DARK = (198, 198, 198)
WELL = (139, 139, 139)
SLOT_BEVEL_DARK = (55, 55, 55)
SLOT_BEVEL_LIGHT = (255, 255, 255)

SLOT = 18


def java_constants() -> dict[str, int]:
    src = MENU_JAVA.read_text(encoding="utf-8")
    consts = {}
    for name, value in re.findall(r"public static final int (\w+)\s*=\s*(-?\d+)\s*;", src):
        consts[name] = int(value)
    required = [
        "GRID_X", "GRID_Y", "RESULT_X", "RESULT_Y", "INV_Y", "HOTBAR_Y",
        "IMAGE_WIDTH", "IMAGE_HEIGHT",
    ]
    missing = [k for k in required if k not in consts]
    if missing:
        raise SystemExit(f"PrideForgeMenu.java 缺少常量: {missing}")
    return consts


# ── 方块贴图 ────────────────────────────────────────────────────────────────


def noise_panel(size, base, seed=3):
    import random

    rng = random.Random(seed)
    img = Image.new("RGBA", size, (*base, 255))
    px = img.load()
    for y in range(size[1]):
        for x in range(size[0]):
            d = rng.randint(-4, 4)
            r, g, b = base
            px[x, y] = (max(0, min(255, r + d)), max(0, min(255, g + d)), max(0, min(255, b + d)), 255)
    return img


def block_top() -> Image.Image:
    """顶面：**居中**的 12x12 原版风格九宫格（只占中间，四周留金属边）。

    参考原版工作台：3x3 格各 4px，格间 1px 分界线，整体居中对称。
    """
    img = noise_panel((16, 16), (46, 50, 74), seed=7)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], outline=(10, 11, 18))
    d.rectangle([1, 1, 14, 14], outline=(96, 108, 146))
    d.rectangle([2, 2, 13, 13], fill=(24, 26, 38))
    d.rectangle([2, 2, 13, 13], outline=(70, 78, 108))
    for i in (6, 10):
        d.line([(i, 2), (i, 13)], fill=(70, 78, 108))
        d.line([(2, i), (13, i)], fill=(70, 78, 108))
    for row in range(3):
        for col in range(3):
            d.point((3 + col * 4, 3 + row * 4), fill=(150, 162, 200))
    return img


def block_side() -> Image.Image:
    img = noise_panel((16, 16), (26, 21, 16), seed=11)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], outline=OUTLINE_DARK)
    d.line([(1, 2), (14, 2)], fill=BORDER_DIM)
    d.line([(1, 3), (14, 3)], fill=BORDER)
    d.line([(1, 12), (14, 12)], fill=BORDER)
    d.line([(1, 13), (14, 13)], fill=BORDER_DIM)
    for x in (3, 8, 12):
        d.rectangle([x, 7, x + 1, 8], fill=BORDER_BRIGHT)
        d.point((x, 9), fill=BORDER_DIM)
    return img


def block_bottom() -> Image.Image:
    img = noise_panel((16, 16), (22, 18, 14), seed=19)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], outline=OUTLINE_DARK)
    for i in range(4, 16, 4):
        d.line([(2, i), (13, i)], fill=(34, 28, 22))
    return img


# ── GUI ────────────────────────────────────────────────────────────────────


RESULT_BEVEL_DARK = BORDER_DIM
RESULT_BEVEL_LIGHT = BORDER_BRIGHT


def slot(d: ImageDraw.ImageDraw, x: int, y: int, result: bool = False) -> None:
    """把 18x18 凹槽画在 (x-1, y-1)..(x+16, y+16)，让 **16x16 的物品正好落在内框里**。

    为什么不是画在 (x, y)：Minecraft 把物品按 16x16 画在槽位左上角 (x, y)，
    如果内框从 (x+1, y+1) 开始，物品就会视觉上偏左上 1px（原版也是这个规则，但原版边框
    与底色几乎同色，看不出来；我们的青铜描边对比度高，1px 就刺眼）。
    把内框对齐到 (x, y)，物品正好居中在凹槽里。

    产出格（result=True）用**同样的 18x18 footprint**，只把描边换成金色——不额外画大一圈的
    装饰框，否则视觉上会比其它格子"胖一圈"，与真实栏位大小不符。
    """
    dark = RESULT_BEVEL_DARK if result else SLOT_BEVEL_DARK
    light = RESULT_BEVEL_LIGHT if result else SLOT_BEVEL_LIGHT
    d.rectangle([x - 1, y - 1, x + 16, y + 16], fill=WELL)
    d.line([(x - 1, y - 1), (x + 16, y - 1)], fill=dark)
    d.line([(x - 1, y - 1), (x - 1, y + 16)], fill=dark)
    d.line([(x - 1, y + 16), (x + 16, y + 16)], fill=light)
    d.line([(x + 16, y - 1), (x + 16, y + 16)], fill=light)


def gui(c: dict[str, int]) -> Image.Image:
    """画布宽守 256（Minecraft GUI 贴图惯例）；可见面板贴在左上角（IMAGE_WIDTH x IMAGE_HEIGHT）。

    画布宽度保持 256 的理由：{@code GuiGraphics#blit(tex,x,y,u,v,w,h)} 那个 7 参重载把
    贴图尺寸硬编码成 256x256（源码：this.blit(..., 256, 256)）。Java 侧已经改成显式尺寸重载，
    但出图仍守 256 宽的习惯，避免以后有人改回 7 参重载又踩一次拉伸。
    """
    W, H = 256, 278
    panel_w, panel_h = c["IMAGE_WIDTH"], c["IMAGE_HEIGHT"]
    img = noise_panel((W, H), PANEL, seed=5)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, panel_w - 1, panel_h - 1], outline=BORDER)
    d.rectangle([1, 1, panel_w - 2, panel_h - 2], outline=BORDER_DIM)
    d.rectangle([2, 2, panel_w - 3, panel_h - 3], outline=OUTLINE_DARK)

    # 标题条：从面板顶到网格开始前，给标题留出 15px 左右的高度
    title_bottom = c["GRID_Y"] - 2
    d.rectangle([3, 3, panel_w - 4, title_bottom], fill=PANEL_DARK)
    d.line([(3, title_bottom), (panel_w - 4, title_bottom)], fill=BORDER_DIM)

    for row in range(9):
        for col in range(9):
            slot(d, c["GRID_X"] + col * SLOT, c["GRID_Y"] + row * SLOT)

    rx, ry = c["RESULT_X"], c["RESULT_Y"]
    slot(d, rx, ry, result=True)
    # 网格 → 产物格的指向箭头（原版工作台也有，提示"这里是产出"）
    grid_right = c["GRID_X"] + 9 * SLOT
    if rx > grid_right:
        mid = ry + SLOT // 2
        d.line([(grid_right + 2, mid), (rx - 4, mid)], fill=BORDER_DIM)
        d.line([(rx - 8, mid - 3), (rx - 4, mid)], fill=BORDER_DIM)
        d.line([(rx - 8, mid + 3), (rx - 4, mid)], fill=BORDER_DIM)
        d.point((rx - 5, mid), fill=BORDER_BRIGHT)

    for row in range(3):
        for col in range(9):
            slot(d, c["GRID_X"] + col * SLOT, c["INV_Y"] + row * SLOT)
    for col in range(9):
        slot(d, c["GRID_X"] + col * SLOT, c["HOTBAR_Y"])
    return img


def write_json(path: Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def main() -> None:
    c = java_constants()
    print("geometry from PrideForgeMenu.java:", {k: c[k] for k in
          ("GRID_X", "GRID_Y", "RESULT_X", "RESULT_Y", "INV_Y", "HOTBAR_Y", "IMAGE_WIDTH", "IMAGE_HEIGHT")})

    tex = ASSETS / "textures"
    (tex / "block").mkdir(parents=True, exist_ok=True)
    (tex / "gui").mkdir(parents=True, exist_ok=True)

    block_top().save(tex / "block" / "pride_forge_top.png")
    block_side().save(tex / "block" / "pride_forge_side.png")
    block_bottom().save(tex / "block" / "pride_forge_bottom.png")
    gui(c).save(tex / "gui" / "pride_forge.png")

    write_json(ASSETS / "blockstates" / "pride_forge.json",
               {"variants": {"": {"model": "superbia:block/pride_forge"}}})

    write_json(ASSETS / "models" / "block" / "pride_forge.json", {
        "parent": "minecraft:block/block",
        "textures": {
            "particle": "superbia:block/pride_forge_side",
            "top": "superbia:block/pride_forge_top",
            "side": "superbia:block/pride_forge_side",
            "bottom": "superbia:block/pride_forge_bottom",
        },
        "elements": [{
            "from": [0, 0, 0], "to": [16, 16, 16],
            "faces": {
                "down": {"texture": "#bottom"},
                "up": {"texture": "#top"},
                "north": {"texture": "#side"},
                "south": {"texture": "#side"},
                "west": {"texture": "#side"},
                "east": {"texture": "#side"},
            },
        }],
    })

    write_json(ASSETS / "models" / "item" / "pride_forge.json",
               {"parent": "superbia:block/pride_forge"})

    write_json(DATA / "recipe" / "pride_forge.json", {
        "type": "minecraft:crafting_shaped",
        "category": "misc",
        "pattern": ["NBN", "BTB", "NBN"],
        "key": {
            "N": {"item": "minecraft:netherite_ingot"},
            "B": {"item": "minecraft:gold_block"},
            "T": {"item": "minecraft:crafting_table"},
        },
        "result": {"id": "superbia:pride_forge", "count": 1},
    })

    write_json(DATA / "recipe" / "superbia_ingot.json", {
        "type": "superbia:pride_forge",
        "pattern": [" N ", "NDN", " N "],
        "key": {
            "N": {"item": "minecraft:netherite_ingot"},
            "D": {"item": "minecraft:diamond_block"},
        },
        "result": {"id": "superbia:superbia_ingot", "count": 1},
    })

    print("block textures + gui + models + recipes written")


if __name__ == "__main__":
    main()
