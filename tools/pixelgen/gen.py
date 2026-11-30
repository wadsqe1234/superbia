"""
Superbia 物品材质生成器（v4）—— 16x16 道具图标，**带风格参数**。

v1~v3 的教训已固化：
  * 16x16 必须逐像素摆形体，参数化画线/椭圆会糊；
  * '#' 待打光、数字钉死明暗、'a' 点缀；
  * 凹槽/边框这类"与别的系统对齐"的东西，偏移量必须与对方的约定一致（见 JEI / GUI 两次踩坑）。

本版新增风格维度（`--style`）：
  vanilla : 3 级色阶、暗色描边、几乎无装饰 —— 贴近原版观感
  ornate  : 4 级色阶、近黑描边、边缘金纹 + 冷蓝宝石点 —— "昂贵"气质

用法：
  python gen.py                          # 两套风格都出到 out/
  python gen.py --style ornate --install <资源目录>
"""

from __future__ import annotations

import argparse
import json
import random
from pathlib import Path

from PIL import Image, ImageDraw

SIZE = 16
SCALE = 8
HERE = Path(__file__).resolve().parent
OUT = HERE / "out"

AURUM = {
    "o": (26, 18, 6),
    "1": (58, 42, 10),
    "2": (107, 78, 18),
    "3": (201, 162, 39),
    "4": (242, 220, 122),
    "a": (158, 231, 255),
}
PALETTE = AURUM

# 刀身用的"寰宇"色板：近黑的冷紫底 + 冷光边缘，星点才跳得出来
# 刀身：寰宇配色（深蓝紫底 + 冷光高光）。明暗骨架沿用原版剑的结构（暗·亮·中·亮·暗）。
VOID = {
    # 底色感由刀身贴图本身提供（叠加层只放星星，不再糊底色）：
    # 整体压深一档，让刀身自己就带"深空"的感觉。
    "1": (8, 10, 18),
    "2": (18, 22, 40),
    "3": (34, 40, 70),
    "4": (70, 86, 140),
}
# 护手/剑首：冷银（与刀身形成明显色差）
SILVER = {
    # 冷银：亮档不再打到纯白（否则盖过刀身），但档位差拉大，棱线依然分明
    "1": (44, 48, 60),
    "2": (88, 96, 112),
    "3": (146, 158, 180),
    "4": (206, 218, 236),
    "5": (172, 184, 208),   # 护手交界格专用：比两侧高光(206,218,236)更暗一档
}
# 握柄：深皮革（第三种材质，避免"整把一种颜色"）
LEATHER = {
    # 黑灰握柄（不再是木色），仍是四档编织色序，只是整体去饱和
    "1": (26, 28, 34),
    "2": (46, 49, 58),
    "3": (70, 74, 86),
    "4": (104, 110, 126),
}
STAR_COLOR = (226, 240, 255)
# 剑 = 三种材质：
#   B = 刀身（寰宇色板，带星点）、G = 护手与剑首横档（冷银）、R = 握柄（深皮革）、P = 剑首（冷银）
# 占位与原版剑完全一致（84 格），分区则照原版的做法：握柄是"暖色"那几格、剑首是左下角 3x3 角块。
SWORD_PARTS = [
    ".............BBB",
    "............BBBB",
    "...........BBBBB",
    "..........BBBBB.",
    ".........BBBBB..",
    "........BBBBB...",
    "..GG...BBBBB....",
    "..GGG.BBBBB.....",
    "...GGGBBBB......",
    "...GGGBBB.......",
    "....GGGG........",
    "...RRGGGG.......",
    "..RRR.GGGG......",
    "PPRR....GG......",
    "PPP.............",
    "PPP.............",
]

# 剑首：独立的枪铁色（比护手的银更暗更冷），避免与护手同色系"粘在一起"
POMMEL = {
    "1": (24, 26, 36),
    "2": (44, 48, 64),
    "3": (72, 78, 100),
    "4": (112, 122, 150),
}

PART_PALETTES = {"B": VOID, "G": SILVER, "R": LEATHER, "P": POMMEL}

