"""
把**单帧** 16x16 剑贴图重新展开成动画条（供手改流程用）。

为什么需要它：模组里的剑是"16x192 竖条 + .mcmeta"的 12 帧动画，直接手改整条很麻烦。
正常流程改成——你只改**一张 16x16 的静帧**，然后用本脚本自动生成 12 帧（整刃呼吸）。

用法：
  python restrip.py                       # 把 base 帧展开成 12 帧并写进模组资源
  python restrip.py --frames 8 --peak 0.4 # 自定义帧数与呼吸强度
  python restrip.py --in my_sword.png --out <目录>

约定：
  * 输入图必须是 16x16 PNG（RGBA），透明背景。
  * 输出 16x(16*帧数) 竖条 + 同名 .mcmeta（frametime 见 --frametime）。
  * 呼吸只影响**不透明**像素：颜色向亮白按余弦混合，峰值由 --peak 控制。
"""

from __future__ import annotations

import argparse
import json
import math
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_OUT = ROOT / "src" / "main" / "resources" / "assets" / "superbia" / "textures" / "item"
DEFAULT_NAME = "superbia_sword"

WHITE = (250, 252, 255)


def expand(base: Image.Image, frames: int, peak: float, white=WHITE) -> list[Image.Image]:
    assert base.size == (16, 16), f"输入必须是 16x16，现在是 {base.size}"
    base = base.convert("RGBA")
    px = base.load()
    out: list[Image.Image] = []
    for f in range(frames):
        pulse = (1.0 - math.cos(2.0 * math.pi * f / frames)) / 2.0
        mix = peak * pulse
        frame = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        fp = frame.load()
        for y in range(16):
            for x in range(16):
                r, g, b, a = px[x, y]
                if a == 0:
                    continue
                nr = int(r + (white[0] - r) * mix)
                ng = int(g + (white[1] - g) * mix)
                nb = int(b + (white[2] - b) * mix)
                fp[x, y] = (nr, ng, nb, a)
        out.append(frame)
    return out


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--in", dest="src", default=None, help="单帧 16x16 PNG；省略则用当前条的第 0 帧")
    ap.add_argument("--out", default=str(DEFAULT_OUT), help="输出目录")
    ap.add_argument("--name", default=DEFAULT_NAME)
    ap.add_argument("--frames", type=int, default=12)
    ap.add_argument("--peak", type=float, default=0.55, help="整刃呼吸峰值（0~1）")
    ap.add_argument("--frametime", type=int, default=3, help="每帧 tick 数")
    args = ap.parse_args()

    outdir = Path(args.out)
    outdir.mkdir(parents=True, exist_ok=True)
    target = outdir / f"{args.name}.png"

    if args.src:
        base = Image.open(args.src)
    elif target.exists():
        strip = Image.open(target)
        base = strip.crop((0, 0, 16, 16))
        print(f"未指定 --in，取现有条的第 0 帧：{target}")
    else:
        raise SystemExit("找不到输入：请用 --in 指定一张 16x16 PNG")

    frames = expand(base, args.frames, args.peak)

    strip = Image.new("RGBA", (16, 16 * len(frames)), (0, 0, 0, 0))
    for i, fr in enumerate(frames):
        strip.alpha_composite(fr, (0, i * 16))
    strip.save(target)
    (outdir / f"{args.name}.png.mcmeta").write_text(
        json.dumps({"animation": {"frametime": args.frametime, "interpolate": False,
                                  "frames": [{"index": i} for i in range(len(frames))]}}, indent=2) + "\n",
        encoding="utf-8")
    print(f"已写：{target}  ({16}x{16 * len(frames)}，{len(frames)} 帧，peak={args.peak})")
    print(f"已写：{target}.mcmeta")


if __name__ == "__main__":
    main()
