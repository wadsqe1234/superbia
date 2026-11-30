"""人造基岩系列贴图终版：
 * 工作部位（刃/头/弓把）+ 盔甲图标：灰 8 阶 + **颗粒感**（相邻色阶抖动）
 * 柄：深灰 5 阶；弓弦：浅灰 3 阶
 * 弓：额外生成 pulling_0/1/2（上弦动作）
"""
import io
import random
import zipfile
from pathlib import Path

from PIL import Image

CLIENT = Path(r"C:\Users\wadsqe1234\.gradle\caches\neoformruntime\artifacts\minecraft_1.21.1_client.jar")
ASSETS = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia")
ITEM = ASSETS / "textures" / "item"
ARMOR = ASSETS / "textures" / "models" / "armor"
PREV = Path(r"C:\SD\DSH\superbia\tools\pixelgen\out")

GREY = [
    (28, 28, 30), (46, 46, 48), (66, 66, 68), (88, 88, 90),
    (110, 110, 112), (134, 134, 136), (162, 162, 164), (196, 196, 198),
]
HANDLE = [(22, 22, 24), (36, 36, 38), (52, 52, 54), (72, 72, 74), (94, 94, 96)]
STRING = [(120, 120, 122), (150, 150, 152), (180, 180, 182)]


def vanilla(name: str) -> Image.Image:
    with zipfile.ZipFile(CLIENT) as z:
        raw = z.read(f"assets/minecraft/textures/{name}.png")
    return Image.open(io.BytesIO(raw)).convert("RGBA")


def lum(r, g, b) -> float:
    return (0.299 * r + 0.587 * g + 0.114 * b) / 255.0


def stretch(vals):
    lo, hi = min(vals), max(vals)
    return lo, max(1e-6, hi - lo)


def lookup(palette, t):
    n = len(palette) - 1
    return palette[min(n, max(0, round(t * n)))]


def grain(img: Image.Image, seed: int, chance: float = 0.30) -> Image.Image:
    """只在**不透明且已用灰阶上色**的像素上做相邻色阶抖动，形成基岩状颗粒。"""
    rng = random.Random(seed)
    px = img.load()
    out = img.copy()
    op = out.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            idx = min(range(len(GREY)),
                      key=lambda i: abs(GREY[i][0] - r) + abs(GREY[i][1] - g) + abs(GREY[i][2] - b))
            if rng.random() < chance:
                idx = max(0, min(len(GREY) - 1, idx + rng.choice((-1, 1))))
                op[x, y] = (*GREY[idx], a)
    return out


def build_tool(vanilla_name: str, mask_name: str, out_name: str, seed: int) -> None:
    base = vanilla(vanilla_name)
    mask = Image.open(ITEM / mask_name).convert("L")
    bp, mp = base.load(), mask.load()

    head, handle = [], []
    for y in range(16):
        for x in range(16):
            r, g, b, a = bp[x, y]
            if a:
                (head if mp[x, y] else handle).append(lum(r, g, b))
    h_lo, h_span = stretch(head) if head else (0.0, 1.0)
    d_lo, d_span = stretch(handle) if handle else (0.0, 1.0)

    out = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    op = out.load()
    for y in range(16):
        for x in range(16):
            r, g, b, a = bp[x, y]
            if not a:
                continue
            if mp[x, y]:
                op[x, y] = (*lookup(GREY, (lum(r, g, b) - h_lo) / h_span), 255)
            else:
                op[x, y] = (*lookup(HANDLE, (lum(r, g, b) - d_lo) / d_span), 255)

    out = grain(out, seed)          # 颗粒只落在工作部位（柄是深灰色，不在 GREY 里，抖动影响极小）
    out.save(ITEM / out_name)
    print("tool:", out_name)


def build_bow_frame(vanilla_name: str, wood_mask: Image.Image, out_name: str, seed: int) -> None:
    base = vanilla(vanilla_name)
    bp, mp = base.load(), wood_mask.load()
    wood = [lum(*bp[x, y][:3]) for y in range(16) for x in range(16) if bp[x, y][3] and mp[x, y]]
    string = [lum(*bp[x, y][:3]) for y in range(16) for x in range(16) if bp[x, y][3] and not mp[x, y]]
    w_lo, w_span = stretch(wood) if wood else (0.0, 1.0)
    s_lo, s_span = stretch(string) if string else (0.0, 1.0)

    out = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    op = out.load()
    for y in range(16):
        for x in range(16):
            r, g, b, a = bp[x, y]
            if not a:
                continue
            if mp[x, y]:
                op[x, y] = (*lookup(GREY, (lum(r, g, b) - w_lo) / w_span), 255)
            else:
                op[x, y] = (*lookup(STRING, (lum(r, g, b) - s_lo) / s_span), 255)

    out = grain(out, seed)
    out.save(ITEM / out_name)
    print("bow:", out_name)