# 刃缘亮银白（方案 C：只放在刀身两端；星空遮罩会排除这两端）
RIM_COLOR = (214, 228, 255)
# 沿刀身轴线 d = x - y 判定两端：d >= RIM_TIP_D 为刀尖侧，d <= RIM_BASE_D 为柄侧
RIM_TIP_D = 12
RIM_BASE_D = -2

# 刀身结构：横向三带（判据 s = x + y），其中**只有外围带**做沿轴渐变（判据 d = x - y）。
#   s <= 13 或 s >= 17 -> 外围（渐变：刀尖最淡 → 近护手渐深）
#   s == 14 或 16      -> 中层（固定中等）
#   s == 15            -> 中心（固定最深，蓝黑）
# 渐变只用于外围，避免整块刀身都被"洗淡"。
BLADE_BANDS = {
    # 外围渐变的 8 档（刀尖 -> 护手）；细化到 8 档后刀尖三格才有层次，
    # 之前只有 5 档时刀尖三格全落在同一档、看起来是一块同色。
    "outer_0": (214, 226, 250),
    "outer_1": (190, 204, 238),
    "outer_2": (168, 182, 220),
    "outer_3": (146, 160, 202),
    "outer_4": (124, 138, 182),
    "outer_5": (104, 118, 160),
    "outer_6": (84, 96, 134),
    "outer_7": (64, 74, 106),
    # 中层 / 中心（不参与渐变）
    "blade_middle": (44, 52, 88),
    "blade_center": (8, 10, 20),
}


def outer_ramp_level(d: int) -> str:
    """沿刃轴取外围渐变档位：d 越大越靠刀尖 -> 越淡。"""
    if d >= 15:
        return "outer_0"
    if d >= 14:
        return "outer_1"
    if d >= 12:
        return "outer_2"
    if d >= 10:
        return "outer_3"
    if d >= 7:
        return "outer_4"
    if d >= 4:
        return "outer_5"
    if d >= 1:
        return "outer_6"
    return "outer_7"

# 寰宇风：暗板 + 冷银棱线 + 星点。'4' 级故意偏银，作为镶边/受光棱
COSMIC = {
    "o": (8, 10, 18),
    "1": (20, 24, 40),
    "2": (34, 42, 68),
    "3": (60, 78, 122),
    "4": (150, 172, 205),
    "a": (226, 240, 255),
}

STYLES = {
    # levels: 用几级色阶  outline: dark=最暗一级 black=近黑  palette: 该风格的颜色表
    # stars: 在受光面撒星点的密度（0 = 无）
    "vanilla": {"levels": 3, "outline": "dark", "ornament": 0.0, "gem": False,
                 "stars": 0.0, "palette": AURUM},
    "cosmic":  {"levels": 4, "outline": "black", "ornament": 0.0, "gem": False,
                 "stars": 0.12, "palette": COSMIC},
}

# ── 形体（'#' 待打光；1..4 明暗；'a' 点缀；'.' 透明） ────────────────────────────

INGOT = [
    "................",
    "................",
    "................",
    "................",
    "....########....",
    "...##444444##...",
    "..##33333333##..",
    "..##33333333##..",
    "..##22222222##..",
    "..##22222222##..",
    "...##111111##...",
    "....########....",
    "................",
    "................",
    "................",
    "................",
]

# 原版剑的精确占位（取自 assets/minecraft/textures/item/iron_sword.png 的 alpha 掩码；
# 铁/钻石/下界合金三把剑的掩码完全相同）。只沿用"哪些格子有像素"，颜色与星点全是我们自己的。
SWORD = [
    ".............###",
    "............####",
    "...........#####",
    "..........#####.",
    ".........#####..",
    "........#####...",
    "..##...#####....",
    "..###.#####.....",
    "...#######......",
    "...######.......",
    "....####........",
    "...######.......",
    "..###.####......",
    "####....##......",
    "###.............",
    "###.............",
]

HELMET = [
    "................",
    "......####......",
    "....########....",
    "...##########...",
    "..############..",
    "..############..",
    "..############..",
    "..############..",
    "..####....####..",
    "..###..##..###..",
    "..###..##..###..",
    "..####....####..",
    "...##########...",
    "....######......",
    "................",
    "................",
]

