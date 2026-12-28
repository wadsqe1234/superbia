# 用数据包与 KubeJS 修改 Superbia 内容

都是数据驱动的，KubeJS 也可以从脚本里改它们。

以下内容全部是可选的。模组自带完整数据文件，你是在它们的基础上新增或覆盖。

---

## 1. 哪些能改、哪些不能

| 内容 | 位置 | 可改 |
|---|---|---|
| 配方（所有类型） | `data/superbia/recipe/*.json` | ✅ 数据包 / KubeJS |
| 指导书条目（终端 APP） | `data/superbia/guidebook/*.json` | ✅ 数据包 / KubeJS |
| 物品标签 | `data/superbia/tags/item/*.json` | ✅ 数据包 / KubeJS |
| 掉落表 | `data/superbia/loot_table/blocks/*.json` | ✅ 数据包 / KubeJS |
| 进度（成就） | `data/superbia/advancement/progress/*.json` | ✅ 数据包 / KubeJS |
| 文本（标题、正文、语言） | 资源包 `assets/superbia/lang/*.json` | ✅ 资源包 / KubeJS 客户端脚本 |
| 新增物品/方块 | 代码注册 | ❌ 数据包（KubeJS 可加原版风格物品） |
| 机器速度 / 消耗 | `config/superbia-common.toml` | ⚠️ 只能改配置文件（需重启） |

---

## 2. 数据包基础

一个数据包是带 `pack.mcmeta` 的文件夹（或 zip）：

```
my_pack/
  pack.mcmeta
  data/superbia/recipe/my_recipe.json
  data/superbia/guidebook/my_entries.json
```

`pack.mcmeta`：

```json
{
  "pack": {
    "pack_format": 48,
    "description": "Superbia 调整"
  }
}
```

- 1.21.1 的 `pack_format` 是 **48**。
- 单人放在 `saves/<存档>/datapacks/`，服务器放在 `world/datapacks/`。
  1 秒内跟随更新。

**同路径文件会覆盖**：改现有配方用同名文件；新增内容随便起名。

---

## 3. 配方

### 3.1 精密物质工作台配方（`superbia:pride_crafting_table`）

9×9 有序配方。`pattern` 是最多 9 行、每行最多 9 个字符的字符串列表，空格表示空槽。
匹配时忽略图案四周全空的行与列，只按非空格字符围成的形状匹配；该形状可以摆在 9×9 网格内的任意位置。
形状内部的空格必须保持为空，形状之外也不能放任何多余物品。

```json
{
  "type": "superbia:pride_crafting_table",
  "pattern": [
    "         ",
    " SSSSSSS ",
    " SDDDDDS ",
    " SDXXXDS ",
    " SDXXXDS ",
    " SDXXXDS ",
    " SDDDDDS ",
    " SSSSSSS ",
    "         "
  ],
  "key": {
    "S": { "item": "minecraft:stone" },
    "D": { "item": "minecraft:deepslate" },
    "X": { "item": "minecraft:obsidian" }
  },
  "result": { "id": "superbia:artificial_bedrock", "count": 1 }
}
```

| 字段 | 含义 |
|---|---|
| `pattern` | 最多 9 行 × 9 字符；四周空行空列不参与匹配，剩余形状可在 9×9 网格内任意平移 |
| `key` | 字符 → 原料（物品、标签或任意 ingredient） |
| `result` | `{ "id": "...", "count": 1 }`（1.21 的物品栈格式） |

原料也可以用标签，例如 `"D": { "tag": "c:glass_panes" }`。

**无序变体（`superbia:pride_crafting_table_shapeless`）。** 9×9 的无序配方，不看槽位坐标和原料顺序。
`ingredients` 列出 1–81 个原料（物品、标签或任意 ingredient）；材料可以放在网格任意槽位，但非空槽数量必须正好等于原料数量。
多出的非空槽会导致不匹配；同一槽位堆叠多个物品时只要至少 1 个即可，每次合成该槽消耗 1 个。带重叠候选的标签/多选一原料按一一对应匹配。
`result` 与有序配方使用相同的物品栈格式：

```json
{
  "type": "superbia:pride_crafting_table_shapeless",
  "ingredients": [
    { "item": "minecraft:iron_ingot" },
    { "item": "minecraft:gold_ingot" },
    { "tag": "c:glass_panes" }
  ],
  "result": { "id": "minecraft:clock", "count": 1 }
}
```

