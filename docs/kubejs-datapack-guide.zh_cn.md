# 数据包与 KubeJS 指南（Superbia 26 线）

本指南只描述已迁移到 **Minecraft 26.1.2 / NeoForge 26.1.2.130 / Java 25** 的独立 `superbia-26.1.2` 工程。它不是旧 1.21.1 存档或旧脚本的直接兼容承诺。

## 1. 支持方式与边界

- Superbia 的核心 Java 代码不引用 KubeJS 类；KubeJS 是可选的开发/整合包脚本依赖，不装也能运行模组。
- JEI 同样可选；Superbia 最终 jar 不捆绑 JEI 或 KubeJS。
- 数据驱动内容通过服务端资源重载读取：配方、已迁机器规则、物品标签、图鉴 JSON 等。
- 代码注册的物品、方块、实体、自定义伤害类型、Menu/Screen 不能由脚本凭空补齐。

## 2. 目标版本格式

从目标产物 `version.json` 核对：Minecraft 26.1.2，`pack_version.data_major=101`、`data_minor=1`。数据包 `pack.mcmeta` 应按 26.1.2 的数据包格式声明；不要沿用旧 1.21.1 的 `pack_format=48`。

模型、物品定义、配方、标签和进度的目标 schema 可在本工程 `src/main/resources` 查看；资源回归测试会检查已迁数据不含旧对象型 Ingredient。

## 3. 傲慢工坊 9×9 配方

类型：`superbia:pride_crafting_table`。目标 codec 由 `pattern`、`key`、`result` 三字段组成：

```json
{
  "type": "superbia:pride_crafting_table",
  "pattern": [
    " A ",
    "ABA",
    " A "
  ],
  "key": {
    "A": "minecraft:gold_ingot",
    "B": "#c:ingots/iron"
  },
  "result": {
    "id": "superbia:superbia_nugget",
    "count": 3
  }
}
```

- `pattern`：最多 9 行，每行最多 9 字符；空格必须为空。非空形状可在 9×9 内平移匹配，形状之外必须为空。
- `key`：字符到 **目标 Ingredient** 的映射。物品是 `"namespace:id"`，标签是 `"#namespace:path"`；也可以写这些字符串的数组表示多选一（例如 `["minecraft:soul_sand", "minecraft:soul_soil"]`）。
- `result`：目标 `ItemStackTemplate` 格式 `{ "id": "...", "count": n }`。
- 旧 1.21.1 教程中的 `{ "item": "..." }` / `{ "tag": "..." }` 对象写法不用于本目标线示例；混合旧写法可能在配方解析时失败。

### 3.1 无序变体（`superbia:pride_crafting_table_shapeless`）

9×9 的无序配方，不看槽位坐标和原料顺序。`ingredients` 列出 1–81 个目标 Ingredient 字符串（物品
`"namespace:id"`、标签 `"#namespace:path"` 或任意目标 ingredient JSON）；材料可以放在网格任意槽位，但非空槽数量必须正好等于原料数量。
多出的非空槽会导致不匹配；同一槽位堆叠多个物品时只要至少 1 个即可，每次合成该槽消耗 1 个。带重叠候选的标签/多选一原料按一一对应匹配。
`result` 与有序配方使用相同的 `ItemStackTemplate` 格式：

```json
{
  "type": "superbia:pride_crafting_table_shapeless",
  "ingredients": [
    "minecraft:iron_ingot",
    "minecraft:gold_ingot",
    "#c:glass_panes"
  ],
  "result": { "id": "minecraft:clock", "count": 1 }
}
```

| 字段 | 含义 |
|---|---|
| `ingredients` | 列表顺序只用于展示；1–81 个必需目标原料，按无序多重集合与所有非空槽做一一匹配 |
| `result` | `{ "id": "...", "count": 1 }`（与有序配方相同的物品栈格式） |

如果同一盘材料同时满足有序配方与无序配方，优先采用有序配方。无序配方必须使用独立类型，不要把 `pattern`/`key` 与 `ingredients` 混写。

### 3.2 返还物与耐久消耗（可选）

有序配方（`superbia:pride_crafting_table`）与无序配方（`superbia:pride_crafting_table_shapeless`）都支持两个可选 map；不写这两个字段的旧配方保持原来的“每个匹配格消耗 1 个”行为。