CHESTPLATE = [
    "................",
    "...##......##...",
    "...##########...",
    "..############..",
    "..############..",
    "..############..",
    "..############..",
    "..############..",
    "..############..",
    "..############..",
    "...##########...",
    "...##########...",
    "....########....",
    "................",
    "................",
    "................",
]

LEGGINGS = [
    "................",
    "..############..",
    "..############..",
    "..#####..#####..",
    "..#####..#####..",
    "..####....####..",
    "..####....####..",
    "..###....###....",
    "..###....###....",
    "..###....###....",
    "..###....###....",
    "..###....###....",
    "..###....###....",
    "................",
    "................",
    "................",
]

BOOTS = [
    "................",
    "................",
    "...###....###...",
    "...###....###...",
    "...###....###...",
    "...###....###...",
    "...###....###...",
    "..####....####..",
    "..####....####..",
    "..####....####..",
    "..####....####..",
    "..####....####..",
    "................",
    "................",
    "................",
    "................",
]

SHAPES = {
    "superbia_ingot": INGOT,
    "superbia_sword": SWORD,
    "superbia_helmet": HELMET,
    "superbia_chestplate": CHESTPLATE,
    "superbia_leggings": LEGGINGS,
    "superbia_boots": BOOTS,
}

# ── 盔甲：硬边板甲规格 ────────────────────────────────────────────────────────
# 盔甲不套用"剪影 + 斜向渐变"（那会把 16x16 糊成面包），改成显式板面：
#   (x0, y0, x1, y1, tone)  左闭右闭，tone 1=暗 2=中暗 3=中 4=亮
# 分层语言：外框暗、主面中、棱线亮、底边最暗；左右对称。
PLATE_SPECS: dict[str, list[tuple[int, int, int, int, str]]] = {
    "superbia_helmet": [
        (4, 1, 11, 1, "4"),    # 顶部棱线
        (3, 2, 12, 2, "4"),
        (2, 3, 13, 6, "3"),    # 盔体主面
        (2, 3, 3, 6, "3"),     # 左侧受光
        (2, 7, 4, 11, "2"),    # 左颊甲
        (11, 7, 13, 11, "2"),  # 右颊甲
        (7, 7, 8, 11, "4"),    # 鼻梁护条（面部开窗在 x5..6 / x9..10）
        (4, 12, 11, 12, "2"),  # 下颌护条
    ],
    "superbia_chestplate": [
        (2, 1, 13, 2, "4"),    # 肩甲顶棱
        (2, 3, 13, 3, "3"),
        (3, 4, 12, 8, "2"),    # 胸甲主面
        (3, 4, 4, 8, "3"),     # 左缘受光
        (2, 9, 13, 9, "3"),    # 腰带
        (7, 9, 8, 9, "4"),     # 腰扣
        (3, 10, 12, 12, "1"),  # 下摆（暗）
    ],
    "superbia_leggings": [
        (2, 1, 13, 2, "4"),    # 腰头
        (3, 3, 6, 12, "2"),    # 左腿
        (9, 3, 12, 12, "2"),   # 右腿
        (3, 3, 3, 12, "3"),    # 左腿受光边
        (9, 3, 9, 12, "3"),    # 右腿受光边
    ],
    "superbia_boots": [
        (4, 2, 6, 6, "2"),     # 左靴筒
        (9, 2, 11, 6, "2"),    # 右靴筒
        (4, 2, 4, 6, "3"),     # 筒受光边
        (9, 2, 9, 6, "3"),
        (3, 7, 7, 9, "3"),     # 左脚面
        (8, 7, 12, 9, "3"),    # 右脚面
        (3, 10, 7, 10, "1"),   # 左鞋底
        (8, 10, 12, 10, "1"),  # 右鞋底
    ],
}


def plates_grid(spec: list[tuple[int, int, int, int, str]]) -> "Grid":
    """按板面规格造一张 16x16 索引图（未描边）。"""
    g = Grid(["." * SIZE for _ in range(SIZE)])
    for x0, y0, x1, y1, tone in spec:
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                if 0 <= x < SIZE and 0 <= y < SIZE:
                    g.cells[y][x] = tone
    return g


