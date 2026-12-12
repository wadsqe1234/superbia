# 用数据包与 KubeJS 修改 Superbia 内容

这篇文档讲怎么在不改代码的前提下调整本模组的内容：配方、研发节点、指导书条目、标签、掉落和进度
都是数据驱动的，KubeJS 也可以从脚本里改它们。

以下内容全部是可选的。模组自带完整数据文件，你是在它们的基础上新增或覆盖。

---

## 1. 哪些能改、哪些不能

| 内容 | 位置 | 可改 |
|---|---|---|
| 配方（所有类型） | `data/superbia/recipe/*.json` | ✅ 数据包 / KubeJS |
| 研发节点 | `data/superbia/research/*.json` | ✅ 数据包 / KubeJS |
| 指导书条目（终端 APP） | `data/superbia/guidebook/*.json` | ✅ 数据包 / KubeJS |
| 物品标签 | `data/superbia/tags/item/*.json` | ✅ 数据包 / KubeJS |
| 掉落表 | `data/superbia/loot_table/blocks/*.json` | ✅ 数据包 / KubeJS |
| 进度（成就） | `data/superbia/advancement/progress/*.json` | ✅ 数据包 / KubeJS |
| 文本（标题、正文、语言） | 资源包 `assets/superbia/lang/*.json` | ✅ 资源包 / KubeJS 客户端脚本 |
| 新增物品/方块 | 代码注册 | ❌ 数据包（KubeJS 可加原版风格物品） |
| 机器逻辑、研发判定 | Java | ❌ |
| 机器速度 / 消耗 | `config/superbia-common.toml` | ⚠️ 只能改配置文件（需重启） |

---

## 2. 数据包基础

一个数据包是带 `pack.mcmeta` 的文件夹（或 zip）：

