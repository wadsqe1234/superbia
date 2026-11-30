"""校验：我们生成的剑与**原版剑的占位**是否逐格一致（只比 alpha 占位，不比颜色）。

用法：python verify_sword_shape.py <我们生成的剑 png>
输出：占位差异格数（必须是 0），以及差异坐标。
"""

import io
import sys
import zipfile
from pathlib import Path

from PIL import Image

JAR = Path(r"C:\SD\DSH\superbia\build\moddev\artifacts\neoforge-21.1.249-client-extra-aka-minecraft-resources.jar")
VANILLA = "assets/minecraft/textures/item/iron_sword.png"


def alpha_set(img: Image.Image) -> set[tuple[int, int]]:
    px = img.convert("RGBA").load()
    return {(x, y) for y in range(img.size[1]) for x in range(img.size[0]) if px[x, y][3] > 0}


def main() -> int:
    if len(sys.argv) < 2:
        print("usage: verify_sword_shape.py <ours.png>")
        return 2
    ours_path = Path(sys.argv[1])
    ours_img = Image.open(ours_path)
    # 动画贴图是竖条：只取第一帧
    ours = alpha_set(ours_img.crop((0, 0, 16, 16)))

    with zipfile.ZipFile(JAR) as z:
        vanilla_img = Image.open(io.BytesIO(z.read(VANILLA)))
    vanilla = alpha_set(vanilla_img)

    extra = sorted(ours - vanilla)
    missing = sorted(vanilla - ours)
    print(f"ours={len(ours)} cells, vanilla={len(vanilla)} cells")
    print(f"extra (我们有、原版没有): {len(extra)} {extra[:12]}")
    print(f"missing (原版有、我们没有): {len(missing)} {missing[:12]}")
    if not extra and not missing:
        print("OK: 占位与原版剑完全一致")
        return 0
    print("MISMATCH")
    return 1


if __name__ == "__main__":
    sys.exit(main())
