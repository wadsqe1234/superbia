"""
盔甲星空特效的**像素格遮罩**生成器。

星空本身是着色器按视线方向程序化生成的（见 `cosmic_armor.fsh`），
遮罩只决定"哪些像素格允许出星点"：遮罩里 alpha=255 的像素才会发光，
其余直接 discard。所以"只在部分像素格上出星空"完全由这张图控制。

遮罩与盔甲贴图同一个 64x32 UV 布局，因此：
  - 遮罩必须落在盔甲自身的不透明像素内，否则会在空气里画出星点（脚本强制取交集）；
  - 想换图案 → 改这里重新生成，或直接手改输出的 PNG。

两套预设（输出文件名不同，Java 侧用常量选择，切换不用重跑脚本）：
  plates —— 甲板面：非青色装饰、非紫色的"平板"像素，并向内腐蚀 1 像素避开 UV 接缝。
            覆盖面大，观感是"盔甲表面浮着星空"。
  accent —— 只点亮青色宝石/铆钉那一小片（沿用项目原有的
            `textures/mask/superbia_layer_x_mask.png`，layer_1 49 px / layer_2 7 px）。
            观感是"宝石里藏着星空"，覆盖面极小。

输出：textures/models/armor/superbia_star_cells_{plates,accent}_{1,2}.png
预览：tools/pixelgen/out/star_cells_preview.png（左=原盔甲，中=遮罩，右=叠色示意）
"""

from __future__ import annotations

from pathlib import Path

from PIL import Image

ROOT = Path(r"C:\SD\DSH\superbia")
TEX = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures"
ARMOR = TEX / "models" / "armor"
MASK = TEX / "mask"
OUT_PREVIEW = ROOT / "tools" / "pixelgen" / "out"

W, H = 64, 32
BIG = 16


def opaque(base: Image.Image) -> list[list[bool]]:
    px = base.load()
    return [[px[x, y][3] > 0 for x in range(W)] for y in range(H)]


def erode(sel: list[list[bool]], opaque_px: list[list[bool]]) -> list[list[bool]]:
    """向内腐蚀 1 像素：去掉与"非本遮罩"或透明像素相邻的边，避开 UV 接缝的拉伸。"""
    out = [[False] * W for _ in range(H)]
    for y in range(H):
        for x in range(W):
            if not sel[y][x]:
                continue
            ok = True
            for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                ny, nx = y + dy, x + dx
                if 0 <= ny < H and 0 <= nx < W:
                    if not opaque_px[ny][nx]:
                        ok = False
                        break
                # 图像边界视为"接缝"，同样不收
                if ny < 0 or ny >= H or nx < 0 or nx >= W:
                    ok = False
                    break
            out[y][x] = ok
    return out


def plates_mask(base: Image.Image) -> list[list[bool]]:
    px = base.load()
    op = opaque(base)
    sel = [[False] * W for _ in range(H)]
    for y in range(H):
        for x in range(W):
            if not op[y][x]:
                continue
            r, g, b, _ = px[x, y]
            # 青色宝石/铆钉：g、b 明显高于 r；紫色点缀：r、b 高而 g 低
            is_cyan = g > r + 25 and b > r + 25
            is_purple = r > 60 and b > 60 and g < r - 20
            if not is_cyan and not is_purple:
                sel[y][x] = True
    return erode(sel, op)


def accent_mask(layer: int, base: Image.Image) -> list[list[bool]]:
    m = Image.open(MASK / f"superbia_layer_{layer}_mask.png").convert("RGBA")
    mpx = m.load()
    op = opaque(base)
    sel = [[mpx[x, y][3] > 0 and op[y][x] for x in range(W)] for y in range(H)]
    return sel


def write_mask(layer: int, name: str, sel: list[list[bool]]) -> Path:
    out = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    px = out.load()
    for y in range(H):
        for x in range(W):
            if sel[y][x]:
                px[x, y] = (255, 255, 255, 255)
    p = ARMOR / f"superbia_star_cells_{name}_{layer}.png"
    out.save(p)
    return p


def preview(layer: int, variants: dict[str, list[list[bool]]], base: Image.Image) -> None:
    cols = 1 + len(variants)
    sheet = Image.new("RGB", (W * BIG * cols + 12 * (cols - 1), H * BIG), (24, 24, 30))
    tiles = [base]
    for sel in variants.values():
        marked = base.copy()
        mpx = marked.load()
        for y in range(H):
            for x in range(W):
                if sel[y][x]:
                    r, g, b, a = mpx[x, y]
                    # 示意：星点用亮白，便于判断"这些格子会长星"
                    mpx[x, y] = (min(255, r + 130), min(255, g + 150), 255, 255)
        tiles.append(marked)
    for i, im in enumerate(tiles):
        tile = Image.new("RGBA", im.size, (10, 10, 16, 255))
        tile.alpha_composite(im)
        sheet.paste(tile.convert("RGB").resize((W * BIG, H * BIG), Image.NEAREST),
                    (i * (W * BIG + 12), 0))
    p = OUT_PREVIEW / f"star_cells_preview_layer_{layer}.png"
    sheet.save(p)
    print(f"  preview -> {p.name}  (左:原甲  中:plates  右:accent)")


def main() -> None:
    OUT_PREVIEW.mkdir(parents=True, exist_ok=True)
    for layer in (1, 2):
        base = Image.open(ARMOR / f"superbia_layer_{layer}.png").convert("RGBA")
        variants = {
            "plates": plates_mask(base),
            "accent": accent_mask(layer, base),
        }
        for name, sel in variants.items():
            p = write_mask(layer, name, sel)
            count = sum(sum(1 for c in row if c) for row in sel)
            print(f"layer {layer} {name}: {count} px -> {p.name}")
        preview(layer, variants, base)


if __name__ == "__main__":
    main()