- `remainders`：显式指定某格原料消耗后返还什么物品。有序配方按 `key` 字符索引；无序配方按 `ingredients` 的 **0 起索引**（JSON 字符串 `"0"`、`"1"`…）索引。值是物品栈 `{ "id": "...", "count": 1 }`，可带组件。每个匹配格每次合成消耗 1 个原料，并返还指定的 1 份物品栈。
  - 不写该条目时，被消耗的原料自动沿用目标版本自身的合成返还物（例如牛奶桶消耗后返还空桶），原版蛋糕式材料不需要额外配置。
  - 显式条目会覆盖该原料的自动返还物；返还物进入玩家背包，背包满时掉落在玩家身边，不会塞回工作台格子。
- `durability_cost`：把某格原料从“消耗 1 个”改为“保留原物品并损失 N 点耐久”，N 为正整数。有序配方按 `key` 字符索引，无序配方按 `ingredients` 的 0 起索引；工具留在原格，其他组件保留。
  - 匹配时该原料必须是可损坏物品且仍有可用耐久；带“不可破坏”组件的物品不适用。允许最后一次合成把耐久扣到 0，此时工具损坏并消失。
  - 该消耗是配方固定值，不受耐久附魔影响；同一原料/索引不能同时出现在 `remainders` 与 `durability_cost` 中。
  - 键/索引非法、索引越界、返还物为空栈、耐久值不是正整数等会在配方加载时被拒绝。

打火石 + 粗铁 → 铁锭（消耗打火石 1 点耐久）的有序例子：

```json
{
  "type": "superbia:pride_crafting_table",
  "pattern": ["FI"],
  "key": {
    "F": "minecraft:flint_and_steel",
    "I": "minecraft:raw_iron"
  },
  "durability_cost": { "F": 1 },
  "result": { "id": "minecraft:iron_ingot", "count": 1 }
}
```

显式返还物（有序按字符）与无序 0 起索引示例：

```json
"remainders": { "M": { "id": "minecraft:bucket", "count": 1 } }
```

```json
"remainders": { "0": { "id": "minecraft:bucket", "count": 1 } },
"durability_cost": { "1": 1 }
```

内置示例：下界之星配方（`superbia:nether_star`）：

```json
{
  "type": "superbia:pride_crafting_table",
  "pattern": [" R ", "HHH", "SSS", "BSC", " D "],
  "key": {
    "H": "minecraft:wither_skeleton_skull",
    "S": ["minecraft:soul_sand", "minecraft:soul_soil"],
    "B": "superbia:artificial_bedrock_sword",
    "C": "superbia:artificial_bedrock_axe",
    "D": "superbia:artificial_bedrock_bow",
    "R": "#minecraft:arrows"
  },
  "durability_cost": { "B": 1, "C": 1, "D": 1 },
  "result": { "id": "minecraft:nether_star", "count": 1 }
}
```

人造基岩剑、斧、弓各损失 1 点耐久并留在原格（若因此扣到 0 则损坏消失）；凋灵骷髅头颅、灵魂沙或灵魂土、任意箭（`#minecraft:arrows` 标签，包含普通箭、光灵箭、药箭）正常消耗。`S` 直接写成两个物品的数组原料，不新增 `wither_summon_base_blocks` 物品标签。

同样的配方经 KubeJS 提交：

```js
event.custom({
    type: 'superbia:pride_crafting_table_shapeless',
    ingredients: ['minecraft:iron_ingot', 'minecraft:gold_ingot', '#c:glass_panes'],
    result: { id: 'minecraft:clock', count: 1 }
}).id('kubejs:my_shapeless_clock')
```

## 4. KubeJS 实测支持

开发 runtime 使用 KubeJS `26.1.2-8.0.9+neoforge` beta、Rhino `2101.2.8-build.91+Rhino-1.21` beta 与 `better-advanced-tooltips 2601.1.0-build.11`。开发依赖不进入 Superbia 发布 jar。

### 4.1 添加自定义工坊配方

把 [`kubejs_examples/superbia.js`](../kubejs_examples/superbia.js) 复制到实例的 `kubejs/server_scripts/`。核心写法：

