"""给粒/块烘焙 12 帧白色闪烁，并生成星空叠加层。"""
import sys
from pathlib import Path

sys.path.insert(0, r"C:\SD\DSH\superbia\tools\pixelgen")

import bake_flicker
import gen_head_stars

ITEM = bake_flicker.ITEM
BLOCK = Path(r"C:\SD\DSH\superbia\src\main\resources\assets\superbia\textures\block")

# 粒 → item/superbia_nugget.png（12 帧 + mcmeta）
n = bake_flicker.bake(ITEM / "superbia_nugget_base.png", ITEM / "superbia_nugget_mask.png",
                      out_name="superbia_nugget.png")
print("nugget flicker frames:", n)

# 块 → block/superbia_block.png（12 帧 + mcmeta）
n2 = bake_flicker.bake(BLOCK / "superbia_block_base.png", BLOCK / "superbia_block_mask.png",
                       out_name="superbia_block.png")
print("block flicker frames:", n2)

# 星空叠加层
gen_head_stars.generate(ITEM / "superbia_nugget_mask.png", ITEM / "superbia_nugget_stars.png", 20261206,
                        far_n=16, near_n=8, big_n=2)
gen_head_stars.generate(BLOCK / "superbia_block_mask.png", BLOCK / "superbia_block_stars.png", 20261207,
                        far_n=40, near_n=18, big_n=6)