# ── 剑：原版剪影 + 动态星光（动画贴图） ───────────────────────────────────────
#
# 剪影按原版剑的几何构造（45° 两像素刀身、横档护手、两像素柄、左下剑首），
# 但像素是重新摆的，不复制任何原版贴图；刀身用"宇宙"色板，护手/柄用金色。

SWORD_FRAMES = 12
SWORD_FRAMETIME = 3      # 每帧 3 tick ≈ 100ms；12 帧 ≈ 1.2 秒一轮（比原来快一点）


# 逐格明暗模式：按该行这一部件有几格决定每个位置的层级
# 结构取自原版剑的亮度分布：两侧压暗、内侧高光、中间本体（圆柱式着色）
BLADE_PATTERN = {
    1: ["3"],
    2: ["3", "1"],
    3: ["3", "2", "1"],
    4: ["3", "4", "2", "1"],
    5: ["3", "4", "2", "4", "1"],
}
GUARD_PATTERN = {
    1: ["4"],
    2: ["4", "2"],
    3: ["4", "3", "2"],
    4: ["4", "3", "2", "1"],
    5: ["4", "3", "2", "3", "1"],
}
# 握柄按原版木剑的编织色序逐格给色（原版四档：#281E0B/#493615/#684E1E/#896727）
GRIP_TONES = {
    (3, 11): "2", (4, 11): "3",
    (2, 12): "2", (3, 12): "4", (4, 12): "1",
    (2, 13): "3", (3, 13): "1",
}


# 原版护手/剑首的逐格明暗（按原版亮度的"相对高低"映射到我们的 4 档）
# 原版亮度 → 我们的档位：0~1 → 1（暗），2~3 → 3（亮面），4+ → 4（高光）
# 这样右半段原版"0/2 相间"的结构才不会被我压成同一个色调。
GUARD_VANILLA_TONES = {
    (2, 6): "3", (3, 6): "3",
    (2, 7): "3", (3, 7): "4", (4, 7): "3",
    (3, 8): "3", (4, 8): "4", (5, 8): "1",
    (3, 9): "3", (4, 9): "4", (5, 9): "4",
    (4, 10): "3", (5, 10): "4", (6, 10): "3", (7, 10): "1",
    (5, 11): "1", (6, 11): "3", (7, 11): "3", (8, 11): "1",
    (6, 12): "1", (7, 12): "1", (8, 12): "3", (9, 12): "1",
    (0, 13): "4", (1, 13): "4", (8, 13): "1", (9, 13): "1",
    (0, 14): "3", (1, 14): "4", (2, 14): "2",
    (0, 15): "1", (1, 15): "1", (2, 15): "1",
}


