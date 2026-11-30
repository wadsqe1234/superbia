# 属性/技能设计参考（待定稿）

当前状态：剑只是普通剑的属性，**显示层**已完成（固定红名字 + 乱码"攻击伤害" + 与攻击速度对齐）。
下面是后续做"实际数值/技能"时的参考对象，以及现有可复用的技术点。

## 参考对象

| 来源 | 可借鉴的点 |
|---|---|
| Avaritia（Infinity Sword） | 极高单体伤害；"无限"概念的表达（显示层我们已复刻）；配套的 Cosmic 材质语言 |
| Avaritia Neo（1.21.1） | 现代版本的属性/事件写法，可作为 1.21.1 API 的对照 |
| ManaitaPlus-Legacy (`RealSenPhent/ManaitaPlus-Legacy`) | "木镐/木剑"系列的超规格属性与掉落/采集加成思路，数值设计可参考 |

> 只参考设计思路与数值区间，不拷贝代码或美术。

## 已具备的技术底座

| 能力 | 现状 | 位置 |
|---|---|---|
| 自定义物品注册 | ✅ | `ModItems` / `Superbia` |
| 自定义配方类型（9×9） | ✅ | `ModRecipes` / `PrideForgeRecipe` |
| 属性修改器（攻击力等） | ⬜ 未做 | 可在 `ModItems` 里给物品加 `ATTRIBUTE_MODIFIERS` 组件 |
| 攻击/命中事件 | ⬜ 未做 | NeoForge `PlayerInteractEvent` / `LivingIncomingDamageEvent` 等 |
| 特殊 tooltip 显示 | ✅ | `client/SwordTooltip.java` |
| 星空叠加层 | ✅（仅剑） | `mixin/MixinItemRenderer.java` + `gen_stars.py` |

## 待决问题（做数值前需要定）

1. 伤害上限怎么表达："数值极大" vs "一击必杀" vs "无视护甲"；
2. 是否有范围伤害 / 连锁 / 对 BOSS 特殊规则；
3. 平衡口径：本模组是"贵而强"，是否需要消耗/冷却/代价（Avaritia 系通常不设）；
4. 与其它模组（Apotheosis 等）的属性系统是否要兼容。
