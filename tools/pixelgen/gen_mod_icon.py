"""生成 Superbia 的 mod 图标：太虚本源之锭 + 星光特效（静态）。

素材全部来自游戏内真实贴图（锭的 16×16 + 48 帧星空叠加层），再叠加多帧星光，
保证图标与游戏内观感一致；输出 512 / 400 / 256 / 128。
"""
import math
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ASSETS = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\item")
OUT = Path(r"C:\SD\DSH\superbia\art\modicon")
OUT.mkdir(parents=True, exist_ok=True)

SIZE = 512
INGOT_PX = 320          # 锭在画布上的边长
TILT = -10              # 轻微旋转，避免"平板"感


def ingot_frame() -> Image.Image:
    return Image.open(ASSETS / "superbia_ingot.png").convert("RGBA").crop((0, 0, 16, 16))


def star_frame(index: int) -> Image.Image:
    strip = Image.open(ASSETS / "superbia_ingot_stars.png").convert("RGBA")
    return strip.crop((0, index * 192, 192, index * 192 + 192))


def background() -> Image.Image:
    w = h = SIZE
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    cx, cy = w * 0.5, h * 0.47
    d = np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2) / (w * 0.60)

    inner = np.array([34, 30, 74], dtype=np.float32)
    mid = np.array([16, 15, 38], dtype=np.float32)
    outer = np.array([4, 4, 10], dtype=np.float32)

    t = np.clip(d, 0, 1)
    img = np.zeros((h, w, 3), dtype=np.float32)
    for i in range(3):
        img[..., i] = np.where(t < 0.55,
                               inner[i] + (mid[i] - inner[i]) * (t / 0.55),
                               mid[i] + (outer[i] - mid[i]) * ((t - 0.55) / 0.45))

    rng = np.random.default_rng(20261130)
    for _ in range(520):
        x, y = int(rng.integers(0, w)), int(rng.integers(0, h))
        if math.hypot(x - cx, y - cy) / (w * 0.60) > 1.08:
            continue
        v = float(rng.integers(35, 165))
        img[y, x] = np.clip(img[y, x] + np.array([v * 0.82, v * 0.88, v], dtype=np.float32), 0, 255)

    base = Image.fromarray(img.astype(np.uint8), "RGB").convert("RGBA")
    return base.filter(ImageFilter.GaussianBlur(0.5))


def glow(sprite: Image.Image, color, radius: int, strength: float = 0.9) -> Image.Image:
    alpha = sprite.split()[3].filter(ImageFilter.GaussianBlur(radius))
    layer = Image.new("RGBA", sprite.size, (*color, 0))
    layer.putalpha(alpha.point(lambda v: int(min(255, v * strength))))
    return layer


def screen(a: Image.Image, b: Image.Image) -> Image.Image:
    na = np.array(a.convert("RGB"), dtype=np.float32)
    nb = np.array(b.convert("RGB"), dtype=np.float32)
    out = 255.0 - (255.0 - na) * (255.0 - nb) / 255.0
    res = Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGB").convert("RGBA")
    aa = np.array(a.split()[3], dtype=np.float32) / 255.0
    bb = np.array(b.split()[3], dtype=np.float32) / 255.0
    res.putalpha(Image.fromarray((np.clip(aa + bb, 0, 1) * 255).astype(np.uint8), "L"))
    return res


def sparkle(draw, cx, cy, size, color, thin=0.13):
    s, t = size, max(1.0, size * thin)
    draw.polygon([(cx, cy - s), (cx + t, cy), (cx, cy + s), (cx - t, cy)], fill=color)
    draw.polygon([(cx - s, cy), (cx, cy - t), (cx + s, cy), (cx, cy + t)], fill=color)


def star_overlay(size: int) -> Image.Image:
    """把三帧星光叠成一张，缩放到 size（与锭同尺寸、同坐标）。"""
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    for idx, alpha_scale in ((6, 1.0), (18, 0.85), (30, 0.7)):
        f = star_frame(idx).resize((size, size), Image.LANCZOS)
        if alpha_scale < 1.0:
            f.putalpha(f.split()[3].point(lambda v: int(v * alpha_scale)))
        layer.alpha_composite(f)
    return layer.filter(ImageFilter.GaussianBlur(0.35))