| 字段 | 含义 |
|---|---|
| `ingredients` | 列表顺序只用于展示；1–81 个必需原料，按无序多重集合与所有非空槽做一一匹配 |
| `result` | `{ "id": "...", "count": 1 }`（与有序配方相同的物品栈格式） |

如果同一盘材料同时满足有序配方与无序配方，优先采用有序配方。无序配方必须使用独立类型，不要把 `pattern`/`key` 与 `ingredients` 混写。

### 3.2 原版有序 / 无序配方

```json
{
  "type": "minecraft:crafting_shaped",
  "pattern": ["IGI", "RCR", "IGI"],
  "key": {
    "I": { "item": "minecraft:iron_ingot" },
    "G": { "item": "minecraft:glass_pane" },
    "R": { "item": "minecraft:redstone" },
    "C": { "item": "minecraft:book" }
  },
  "result": { "id": "superbia:pride_terminal", "count": 1 }
}
```

### 3.3 删除配方

数据包本身不支持"删除"，请**用同名文件覆盖成你想要的内容**，或用 KubeJS 移除
（`ServerEvents.recipes(event => event.remove({ id: "superbia:xxx" }))`，见第 5 节）。

---

## 4. 指导书条目（终端 APP）

放在 `data/superbia/guidebook/<分组>.json`，每个文件是一个 `entries` 数组。

```json
{
  "entries": [
    {
      "id": "my_machine",
      "category": "machines",
      "order": 100,
      "icon": "superbia:pride_crafting_table",
      "items": ["superbia:pride_crafting_table"],
      "recipes": ["superbia:pride_crafting_table"],
      "aliases": ["我的机器", "wo de jiqi"]
    }
  ]
}
```

| 字段 | 含义 |
|---|---|
| `id` | 同时也是语言键后缀 |
| `category` | 目录页：`intro`、`machines`、`materials`、`utility`、`equipment`，默认 `intro` |
| `order` | 同目录内的排序值，默认 `0` |
| `icon` | 列表里的图标 |
| `items` | 条目物品网格（每页 12 个） |
| `recipes` | 显示为配方卡片的配方 id（多个可用箭头翻页） |
| `aliases` | 额外搜索词（拼音、缩写、英文） |
| `structure` | *可选* 多方块示意：多层多行字符串，`N` 下界砖、`B` 人造基岩、`C` 核心 |
| `machine` | *可选*：`"origin_analyst"` 显示解析器材料→核心表 |

标题与正文来自语言文件：

```json
"guide.superbia.my_machine.title": "我的机器",
"guide.superbia.my_machine.text": "在这里写说明。",
"guide.superbia.my_machine.tips": "可选的提示行。"
```

正文里内联物品图标：`{{item:superbia:superbia_ingot}}`。

> 语言文件不属于数据包。需要用**资源包**（`assets/superbia/lang/zh_cn.json`）或 KubeJS 的
> `ClientEvents.lang` 来添加。

---

## 5. 物品标签

```json
{
  "replace": false,
  "values": [
    "minecraft:netherite_sword",
    "minecraft:netherite_pickaxe"
  ]
}
```

保存为 `data/superbia/tags/item/my_tag.json`，在配方里用 `{ "tag": "superbia:my_tag" }`，或在

内置物品标签：

- `superbia:compressor_blacklist` — 物质凝聚器拒绝接收的物品（无法放入、不会增加进度）。默认包含本模组全部物品；数据包/KubeJS 可增删条目来调整黑名单。
- `superbia:harden` — 掉落物不会因岩浆、火焰、仙人掌或爆炸被摧毁，但仍会按原版时间消失。
- `superbia:immortal` — 掉落物既不会消失，也不会被摧毁；它是 `harden` 的完全升级版，加入 `immortal` 的物品不再加入 `harden`（两者同时存在时按 `immortal` 处理）。
- `superbia:anti_disarm` — 受防缴械保护的物品，拒绝生成强制缴械掉落物。

---

## 6. KubeJS

适用于 Minecraft 1.21.1 的 KubeJS 2101.7.x。

### 6.1 添加配方