```
my_pack/
  pack.mcmeta
  data/superbia/recipe/my_recipe.json
  data/superbia/research/my_node.json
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
- 改完执行 `/reload`。Superbia 每次 `/reload` 都会重新读取研发与指导书数据，JEI 的隐藏状态约
  1 秒内跟随更新。

**同路径文件会覆盖**：改现有配方用同名文件；新增内容随便起名。

---

## 3. 配方

### 3.1 精密物质工作台配方（`superbia:pride_crafting_table`）

9×9 图案。`pattern` 必须是 **9 行、每行 9 个字符**，空格表示空槽。

```json
{
  "type": "superbia:pride_crafting_table",
  "pattern": [
    "         ",
    " DDDDDDD ",
    " DDDDDDD ",
    " DDXXXDD ",
    " DDXXXDD ",
    " DDXXXDD ",
    " DDDDDDD ",
    " DDDDDDD ",
    "         "
  ],
  "key": {
    "D": { "item": "minecraft:deepslate" },
    "X": { "item": "minecraft:obsidian" }
  },
  "result": { "id": "superbia:artificial_bedrock", "count": 1 },
  "unlock": "artificial_bedrock_block"
}
```

| 字段 | 含义 |
|---|---|
| `pattern` | 9 行 × 9 字符 |
| `key` | 字符 → 原料（物品、标签或任意 ingredient） |
| `result` | `{ "id": "...", "count": 1 }`（1.21 的物品栈格式） |
| `unlock` | *可选* 研发组；未解锁时产物隐藏且拿不出来 |

原料也可以用标签，例如 `"D": { "tag": "c:glass_panes" }`。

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

## 4. 研发节点

每个节点一个 JSON，放在 `data/superbia/research/<id>.json`。文件名就是节点 id
（`superbia:<名字>`）。

```json
{
  "tier": "advanced",
  "hidden": false,
  "icon": "superbia:galaxy_in_jar",
  "x": 2,
  "y": 0,
  "requires": ["superbia:compress_matter"],
  "stages": [
    {
      "objectives": [
        { "type": "have_item", "target": "superbia:artificial_dark_matter", "count": 16 }
      ]
    },
    {
      "objectives": [
        { "type": "kill", "target": "minecraft:wither", "count": 1 }
      ]
    }
  ],
  "unlocks": ["material_galaxy"]
}
```

| 字段 | 含义 |
|---|---|
| `tier` | `basic` / `advanced` / `expert` / `ultimate` |
| `hidden` | 是否在前置全部完成前隐藏 |
| `icon` | 节点里显示的物品 |
| `x` / `y` | 在该阶段画布内的格子坐标 |
| `requires` | 前置节点 id 列表 |
| `stages` | 有序阶段：依次完成 0、1……最后手动确认 |
| `unlocks` | 完成时解锁的研发组（配方与指导书条目会用） |

### 目标类型

| `type` | 额外字段 | 计数条件 |
|---|---|---|
| `kill` | `target`（实体） | 玩家击杀该实体 |
| `observe` | `target`、`seconds` | 持续注视该实体 N 秒 |
| `observe_block` | `target`、`seconds` | 持续注视该方块 N 秒 |
| `walk_equipped` | `items`、`require_all`、`movement` | 穿戴指定物品移动距离（`walk`/`sprint`/`fly`/`swim`/`any`） |
| `deplete_durability` | `target` | 消耗耐久 |
| `break_item` | `target` | 物品损坏 |
| `collect` | `target` 或 `tag` | 拾取物品 |
| `craft` | `target` 或 `tag` | 合成物品 |
| `use_item` | `target` 或 `tag` | 使用物品 |
| `place_block` | `target` | 放置方块 |
| `break_block` | `target` | 破坏方块 |
| `have_item` | `target` 或 `tag` | 背包中持有 |
| `have_all` | `items` | 同时持有列出的全部物品 |
| `dimension` | `target`（维度 id） | 玩家身处该维度 |
| `biome` | `target`（群系 id） | 玩家身处该群系 |
| `height` | `min`、`max` | 玩家 Y 坐标在范围内 |

通用可选字段：`count`（默认 1）、`label`（自定义显示名键）、`tag`（用物品标签代替单个物品）。

> `dimension`、`biome`、`height`、`have_item`、`have_all` 是"保持为真"型条件，计数恒为 1。

---

## 5. 指导书条目（终端 APP）

放在 `data/superbia/guidebook/<分组>.json`，每个文件是一个 `entries` 数组。

```json
{
  "entries": [
    {
      "id": "my_machine",
      "tier": "advanced",
      "unlock": "machine_pride_crafting_table",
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
| `tier` | 出现在指导书哪一页 |
| `unlock` | 研发组 **或** 研发节点 id；留空表示一直可见 |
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

## 6. 物品标签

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
研发目标里用 `tag` 字段引用。

---

## 7. KubeJS

适用于 Minecraft 1.21.1 的 KubeJS 2101.7.x。

### 7.1 添加配方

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
      ' DDDDDDD ',
      ' DDDDDDD ',
      ' DDXXXDD ',
      ' DDXXXDD ',
      ' DDXXXDD ',
      ' DDDDDDD ',
      ' DDDDDDD ',
      '         '
    ],
    key: {
      D: { item: 'minecraft:deepslate' },
      X: { item: 'minecraft:obsidian' }
    },
    result: { id: 'superbia:artificial_bedrock', count: 2 },
    unlock: 'artificial_bedrock_block'
  }).id('kubejs:my_bedrock')
})
```

### 7.2 删除 / 替换配方

```js
ServerEvents.recipes(event => {
  event.remove({ id: 'superbia:artificial_bedrock' })
  // 再用上面的写法加回你自己的版本
})
```

### 7.3 标签

```js
ServerEvents.tags('item', event => {
  event.add('superbia:my_tag', ['minecraft:iron_sword'])
})
```

### 7.4 语言文本

```js
// kubejs/client_scripts/lang.js
ClientEvents.lang('zh_cn', event => {
  event.add('guide.superbia.my_machine.title', '我的机器')
})
```

### 7.5 研发节点、指导书等数据

`kubejs/data/` 会被当作数据包加载。放进去即可：

```
kubejs/data/superbia/research/my_node.json
kubejs/data/superbia/guidebook/my_entries.json
```

然后 `/reload`。研发与指导书没有专门的 KubeJS 接口，这是最省事的方式。

### 7.6 KubeJS 改不了的部分

- 机器速度 / 消耗 → 改 `config/superbia-common.toml` 并重启。
- 研发判定逻辑、新增目标类型 → 需要改 Java。
- 带独立逻辑的机器 → 需要改 Java（KubeJS 只能加原版风格物品/方块）。

---

## 8. 配置

`config/superbia-common.toml` 存放玩法数值（凝聚器投入、实验室时间、解析器消耗、开局赠送开关、
战斗相关选项）。它在启动时读取，改完需重启游戏或重进世界；数据包和 KubeJS 都改不了它。

---

## 9. 常见问题

| 现象 | 处理 |
|---|---|
| 改了没反应 | 确认数据包在世界里已启用，再 `/reload` |
| JEI 里看不到新配方 | JEI 缓存，等 1 秒或重启 |
| 指导书条目看不到 | `unlock` 对应的研发组/节点没完成，或 `tier` 写错 |
| 文本显示成 `guide.superbia.x.title` | 缺语言键（要用资源包或 KubeJS `ClientEvents.lang`） |
| 未解锁配方的产物拿不出来 | 这是设计如此：`unlock` 组还没解锁 |

---

## 10. 最小示例包

```
my_pack/
  pack.mcmeta
  data/superbia/recipe/cheap_terminal.json
  data/superbia/research/starter_kit.json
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

`starter_kit.json`：

```json
{
  "tier": "basic",
  "hidden": false,
  "icon": "superbia:pride_terminal",
  "x": 4,
  "y": 0,
  "requires": [],
  "stages": [
    { "objectives": [{ "type": "have_item", "target": "minecraft:book", "count": 1 }] }
  ],
  "unlocks": []
}
```