def _extend(pattern: list[str], n: int) -> list[str]:
    if n <= len(pattern):
        return pattern[:n]
    out = list(pattern)
    while len(out) < n:
        out.insert(len(out) - 1, pattern[len(pattern) // 2])
    return out


def _sword_base() -> dict[tuple[int, int], tuple[str, str]]:
    """返回 格子 -> (部件, 明暗级)，按行内序号套用逐格模式。"""
    rows: dict[int, dict[str, list[int]]] = {}
    for y, row in enumerate(SWORD_PARTS):
        for x, ch in enumerate(row):
            if ch == ".":
                continue
            rows.setdefault(y, {}).setdefault(ch, []).append(x)

    tones: dict[tuple[int, int], tuple[str, str]] = {}
    for y, parts in rows.items():
        for part, xs in parts.items():
            xs.sort()
            if part == "B":
                # 横向分带 + 外围沿轴渐变；刀尖三格（d >= 14）也归外围，但按 8 档渐变取色
                for x in xs:
                    d = x - y
                    s = x + y
                    if d >= 14:
                        level = outer_ramp_level(d)
                    elif s == 15:
                        level = "blade_center"
                    elif s == 14 or s == 16:
                        level = "blade_middle"
                    else:
                        level = outer_ramp_level(d)
                    tones[(x, y)] = (part, level)
                continue
            elif part in ("G", "P"):
                # 护手/剑首：逐格照搬原版明暗分布（GUARD_VANILLA_TONES），色板换成蓝灰。
                # 原版护手只有交叉处几格是亮的，其余是暗档——"暗甲面 + 局部高光"。
                # 曾试过"以交界处为中心的对称明暗"，观感不如原版，已回退。
                # 剑首中心格由宝石动画接管，这里的值只是兜底。
                for x in xs:
                    level = GUARD_VANILLA_TONES.get((x, y), "2")
                    # 交界格（刀身与护手相接处）单独一档：之前和两侧高光同色，分不清结构
                    if part == "G" and (x, y) == (5, 10):
                        level = "5"
                    tones[(x, y)] = (part, level)
                continue
            else:
                pattern = None
            for i, x in enumerate(xs):
                level = pattern[i] if pattern else GRIP_TONES.get((x, y), "2")
                tones[(x, y)] = (part, level)

    # 刃缘高光已停用（方案 C 的效果不理想，已回退）：刀身整条都走 VOID 色板，
    # 星空覆盖整条刀身。要重新启用，把下面这段取消注释并调 RIM_TIP_D / RIM_BASE_D。
    #
    # for (x, y), (part, level) in list(tones.items()):
    #     if part != "B":
    #         continue
    #     d = x - y
    #     if d >= RIM_TIP_D or d <= RIM_BASE_D:
    #         tones[(x, y)] = (part, "rim")
    return tones


# 剑首中心格：动态宝石（镶嵌装饰物）
GEM_CELL = (1, 14)
GEM_COLORS = [(206, 184, 255), (120, 96, 190), (52, 44, 80)]   # 亮 / 中 / 暗
# 整刃呼吸：每个循环里整个刀身一起提亮再回落（不再是内部像素各自闪烁）
BLADE_PULSE_PEAK = 0.7       # 刀身呼吸：12 帧内整体提亮再回落（与星空动画互不影响）
                             # 想重新开启就把这里改回 0.55（结构不用动）。


def _blade_cells() -> list[tuple[int, int]]:
    return [(x, y) for y, row in enumerate(SWORD_PARTS)
            for x, ch in enumerate(row) if ch == "B"]


def sword_frames(frames: int = SWORD_FRAMES) -> list[Image.Image]:
    """整刃明暗呼吸 + 剑首宝石闪烁。

    取消了刀身内部的逐像素星点：现在是**整个刀身**在每个循环里一起提亮再回落，
    视觉上像刀身内部的光在涌动，而不是零散像素在闪。
    """
    import math

    blade = _blade_cells()
    base = _sword_base()
    white = (250, 252, 255)

    out: list[Image.Image] = []
    for f in range(frames):
        # 整刃呼吸：一个循环内 0 -> 1 -> 0
        pulse = (1.0 - math.cos(2.0 * math.pi * f / frames)) / 2.0
        out.append(_render_frame(f, frames, base, blade, pulse, white))
    return out


def _render_frame(f: int, frames: int, base: dict, blade: list[tuple[int, int]],
                  pulse: float, white: tuple[int, int, int]) -> Image.Image:
    """渲染一帧。pulse∈[0,1] 决定整个刀身向亮白混合多少。"""
    tones = dict(base)

    # 宝石：8 帧三角波
    t = abs(((f % 8) / 8.0) * 2.0 - 1.0)
    gem_color = GEM_COLORS[0] if t > 0.66 else (GEM_COLORS[1] if t > 0.33 else GEM_COLORS[2])

    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    px = img.load()
    for (x, y), (part, level) in tones.items():
        if (x, y) == GEM_CELL:
            px[x, y] = (*gem_color, 255)
            continue
        color = (RIM_COLOR if level == "rim"
                 else BLADE_BANDS[level] if level in BLADE_BANDS
                 else PART_PALETTES[part][level])
        if part == "B" and pulse > 0.0 and level != "rim":
            mix = BLADE_PULSE_PEAK * pulse
            color = tuple(int(c + (w - c) * mix) for c, w in zip(color, white))
        px[x, y] = (*color, 255)
    return img


def sword_strip(frames: list[Image.Image]) -> Image.Image:
    """把帧竖着拼成动画贴图条（MC 的 .mcmeta 动画要求竖排）。"""
    strip = Image.new("RGBA", (SIZE, SIZE * len(frames)), (0, 0, 0, 0))
    for i, frame in enumerate(frames):
        strip.alpha_composite(frame, (0, i * SIZE))
    return strip

# 每件东西的"宝石点"位置（相对格点；只在 gem=True 时生效）
GEM_SPOTS = {
    "superbia_ingot": [(7, 7)],
    "superbia_sword": [(13, 3), (3, 13)],
    "superbia_helmet": [(7, 4)],
    "superbia_chestplate": [(7, 5), (8, 5)],
    "superbia_leggings": [(7, 2), (10, 2)],
    "superbia_boots": [(4, 9), (11, 9)],
}


class Grid:
    def __init__(self, rows: list[str]) -> None:
        assert len(rows) == SIZE, f"need {SIZE} rows, got {len(rows)}"
        self.cells: list[list[str]] = []
        for y, row in enumerate(rows):
            assert len(row) == SIZE, f"row {y} has {len(row)} cells: {row!r}"
            self.cells.append(list(row))

    def get(self, x: int, y: int) -> str:
        return self.cells[y][x] if 0 <= x < SIZE and 0 <= y < SIZE else "."

    def shade(self, levels: int) -> None:
        pts = [(x, y) for y in range(SIZE) for x in range(SIZE) if self.cells[y][x] == "#"]
        if not pts:
            return
        vals = [x - y for x, y in pts]
        lo, hi = min(vals), max(vals)
        span = max(1, hi - lo)
        for (x, y), v in zip(pts, vals):
            t = (v - lo) / span
            if levels <= 3:
                # 3 级：暗/中/亮，跳过最亮一级，观感更接近原版
                level = "1" if t < 0.34 else "2" if t < 0.72 else "3"
            else:
                level = "1" if t < 0.28 else "2" if t < 0.58 else "3" if t < 0.86 else "4"
            self.cells[y][x] = level

    def edge_cells(self) -> list[tuple[int, int]]:
        out = []
        for y in range(SIZE):
            for x in range(SIZE):
                if self.cells[y][x] in (".", "o"):
                    continue
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    if self.get(x + dx, y + dy) == ".":
                        out.append((x, y))
                        break
        return out

    def ornament(self, density: float, seed: int) -> None:
        """沿剪影边缘撒少量亮金纹饰：这是"昂贵感"的主要来源，但必须克制。"""
        if density <= 0:
            return
        rng = random.Random(seed)
        for x, y in self.edge_cells():
            # 只在下半部分与左右边缘撒，避免整圈发亮
            if y < 4:
                continue
            if rng.random() < density:
                self.cells[y][x] = "4" if rng.random() < 0.5 else "a"

    def star_specks(self, weight: float, seed: int) -> None:
        """在受光面（'3'）撒星点：寰宇风的关键细节，密度必须低。"""
        rng = random.Random(seed)
        for y in range(SIZE):
            for x in range(SIZE):
                if self.cells[y][x] == "3" and rng.random() < weight:
                    self.cells[y][x] = "a"

    def gems(self, spots: list[tuple[int, int]]) -> None:
        for x, y in spots:
            if self.get(x, y) not in (".",):
                self.cells[y][x] = "a"

    def outline(self, style: dict) -> None:
        color = "o" if style["outline"] == "black" else "1"
        adds = []
        for y in range(SIZE):
            for x in range(SIZE):
                if self.cells[y][x] != ".":
                    continue
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    if self.get(x + dx, y + dy) in "1234a":
                        adds.append((x, y))
                        break
        for x, y in adds:
            self.cells[y][x] = color

    def render(self, palette: dict[str, tuple[int, int, int]]) -> Image.Image:
        img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
        px = img.load()
        for y in range(SIZE):
            for x in range(SIZE):
                v = self.cells[y][x]
                if v == ".":
                    continue
                r, g, b = palette[v]
                px[x, y] = (r, g, b, 255)
        return img


def checker(w: int, h: int, a=(58, 58, 62), b=(72, 72, 78)) -> Image.Image:
    img = Image.new("RGBA", (w, h))
    d = ImageDraw.Draw(img)
    for y in range(0, h, 8):
        for x in range(0, w, 8):
            d.rectangle([x, y, x + 7, y + 7], fill=(*(a if (x // 8 + y // 8) % 2 == 0 else b), 255))
    return img


def build(install_style: str | None, install_dir: Path | None) -> None:
    cell = SIZE * SCALE
    gutter = 12
    made: dict[str, dict[str, Image.Image]] = {}

    for sname, style in STYLES.items():
        made[sname] = {}
        outdir = OUT / "16" / sname
        outdir.mkdir(parents=True, exist_ok=True)
        for i, (name, rows) in enumerate(SHAPES.items()):
            if name == "superbia_sword":
                # 剑是动画贴图：竖条 + .mcmeta，静态预览只取第 0 帧
                frames = sword_frames()
                strip = sword_strip(frames)
                strip.save(outdir / f"{name}.png")
                made[sname][name] = frames[0]
                if install_dir is not None and install_style == sname:
                    install_dir.mkdir(parents=True, exist_ok=True)
                    strip.save(install_dir / f"{name}.png")
                    meta = {"animation": {
                        "frametime": SWORD_FRAMETIME,
                        "interpolate": False,
                        "frames": [{"index": i} for i in range(len(frames))],
                    }}
                    (install_dir / f"{name}.png.mcmeta").write_text(
                        json.dumps(meta, indent=2) + "\n", encoding="utf-8")
                if sname == "ornate":
                    frames[0].save(OUT / "sword_anim.gif", save_all=True,
                                   append_images=frames[1:],
                                   duration=SWORD_FRAMETIME * 50, loop=0)
                continue

            if name in PLATE_SPECS:
                # 盔甲走板面规格：形体由板面直接给出，不再做斜向渐变
                g = plates_grid(PLATE_SPECS[name])
            else:
                g = Grid(rows)
                g.shade(style["levels"])
            g.ornament(style["ornament"], seed=i * 31 + 7)
            if style.get("stars", 0) > 0:
                g.star_specks(style["stars"], seed=i * 17 + 3)
            if style["gem"]:
                g.gems(GEM_SPOTS.get(name, []))
            g.outline(style)
            img = g.render(style["palette"])
            img.save(outdir / f"{name}.png")
            made[sname][name] = img
            if install_dir is not None and install_style == sname:
                install_dir.mkdir(parents=True, exist_ok=True)
                img.save(install_dir / f"{name}.png")

    # 总览：每套风格一行
    names = list(SHAPES)
    per_row_w = len(names) * (cell + gutter) + gutter
    h = 26 + len(STYLES) * (cell + 22) + gutter
    sheet = checker(per_row_w, h)
    d = ImageDraw.Draw(sheet)
    d.text((gutter, 6), "Superbia items / 2 styles (16x16 -> x8 NEAREST)", fill=(235, 235, 240, 255))
    for r, (sname, imgs) in enumerate(made.items()):
        y = 26 + r * (cell + 22)
        for c, name in enumerate(names):
            x = gutter + c * (cell + gutter)
            sheet.alpha_composite(imgs[name].resize((cell, cell), Image.NEAREST), (x, y))
            if r == len(STYLES) - 1:
                d.text((x, y + cell + 3), f"{name.replace('superbia_', '')}", fill=(220, 220, 228, 255))
        d.text((gutter, y - 11), sname, fill=(242, 220, 122, 255))
    OUT.mkdir(parents=True, exist_ok=True)
    sheet.save(OUT / "styles_preview.png")
    print(f"styles: {list(STYLES)} -> {OUT / 'styles_preview.png'}")
    if install_dir is not None:
        print(f"installed style '{install_style}' -> {install_dir}")


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--style", default=None, help="只安装这一套风格到 --install 目录")
    ap.add_argument("--install", default=None)
    args = ap.parse_args()
    build(args.style, Path(args.install) if args.install else None)
