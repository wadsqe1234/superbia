"""生成 Superbia 的物品模型 JSON 与语言文件（与 gradle 资源目录对齐）。"""

import json
from pathlib import Path

ROOT = Path(r"C:\SD\DSH\superbia\src\main\resources")
ASSETS = ROOT / "assets" / "superbia"
MODELS = ASSETS / "models" / "item"
LANG = ASSETS / "lang"

ITEMS = [
    ("superbia_ingot", "minecraft:item/generated", "Superbia Ingot", "傲慢锭"),
    ("superbia_sword", "minecraft:item/handheld", "Superbia Sword", "傲慢之剑"),
    ("superbia_helmet", "minecraft:item/generated", "Superbia Helmet", "傲慢头盔"),
    ("superbia_chestplate", "minecraft:item/generated", "Superbia Chestplate", "傲慢胸甲"),
    ("superbia_leggings", "minecraft:item/generated", "Superbia Leggings", "傲慢护腿"),
    ("superbia_boots", "minecraft:item/generated", "Superbia Boots", "傲慢战靴"),
]


def main() -> None:
    MODELS.mkdir(parents=True, exist_ok=True)
    LANG.mkdir(parents=True, exist_ok=True)

    en: dict[str, str] = {
        "itemGroup.superbia": "Superbia",
        # 方块（9x9 合成台）：block 与 container 两条键都要，否则 GUI 标题会是裸翻译键
        "block.superbia.pride_forge": "Pride Forge",
        "container.superbia.pride_forge": "Pride Forge",
    }
    zh: dict[str, str] = {
        "itemGroup.superbia": "傲慢（Superbia）",
        "block.superbia.pride_forge": "傲慢工坊",
        "container.superbia.pride_forge": "傲慢工坊",
    }

    for name, parent, en_name, zh_name in ITEMS:
        model = {"parent": parent, "textures": {"layer0": f"superbia:item/{name}"}}
        (MODELS / f"{name}.json").write_text(
            json.dumps(model, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
        )
        en[f"item.superbia.{name}"] = en_name
        zh[f"item.superbia.{name}"] = zh_name

    (LANG / "en_us.json").write_text(json.dumps(en, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    (LANG / "zh_cn.json").write_text(json.dumps(zh, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    print(f"models: {len(ITEMS)} -> {MODELS}")
    print(f"lang: en_us({len(en)}) zh_cn({len(zh)}) -> {LANG}")


if __name__ == "__main__":
    main()