def build_armor_icon(vanilla_name: str, out_name: str, seed: int) -> None:
    base = vanilla(vanilla_name)
    bp = base.load()
    vals = [lum(*bp[x, y][:3]) for y in range(16) for x in range(16) if bp[x, y][3]]
    lo, span = stretch(vals)
    out = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    op = out.load()
    for y in range(16):
        for x in range(16):
            r, g, b, a = bp[x, y]
            if a:
                op[x, y] = (*lookup(GREY, (lum(r, g, b) - lo) / span), 255)
    out = grain(out, seed)
    out.save(ITEM / out_name)
    print("armor icon:", out_name)


def build_armor_layer(vanilla_name: str, out_name: str) -> None:
    base = vanilla(vanilla_name)
    bp = base.load()
    vals = [lum(*bp[x, y][:3]) for y in range(base.height) for x in range(base.width) if bp[x, y][3]]
    lo, span = stretch(vals)
    out = Image.new("RGBA", base.size, (0, 0, 0, 0))
    op = out.load()
    for y in range(base.height):
        for x in range(base.width):
            r, g, b, a = bp[x, y]
            if a:
                op[x, y] = (*lookup(GREY, (lum(r, g, b) - lo) / span), a)
    out.save(ARMOR / out_name)
    print("armor layer:", out_name)


def preview() -> None:
    S = 8
    names = ["artificial_bedrock_sword", "artificial_bedrock_pickaxe", "artificial_bedrock_axe",
             "artificial_bedrock_shovel", "artificial_bedrock_hoe",
             "artificial_bedrock_bow", "artificial_bedrock_bow_pulling_2"]
    sheet = Image.new("RGBA", (len(names) * (16 * S + 10) + 10, 16 * S + 20), (40, 42, 48, 255))
    for i, n in enumerate(names):
        img = Image.open(ITEM / f"{n}.png").convert("RGBA").resize((16 * S, 16 * S), Image.NEAREST)
        sheet.alpha_composite(img, (10 + i * (16 * S + 10), 10))
    sheet.save(PREV / "bedrock_tools_grain_preview.png")


if __name__ == "__main__":
    build_tool("item/diamond_sword", "superbia_sword_blade_mask.png", "artificial_bedrock_sword.png", 11)
    build_tool("item/diamond_pickaxe", "superbia_pickaxe_head_mask.png", "artificial_bedrock_pickaxe.png", 12)
    build_tool("item/diamond_axe", "superbia_axe_head_mask.png", "artificial_bedrock_axe.png", 13)
    build_tool("item/diamond_shovel", "superbia_shovel_head_mask.png", "artificial_bedrock_shovel.png", 14)
    build_tool("item/diamond_hoe", "superbia_hoe_head_mask.png", "artificial_bedrock_hoe.png", 15)

    wood_mask = Image.open(ITEM / "superbia_bow_head_mask.png").convert("L")
    build_bow_frame("item/bow", wood_mask, "artificial_bedrock_bow.png", 21)
    for i in range(3):
        build_bow_frame(f"item/bow_pulling_{i}", wood_mask, f"artificial_bedrock_bow_pulling_{i}.png", 22 + i)

    for v, o, s in (("item/diamond_helmet", "artificial_bedrock_helmet.png", 31),
                    ("item/diamond_chestplate", "artificial_bedrock_chestplate.png", 32),
                    ("item/diamond_leggings", "artificial_bedrock_leggings.png", 33),
                    ("item/diamond_boots", "artificial_bedrock_boots.png", 34)):
        build_armor_icon(v, o, s)

    build_armor_layer("models/armor/diamond_layer_1", "artificial_bedrock_layer_1.png")
    build_armor_layer("models/armor/diamond_layer_2", "artificial_bedrock_layer_2.png")
    preview()
