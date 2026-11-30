"""校验 pride_forge GUI 贴图的槽位布局与 PrideForgeMenu 的常量逐格对齐。

坐标不再手抄：直接从 Java 源解析常量，所以这个脚本同时充当"贴图与代码是否漂移"的守卫。
绘制规则见 emit_forge_assets.py：18x18 凹槽，左上 1px 纯黑 (0,0,0)，右下 1px 亮边 (58,46,24)。
"""

import re
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
MENU_JAVA = ROOT / "src" / "main" / "java" / "com" / "superbia" / "menu" / "PrideForgeMenu.java"
GUI = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures" / "gui" / "pride_forge.png"

DARK = (0, 0, 0, 255)
LIGHT = (58, 46, 24, 255)
WELL = (8, 9, 16, 255)
SLOT = 18


def java_constants() -> dict[str, int]:
    src = MENU_JAVA.read_text(encoding="utf-8")
    consts = {k: int(v) for k, v in re.findall(r"public static final int (\w+)\s*=\s*(-?\d+)\s*;", src)}
    for key in ("GRID_X", "GRID_Y", "RESULT_X", "RESULT_Y", "INV_Y", "HOTBAR_Y", "IMAGE_WIDTH", "IMAGE_HEIGHT"):
        if key not in consts:
            raise SystemExit(f"缺少常量 {key}")
    return consts


def main() -> int:
    c = java_constants()
    img = Image.open(GUI).convert("RGBA")
    px = img.load()
    w, h = img.size

    problems = []
    # 画布宽度必须是 256（Minecraft GUI 贴图惯例），可见面板为 IMAGE_WIDTH x IMAGE_HEIGHT
    if w != 256:
        problems.append(f"画布宽 {w} != 256（7 参 blit 会按 /256 采样而拉伸）")
    if h < c["IMAGE_HEIGHT"]:
        problems.append(f"画布高 {h} < 面板高 {c['IMAGE_HEIGHT']}")
    if c["IMAGE_WIDTH"] > w:
        problems.append(f"面板宽 {c['IMAGE_WIDTH']} 超出画布 {w}")

    expected: list[tuple[str, int, int]] = []
    for row in range(9):
        for col in range(9):
            expected.append((f"grid[{row}][{col}]", c["GRID_X"] + col * SLOT, c["GRID_Y"] + row * SLOT))
    expected.append(("result", c["RESULT_X"], c["RESULT_Y"]))
    for row in range(3):
        for col in range(9):
            expected.append((f"inv[{row}][{col}]", c["GRID_X"] + col * SLOT, c["INV_Y"] + row * SLOT))
    for col in range(9):
        expected.append((f"hotbar[{col}]", c["GRID_X"] + col * SLOT, c["HOTBAR_Y"]))

    bad = []
    for name, x, y in expected:
        # 凹槽内框对齐到槽位左上角 (x, y)，描边在 (x-1, y-1)..(x+16, y+16)。
        # 产出格的描边换成金色，所以这里只断言结构性事实（内框是凹槽色、描边不同于内框），
        # 不绑定具体颜色，避免"改了配色校验就红"。
        if x < 1 or y < 1 or x + 16 >= w or y + 16 >= h:
            bad.append((name, x, y, "out of canvas"))
            continue
        ok_inner = px[x, y] == WELL and px[x + 15, y + 15] == WELL
        ok_bevel = px[x - 1, y - 1] != WELL and px[x + 16, y + 16] != WELL
        if not (ok_inner and ok_bevel):
            bad.append((name, x, y, px[x, y], px[x - 1, y - 1], px[x + 16, y + 16]))

    print(f"canvas {w}x{h}  slots checked {len(expected)}")
    if problems:
        for p in problems:
            print("  PROBLEM:", p)
    if bad:
        print(f"  MISALIGNED {len(bad)}")
        for item in bad[:8]:
            print("   ", item)
        return 1

    holes = [
        (col, row)
        for row in range(9)
        for col in range(9)
        if px[c["GRID_X"] + col * SLOT + 8, c["GRID_Y"] + row * SLOT + 8] != WELL
    ]
    if holes:
        print("  网格内异常格子:", holes)
        return 1

    print("OK: 贴图与 PrideForgeMenu 常量逐格对齐，网格无漏画")
    return 0 if not problems else 1


if __name__ == "__main__":
    sys.exit(main())
