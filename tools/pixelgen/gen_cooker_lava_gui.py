"""用**原版岩浆贴图**生成 GUI 用的竖向岩浆条：10 x (64*20) 帧。"""
import io
import json
import zipfile
from pathlib import Path

from PIL import Image

CLIENT = Path(r"C:\Users\wadsqe1234\.gradle\caches\neoformruntime\artifacts\minecraft_1.21.1_client.jar")
GUI = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\gui")
PREV = Path(r"C:\SD\DSH\superbia\tools\pixelgen\out")

W, H = 10, 64          # 与 GUI 里岩浆槽内宽/内高一致
FRAMES = 20


def load_vanilla_lava() -> tuple[Image.Image, int]:
    """返回原版 lava_still 的动画竖条与帧数。"""
    with zipfile.ZipFile(CLIENT) as z:
        raw = z.read("assets/minecraft/textures/block/lava_still.png")
        meta = {}
        try:
            meta = json.loads(z.read("assets/minecraft/textures/block/lava_still.png.mcmeta").decode("utf-8"))
        except KeyError:
            pass
    img = Image.open(io.BytesIO(raw)).convert("RGBA")
    frames = int(meta.get("animation", {}).get("frametime", 1)) and 0
    frames = img.height // img.width if img.height > img.width else 1
    return img, frames


def main() -> None:
    src, src_frames = load_vanilla_lava()
    src = src.resize((16, 16 * src_frames), Image.NEAREST) if src.width != 16 else src
    src_frames = max(1, src.height // 16)

    strip = Image.new("RGBA", (W, H * FRAMES), (0, 0, 0, 0))
    for f in range(FRAMES):
        frame = src.crop((0, (f % src_frames) * 16, 16, (f % src_frames) * 16 + 16))
        # 竖向平铺 4 次成 64 高，再裁成 10 宽
        column = Image.new("RGBA", (16, H), (0, 0, 0, 0))
        for i in range(4):
            column.alpha_composite(frame, (0, i * 16))
        strip.alpha_composite(column.crop((0, 0, W, H)), (0, f * H))
    strip.save(GUI / "cooker_lava.png")

    S = 4
    sheet = Image.new("RGBA", (W * S * 4 + 50, H * S + 20), (40, 42, 48, 255))
    for i, f in enumerate((0, 5, 10, 15)):
        sheet.alpha_composite(strip.crop((0, f * H, W, f * H + H)).resize((W * S, H * S), Image.NEAREST),
                              (10 + i * (W * S + 10), 10))
    sheet.save(PREV / "cooker_lava_preview.png")
    print(f"vanilla lava strip written: {W}x{H*FRAMES}, source frames={src_frames}")


if __name__ == "__main__":
    main()
