# 研发系统设计稿（草案 v1）

> 目标：让玩家必须完成**多样化的研发任务**才能解锁我们机器里的特定配方；
> 不修改原版工作台/锻造台；不引入强制等待时间；无概率失败。

---

## 1. 总体结构

```
玩家
 └─ 研发台（新功能方块，独立于现有四台机器）
     ├─ 读取 data/superbia/research/*.json（研发节点定义）
     ├─ 显示：节点列表 / 每个节点的目标进度 / 解锁内容
     └─ 全部目标达成 → 服务端授予"已研发"标记 → 自动解锁对应配方组

解锁标记
 ├─ 服务端：玩家 Attachment（Map<researchId, 进度> + Set<researchId> 已完成）
 ├─ 同步到客户端（GUI 进度条 + JEI 隐藏/显示需要）
 └─ 机器门禁：取产物前检查配方所属 research 是否已完成
```

## 2. 研发节点（JSON，数据包驱动）

```json
{
  "id": "bedrock_basics",
  "group": "artificial_bedrock",
  "display": {
    "title": "人造基岩的基础",
    "desc": "理解基岩的不可破坏性来自何处。",
    "icon": "superbia:artificial_bedrock"
  },
  "objectives": [
    { "type": "kill",            "entity": "minecraft:zombie",        "count": 20 },
    { "type": "observe",         "entity": "minecraft:enderman",      "count": 3 },
    { "type": "walk_equipped",   "items": ["superbia:superbia_boots"], "blocks": 200 },
    { "type": "deplete_durability", "item": "minecraft:diamond_pickaxe", "amount": 500 }
  ],
  "unlocks": { "groups": ["artificial_bedrock"] }
}
```

- `group`：配方组 id，同一组里的配方共享一个研发节点（你提到的"打包解锁"）。
- `objectives`：**全部达成**才算完成（AND）；同一目标内的多条目按类型语义处理（如 `items` 是"任意一件"）。
- 无 `time` 字段 —— 不做等待。

## 3. 目标类型（v1 计划）

| type | 参数 | 计数方式 |
|---|---|---|
| `kill` | entity, count | 击杀对应生物（玩家造成死亡即可） |
| `observe` | entity, count | **望远镜**对准该实体持续观察（累计 tick 或次数） |
| `walk_equipped` | items, blocks | 穿戴指定装备（任一/全部可配置）行走的累计距离 |
| `deplete_durability` | item, amount | 指定物品累计消耗耐久 |
| `collect` | item, count | 累计获得指定物品 |
| `craft` | item, count | 累计合成指定物品 |
| `place_block` | block, count | 累计放置 |
| `break_block` | block, count | 累计破坏 |
| `use_item` | item, count | 累计使用（右键） |
| `dimension` | dimension | 首次到达维度 |
| `biome` | biome | 首次到达生物群系 |
| `height` | min/max Y | 首次到达高度区间 |

> 这些都在服务端事件里统计，不依赖 tick 计时器，开销可控（每类一个事件监听 + 哈希查找）。

## 4. 进度存储

- NeoForge `AttachmentType` 挂在 `ServerPlayer` 上：
  - `Map<String, Map<String, Integer>>`：researchId → objectiveIndex → 进度值
  - `Set<String> completed`：已完成的 researchId
- **同步**：客户端需要显示进度条 → 用自定义包（或复用 Attachment 的同步能力）。
- 跨存档：随玩家存档保存（UUID 绑定），换世界不保留（与原版进度一致）。

## 5. 配方门禁

- 只影响**我们自己的配方类型**（`superbia:pride_crafting_table` / `compressor` / `dark_matter_lab` / `origin_analyst`）。
- 给这些 recipe codec 增加可选字段 `"research": "bedrock_basics"` 或 `"group": "artificial_bedrock"`。
- 各机器的 Menu 在"取出产物"前校验：未完成 → 不允许取出（产物槽显示锁定图标 + 提示文字）。
- 原版工作台/锻造台**不加**任何门禁。

## 6. JEI 联动

- 启动时：所有"有 research 要求"的配方 → `IRecipeManager#hideRecipes`。
- 物品**不隐藏**（名称可见，符合要求）。
- 玩家完成研发后：客户端收到同步 → 对已完成组调用 `unhideRecipes`（或 `addRecipes`），即时生效。
- 未解锁的配方在 JEI 里完全看不到（而不是显示灰图）。

## 7. 研发台方块（待定细节）

| 项 | 草案 |
|---|---|
| 中文名 | 研发台（或"本源研究终端"） |
| 英文名 | Research Console |
| 交互 | 右键打开 GUI：左侧节点列表（树状），右侧当前节点的目标清单与进度 |
| 状态 | 未解锁节点可查看条件（避免玩家毫无头绪） |
| 外观 | 与现有机器同一套材质风格，需新贴图 + GUI |

## 8. 分期实现计划

| 阶段 | 内容 | 可单独验证 |
|---|---|---|
| P1 | 数据层：Research 定义、Attachment、进度统计事件、完成判定 | 用 `/give`+行为累计进度，日志确认完成 |
| P2 | 门禁：4 类机器菜单校验 + 锁定提示 | 未完成时无法取产物，完成后可正常取 |
| P3 | 研发台方块 + GUI（列表/目标/进度） | 游戏内可视化查看与完成 |
| P4 | JEI 隐藏/解锁联动 | 未解锁配方不可见，解锁后即时出现 |

## 9. 待你确认

1. 方块名称（中文/英文）与外观风格；
2. 第一批研发节点数量与内容（你给清单，我按 JSON 生成）；
3. `observe` 的判定：望远镜对准持续 1 秒算 1 次，还是累计 5 秒算 1 次？
4. `walk_equipped` 是否要求"穿齐整套"还是"任意一件"？
5. 进度是否需要在动作条/聊天里提示（如"研发进度：3/20"），还是只在 GUI 里看？
