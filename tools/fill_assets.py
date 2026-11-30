"""补齐 NeoForm 资源缓存里缺失的 asset objects。

背景：runServer / runClient 前的 downloadAssets 任务会从 resources.download.minecraft.net 拉
1.21.1 的 3678 个资源。其中一部分连接会挂住且下载器没有单文件超时，整个任务就停在
"300/422 downloads" 不动。这里按 asset index 自己补齐：逐个文件带超时 + 重试，
已存在的跳过（缓存路径与 NeoForm 一致：objects/<前两位>/<hash>）。

用法：
  python fill_assets.py            # 只统计缺失
  python fill_assets.py --fetch    # 实际下载
"""

from __future__ import annotations

import argparse
import json
import shutil
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

CACHE = Path.home() / ".gradle" / "caches" / "neoformruntime" / "assets"
INDEX = CACHE / "indexes" / "17.json"
OBJECTS = CACHE / "objects"

# 官方源 + 国内镜像（BMCLAPI 与官方对象布局一致）轮流尝试
HOSTS = [
    "https://resources.download.minecraft.net/{a}/{h}",
    "https://bmclapi2.bangbang93.com/assets/{a}/{h}",
]


def load_objects() -> list[dict]:
    data = json.loads(INDEX.read_text(encoding="utf-8"))
    return list(data["objects"].values())


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--fetch", action="store_true")
    ap.add_argument("--retries", type=int, default=3)
    args = ap.parse_args()

    objs = load_objects()
    missing = []
    for o in objs:
        h = o["hash"]
        p = OBJECTS / h[:2] / h
        if not p.exists() or p.stat().st_size != o["size"]:
            missing.append(o)

    print(f"index objects: {len(objs)}  missing: {len(missing)}")
    if not args.fetch or not missing:
        return

    done = failed = 0
    for i, o in enumerate(missing, 1):
        h = o["hash"]
        dest = OBJECTS / h[:2] / h
        dest.parent.mkdir(parents=True, exist_ok=True)
        ok = False
        for attempt in range(args.retries):
            for tpl in HOSTS:
                url = tpl.format(a=h[:2], h=h)
                try:
                    with urllib.request.urlopen(url, timeout=20) as r:
                        data = r.read()
                    if len(data) != o["size"]:
                        raise ValueError(f"size {len(data)} != {o['size']}")
                    dest.write_bytes(data)
                    ok = True
                    break
                except (urllib.error.URLError, urllib.error.HTTPError, ValueError, TimeoutError, OSError) as e:
                    print(f"  [{i}/{len(missing)}] {h[:8]} {type(e).__name__}: {e} (retry {attempt + 1})")
            if ok:
                break
            time.sleep(1)
        if ok:
            done += 1
        else:
            failed += 1
            print(f"  FAILED {h} ({o['size']} B)")
        if i % 25 == 0:
            print(f"progress {i}/{len(missing)} (ok={done} fail={failed})")

    print(f"done={done} failed={failed}")


if __name__ == "__main__":
    main()