```js
ServerEvents.recipes(event => {
    event.custom({
        type: 'superbia:pride_crafting_table',
        pattern: [' A ', 'ABA', ' A '],
        key: {
            A: 'minecraft:gold_ingot',
            B: '#c:ingots/iron'
        },
        result: { id: 'superbia:superbia_nugget', count: 3 }
    }).id('superbia:kubejs_example_nugget')
})
```

`event.custom` 也直接支持 `remainders` 与 `durability_cost`。例如用打火石（损失 1 点耐久）加粗铁合成铁锭：

```js
event.custom({
    type: 'superbia:pride_crafting_table',
    pattern: ['FI'],
    key: {
        F: 'minecraft:flint_and_steel',
        I: 'minecraft:raw_iron'
    },
    durability_cost: { F: 1 },
    result: { id: 'minecraft:iron_ingot', count: 1 }
}).id('kubejs:flint_iron_ingot')
```

无序配方中这两个 map 的键是 `ingredients` 的 0 起索引字符串：`remainders: { '0': { id: 'minecraft:bucket', count: 1 } }`、`durability_cost: { '1': 1 }`。

先以单条探针验证，再把**随库示例整份临时复制到开发实例**验证；两次脚本在验证后均已从 run 目录删除，不随模组自动加载。

单条探针日志：脚本 0 errors/0 warnings，`Added 1 ... 0 failed`，RecipeManager `Loaded 1556`（基线 1555），JEI 工坊 `registered pride_crafting_table=26`（原 25 + 新增 1）。

随库三条示例整份日志：

- `Loaded 2/2 KubeJS server scripts ... with 0 errors and 0 warnings`
- `Added 3 recipes, removed 0 recipes, modified 0 recipes, with 0 failed recipes`
- `RecipeManager Loaded 1558 recipes`（基线 1555 + 3）
- JEI `registered pride_crafting_table=28`（原 25 + 3）

因此目标线已实测：KubeJS 可以加入使用物品和标签原料的自定义序列化器配方；工坊定向同步会把新增配方发送到客户端，JEI 工坊真实页也全部收到。示例文件本身不会自动安装，需由整合包作者复制到 `kubejs/server_scripts/`。

### 4.2 删除与替换

- 按配方 id 删除在目标开发 runtime 验证过 `event.remove({ id: 'superbia:artificial_bedrock' })` 可移除自带配方且 failed 0。
- 旧线还验证过 `event.shaped` 加入带 `superbia:` 命名空间的原版类型配方。
- 示例注释给出按 `output` + `type` 删除的写法；目标线未对每种过滤组合逐项验收。
- 自动重载/替换后 GUI/JEI 刷新、移除客户端旧缓存等未完整实测。正式整合包建议改脚本后重启验证。

### 4.3 不能由本模组脚本改的部分

- KubeJS 通用能力可以增删原版/数据驱动配方、标签、语言等，但 Superbia 没有专属 KubeJS 插件 API。
- 机器速度、每份消耗与配置项来自服务端配置，不属于 KubeJS 可修改的范围。
- Superbia 没有专属 KubeJS 插件 API；脚本不能替代代码实现新的机器逻辑或新增界面。

## 5. 发布与排查

1. 玩家只需安装 Superbia；JEI、KubeJS 均不写入 jar 的依赖。
2. 若脚本无效，先看日志中 `KubeJS Server/Added ... failed recipes` 与 `KubeJS/server_scripts` 解析错误。
3. 旧 1.21.1 示例中的对象型原料（`{ "item": ... }` / `{ "tag": ... }`）应改写为目标字符串格式（`"minecraft:..."` / `"#c:..."`）；产物 id 必须是已注册物品。
4. `remainders` 不生效：有序配方是否用 `key` 字符、无序配方是否用 `'0'` 起索引字符串；显式返还物是否为非空物品栈。
5. `durability_cost` 不生效：工具是否可损坏且仍有耐久（“不可破坏”物品不适用）；同一原料不能同时写 `remainders` 和 `durability_cost`。
6. 数据包/KubeJS 属于额外扩展入口；支持版本与完整内容见工程 README 与 CHANGELOG。