```js
// kubejs/server_scripts/recipes.js
ServerEvents.recipes(event => {
  // 原版有序配方
  event.shaped('superbia:pride_terminal', [
    'IGI',
    'RCR',
    'IGI'
  ], {
    I: 'minecraft:iron_ingot',
    G: 'minecraft:glass_pane',
    R: 'minecraft:redstone',
    C: 'minecraft:book'
  }).id('kubejs:my_terminal')

  // 精密物质工作台（9x9）走原始 JSON
  event.custom({
    type: 'superbia:pride_crafting_table',
    pattern: [
      '         ',
      ' SSSSSSS ',
      ' SDDDDDS ',
      ' SDXXXDS ',
      ' SDXXXDS ',
      ' SDXXXDS ',
      ' SDDDDDS ',
      ' SSSSSSS ',
      '         '
    ],
    key: {
      S: { item: 'minecraft:stone' },
      D: { item: 'minecraft:deepslate' },
      X: { item: 'minecraft:obsidian' }
    },
    result: { id: 'superbia:artificial_bedrock', count: 2 }
  }).id('kubejs:my_bedrock')
})
```

`pattern` 最多 9 行、每行最多 9 个字符；四周的空行空列不参与匹配，剩余形状仍可在 9×9 内任意平移。
指导书展示时会自动把可见图案居中，不需要为了排版在 `pattern` 里手写留白。

9×9 无序配方使用独立类型与 `ingredients` 列表（位置和顺序都无关）：

```js
event.custom({
  type: 'superbia:pride_crafting_table_shapeless',
  ingredients: [
    { item: 'minecraft:iron_ingot' },
    { item: 'minecraft:gold_ingot' },
    { tag: 'c:glass_panes' }
  ],
  result: { id: 'minecraft:clock', count: 1 }
}).id('kubejs:my_shapeless_clock')
```

### 6.2 删除 / 替换配方

```js
ServerEvents.recipes(event => {
  event.remove({ id: 'superbia:artificial_bedrock' })
  // 再用上面的写法加回你自己的版本
})
```

### 6.3 标签

```js
ServerEvents.tags('item', event => {
  event.add('superbia:my_tag', ['minecraft:iron_sword'])
})
```

### 6.4 语言文本

```js
// kubejs/client_scripts/lang.js
ClientEvents.lang('zh_cn', event => {
  event.add('guide.superbia.my_machine.title', '我的机器')
})
```

### 6.5 KubeJS 改不了的部分

- 机器速度 / 消耗 → 改 `config/superbia-common.toml` 并重启。
- 带独立逻辑的机器 → 需要改 Java（KubeJS 只能加原版风格物品/方块）。

---

## 7. 配置

`config/superbia-common.toml` 存放玩法数值（凝聚器投入、实验室时间、解析器消耗、开局赠送开关、
战斗相关选项）。它在启动时读取，改完需重启游戏或重进世界；数据包和 KubeJS 都改不了它。

---

## 8. 常见问题

| 现象 | 处理 |
|---|---|
| 改了没反应 | 确认数据包在世界里已启用，再 `/reload` |
| JEI 里看不到新配方 | JEI 缓存，等 1 秒或重启 |
| 文本显示成 `guide.superbia.x.title` | 缺语言键（要用资源包或 KubeJS `ClientEvents.lang`） |
| 指导书里找不到新条目 | 检查 `category` 是否为有效目录、文件是否位于 `data/superbia/guidebook/`，并确认语言键与 `id` 对应 |

---

## 9. 最小示例包

```
my_pack/
  pack.mcmeta
  data/superbia/recipe/cheap_terminal.json
  data/superbia/guidebook/my_entries.json
```

`cheap_terminal.json`：

```json
{
  "type": "minecraft:crafting_shapeless",
  "ingredients": [
    { "item": "minecraft:book" },
    { "item": "minecraft:redstone" }
  ],
  "result": { "id": "superbia:pride_terminal", "count": 1 }
}
```

`my_entries.json`（配合资源包或 KubeJS 语言键 `guide.superbia.my_terminal.title/text`）：

```json
{
  "entries": [
    {
      "id": "my_terminal",
      "category": "utility",
      "order": 100,
      "icon": "superbia:pride_terminal",
      "items": ["superbia:pride_terminal"],
      "recipes": ["superbia:pride_terminal"],
      "aliases": ["我的终端", "terminal"]
    }
  ]
}
```