def tilted_sprite() -> tuple[Image.Image, Image.Image]:
    """返回 (锭+星光, 星光层)，两者都已经过同样的旋转，保证星星只落在锭面上。"""
    ingot = ingot_frame().resize((INGOT_PX, INGOT_PX), Image.NEAREST)
    stars = star_overlay(INGOT_PX)
    merged = screen(ingot, stars)

    canvas_size = int(INGOT_PX * 1.45)
    sprite_holder = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
    star_holder = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))

    rot_sprite = merged.rotate(TILT, resample=Image.NEAREST, expand=True)
    rot_stars = stars.rotate(TILT, resample=Image.NEAREST, expand=True)

    # 只用锭本体覆盖的区域作为星层遮罩，避免轮廓外出现星尘
    base_mask = ingot.rotate(TILT, resample=Image.NEAREST, expand=True).split()[3]
    sa = np.array(rot_stars.split()[3], dtype=np.float32)
    ma = np.array(base_mask, dtype=np.float32) / 255.0
    rot_stars.putalpha(Image.fromarray((sa * ma).astype(np.uint8), "L"))

    sprite_holder.alpha_composite(rot_sprite, ((canvas_size - rot_sprite.width) // 2,
                                               (canvas_size - rot_sprite.height) // 2))
    star_holder.alpha_composite(rot_stars, ((canvas_size - rot_stars.width) // 2,
                                            (canvas_size - rot_stars.height) // 2))
    return sprite_holder, star_holder


def main() -> None:
    canvas = background()
    sprite, star_layer = tilted_sprite()
    ox = (SIZE - sprite.width) // 2
    oy = (SIZE - sprite.height) // 2

    # 地面投影
    shadow = Image.new("RGBA", (sprite.width, sprite.height), (0, 0, 0, 0))
    ImageDraw.Draw(shadow).ellipse(
        (sprite.width * 0.18, sprite.height * 0.62, sprite.width * 0.82, sprite.height * 0.86),
        fill=(0, 0, 0, 150))
    shadow = shadow.filter(ImageFilter.GaussianBlur(18))
    canvas.alpha_composite(shadow, (ox, oy + 10))

    # 外发光（两层：冷蓝大光 + 亮青贴边）
    canvas.alpha_composite(glow(sprite, (86, 124, 255), 26, 1.0), (ox, oy))
    canvas.alpha_composite(glow(sprite, (160, 205, 255), 9, 0.8), (ox, oy))

    # 锭本体
    canvas.alpha_composite(sprite, (ox, oy))

    # 星光：已经在锭的坐标上叠好、并跟着一起旋转过
    canvas.alpha_composite(glow(star_layer, (215, 232, 255), 4, 0.6), (ox, oy))
    canvas.alpha_composite(screen(sprite, star_layer), (ox, oy))

    # 外围手绘四芒星，制造"星光四射"的感觉
    d = ImageDraw.Draw(canvas, "RGBA")
    for sx, sy, sz, a in [(256, 108, 30, 235), (128, 168, 26, 205), (392, 196, 20, 185),
                          (150, 372, 18, 175), (372, 366, 24, 200), (256, 414, 14, 160)]:
        sparkle(d, sx, sy, sz, (225, 238, 255, a))
        sparkle(d, sx, sy, sz * 0.5, (255, 255, 255, 255))
        d.ellipse((sx - sz * 0.10, sy - sz * 0.10, sx + sz * 0.10, sy + sz * 0.10),
                  fill=(255, 255, 255, 240))

    canvas = canvas.filter(ImageFilter.GaussianBlur(0.2))

    for size in (512, 400, 256, 128):
        canvas.resize((size, size), Image.LANCZOS).save(OUT / f"superbia_icon_{size}.png")
        print("wrote", f"superbia_icon_{size}.png")

    canvas.resize((128, 128), Image.LANCZOS).save(
        Path(r"C:\SD\DSH\superbia\src\main\resources\icon.png"))
    print("wrote resources/icon.png")


if __name__ == "__main__":
    main()
