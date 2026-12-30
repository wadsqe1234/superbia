# 用数据包覆盖配方（数量 / 材料 / 产物都行）

本模组所有 9×9 配方都是**数据包 JSON**，因此改配方**不需要重新编译模组**；
做一个数据包覆盖同名文件即可。机器的"每份耗材/耗时"走配置文件而非数据包
（见 `config/superbia-common.toml`）。

## 目录结构

数据包放在存档目录下：

```
saves/<世界名>/datapacks/<包名>/
├── pack.mcmeta
└── data/
    └── superbia/
        └── recipe/
            ├── galaxy_in_jar.json
            ├── pride_origin_core.json
            ├── artificial_bedrock.json
            └── ...
```

`pack.mcmeta` 最小内容：

```json
{
  "pack": {
    "pack_format": 48,
    "description": "Superbia 配方覆盖"
  }
}
```

> `pack_format` 以当前版本为准（1.21.1 = 48）。写错只会在数据包列表里显示为不兼容，
> 修正后 `/reload` 即可。

## 覆盖示例：罐中星系改成更贵

把原文件的 `count` / `pattern` 改掉即可，例如把下界之星换成更多暗物质：

```json
{
  "type": "superbia:pride_crafting_table",
  "pattern": [
    " WWWWWWW ",
    " WWWWWWW ",
    "  GG GG  ",
    " GXXXXXG ",
    " GXXXXXX ",
    " GXXOXXG ",
    " GSSSSXG ",
    " GXXXXXG ",
    " GGGGGGG "
  ],
  "key": {
    "W": { "tag": "minecraft:planks" },
    "G": { "tag": "c:glass_blocks" },
    "X": { "item": "superbia:artificial_dark_matter" },
    "S": { "item": "minecraft:nether_star" },
    "O": { "item": "superbia:tiny_artificial_blackhole" }
  },
  "result": { "id": "superbia:galaxy_in_jar", "count": 1 }
}
```

要点：

1. **pattern 必须 9 行 × 每行 9 个字符**，空格代表空位；
2. `key` 里可以用 `item`（具体物品）或 `tag`（物品标签，例如任意木板/任意玻璃）；
3. `result.count` 可以直接改成多个产物；
4. 覆盖是**同名文件替换**，不需要删除原配方；
5. 改完在游戏里执行 `/reload`（或重进世界）生效。

## 已有的标签键（可直接复用）

| 键 | 含义 |
|---|---|
| `#minecraft:planks` | 任意木板 |
| `#c:glass_blocks` | 任意玻璃（含染色玻璃） |
| `#c:ingots/iron` 等 | NeoForge 通用标签，按需使用 |

## 机器数值 vs 配方数值

| 内容 | 位置 | 生效方式 |
|---|---|---|
| 合成配方（图案/数量） | 数据包 JSON | `/reload` |
| 凝聚器：多少物品产出 1 个黑洞 | `config/superbia-common.toml` → `items_per_output` | 重启游戏 |
| 实验室：每份暗物质的 tick | 同上 → `base_ticks`（默认 6000 = 300 秒） | 重启游戏 |

JEI 的机器展示文字直接读配置，所以改完配置后 JEI 显示与实际行为始终一致。
