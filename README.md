# Superbia — Minecraft 26.1.2 / NeoForge

分立的 26 线开发工程。当前完成 P0–P2，正在做 P3/P4/P5：Minecraft 26.1.2、NeoForge 26.1.2.130、Java 25、ModDevGradle 2.0.147、Gradle 9.2.1。已迁入纯 JDK 存储核心、账本写入/搜索扩展点、配方图案裁剪；现有 13 个测试类共 93 项（含目标存储 codec 往返测试、图鉴 JSON 解码测试、迁移数据/模型资源 schema 回归3项）。P3 已迁入配置、开发开关、声音标识符、玩家附件、粒子、存储数据组件、进度触发器、标签键、按目标 API 重写的 9×9 自定义配方与序列化器、图鉴/便携读取器/API 版本与配方只读入口，以及 **40 个 ModItems 注册物品、6 个方块及其 BlockItem**（共46个物品；含 7 个基础成品、锻造模板、9 个蓄力核心、人工基岩、超级块、人造黑洞驱动盘、暗物质护盾、暗物质强化三叉戟、暗物质强化重锤、暗物质强化弩、8 件数据驱动护甲、4 把组件化傲慢工具、5 件人工基岩工具/剑、可投掷微型人造黑洞、可放置的傲慢工坊、傲慢凝聚器、暗物质实验室与本源解析器），并注册仅列出当前已迁46个物品的创造页签 `main`；已迁入4套方块实体/菜单（`pride_crafting_table`、`pride_matter_compressor`、`dark_matter_lab`、`pride_origin_analyst`）及后两者服务端ticker，实体类型2个。全部43个已注册物品已有目标 `assets/superbia/items/*.json` 定义，其中护盾使用目标 `special + minecraft:shield` 条件模型。P4 已迁入 `storage/data` 的频道记录、类型表和基于 `SavedDataType`/Codec 的世界存储数据层，全部旧 `assets/`（309 文件）和模组图标，以及 **112 个数据文件，全部已由整合服实际加载无错误**：5 个 guidebook（22 条目）、43 个 tags、4 个自定义 damage_type、38 个配方（24 个9×9傲慢工坊、9个锻造转换、3个有序、2个无序）、6 个已注册方块战利品表、16 个进度节点（根节点及已迁材料/工具/机器/核心/暗物质武器分支）；配方 Ingredient 已从旧无类型对象转成目标字符串形式（130个item+6个tag引用），并且9×9配方placementInfo改为首次使用时才计算以避开标签尚未绑定。38 tags包含原31项及新增过滤行为标签dragon_immune6、wither_immune6、mineable/pickaxe6、minecraft:swords1（仅人工基岩剑）、enchantable/durability4（暗物质护盾+强化三叉戟+强化重锤+强化弩）、enchantable/crossbow1、enchantable/trident1、enchantable/mace1、enchantable/weapon1、enchantable/fire_aspect1、anti_disarm8、annihilation_bomb_immunity6；其余包含人工基岩工具修复标签、当前46项凝聚器黑名单（旧线56项，余10项待补回）、当前已注册物品的immortal14项（旧18）与harden32项（旧38）、金属/工具/护甲/猪灵/冻结免疫/可修剪装备/信标/钻石级兼容标签、模板标签（将目标已移除的`#minecraft:trim_templates`展开为18个纹饰模板+下界合金模板+本模组模板共20项）。其余旧数据22文件（10 recipes、4 loot_table、6 advancements、2 tags）尚未迁。图鉴的服务端重载监听器与 `GuideSyncPayload` 已注册并实际在整合服加载/下发22条，存储协议的共享 DTO/wire codecs 与同步条目计量器、目标 ToolMaterial/equipment asset 定义及护甲贴图路径已适配。事件层已迁入人工基岩套装效果（非穿甲最终伤害单次封顶5点、离开火源立即灭火、穿齐触发`full_bedrock_set`）、独立`SuperbiaSetProgress`检测傲慢四件套触发`full_superbia_set`、人工基岩剑/斧100%斩首掉落头颅、手持村民倾倒核心吸引附近村民，以及IMMORTAL/HARDEN掉落物标签处理；爆炸Detonate监听也已接入主类，从受影响列表移除所有isInvulnerable掉落物。另迁入`ItemDescriptions`的阶段映射，为42个已有本地化描述的已注册物品在tooltip名称后追加深灰斜体说明（中英文键均已核对），其余物品描述待对应注册时补齐；`ArmorAbilities`事件层已迁入并适配Identifier，包含头盔饱食/饱和/隐藏无限夜视/补氧、胸甲清除已有非增益效果与独立飞行状态维护、护腿火焰伤害取消/熄灭及步态移速注入、靴子摔落取消与台阶/跳跃属性；飞行切换payload、独立ChestFlightNetworking注册及客户端ChestFlightClient双击跳跃预测已迁入；客户端`HelmetVision`已迁并适配目标不可取消的可变FogData（环境近-8、远min(96,有效视距×16)并同步skyEnd/cloudEnd）；旧MixinLivingEntityEffects已由目标`MobEffectEvent.Applicable`源头拒绝（非增益、傲慢胸甲→DO_NOT_APPLY）替代；`MixinFluidSlowdown`已按目标`travelInWater`/`travelInLava`重写5处重定向并入`superbia.mixins.json`（require=1）；防缴械`AntiDisarm`及Inventory.setItem/Slot.set两个定向Mixin也已迁入（玩家主动丢弃放行，强制缴械掉落拦截并短窗阻止对应清槽，标签当前8项已注册傲慢装备）；FixedMode已形成代码完整的启用切片：纯规则类与目标冷却守卫、库存/主列表/装备写入/直接穿戴/槽位/死亡掉落守卫（全模组共9个定向Mixin）、切换payload与独立网络注册、默认H可重绑键位（目标KeyMapping.Category及中英新分类键）、管理员`/superbia fixed off <targets>`命令均已迁；服务端翻转FIXED_MODE并即时提示，死亡掉落以目标实际Player.dropEquipment(ServerLevel)阶段放行而非依赖未迁战斗守护。但这些锁定/放行/防复制/冷却/死亡行为尚未受控实测，不能宣称玩法验收；上述套装能力、防缴械、实际飞行、流体移速与清晰视野仍未经受控游戏内验证，不能宣称完整回归通过。傲慢完整战斗守护`SuperbiaSetGuard`及核心使用等其余事件仍未迁。**目标开发客户端已实际启动到运行态并观察到整合服进入单人世界**：当前物品/方块/方块实体/菜单与2个黑洞实体完成注册，整合服加载 **1550条配方、1632条进度（原1617+新15，客户端可见树加载8条）**、图鉴22条真实同步，完整模型烘焙无模组相关警告、已迁数据包（含immortal/harden过滤标签）加载 ERROR/WARN 0；尚无受控背包画面/放置/交互玩法验收。ModItems/ModBlocks/ModMenus/ModEntities 仍是**部分注册**，其余弓弩与投射物、终端/阅读器/炸弹、存储设备/其余机器方块与方块实体、其余菜单、完整实体内容与客户端渲染/屏幕、完整创造页签条目、玩法、网络注册及客户端类仍在旧线，已复制资源不代表全部目标版本可用。`mod_version=0.1.0` 是脚手架占位，不是 26 线发行决定。

## Build

```sh
# Windows
gradlew.bat build

# Linux / macOS
./gradlew build
```

产物位于 `build/libs/`。本机专用工具链、Gradle home、临时目录与 JDK ZipFS 兼容回退由 Windows wrapper 提供，详情见仓库外交接文档；其它机器可让 wrapper 使用正常的 `JAVA_HOME` / Gradle 配置。

数据生成 run 在 26.x 模板中分为 `runClientData` / `runServerData`；旧模板生成的 `data { data() }` 在 ModDevGradle 2.0.147 下不能运行，已改为 `clientData` / `serverData`。当前无 datagen provider，不把 run 成功等同于玩法验收。

## Notes

- 26 线不承诺读取 1.21.1 旧存档；启动期 ASM watchdog 首版暂不迁入，常规护甲防护与 Mixin/事件层继续迁移。
- JEI：目标 `29.54.0.123` 已以 compileOnly API + runtimeOnly 完整模组接入开发配置并真实加载（MezzConfig 0.7.1，ERROR/FATAL0），最终jar不捆绑JEI类。阶段插件已按目标API迁入，实际注册3个手绘机器分类/催化物：物质凝聚器(占位1条)、暗物质实验室(旧线实际只注册lab_fast这一条)、本源解析器(9条材料→核心)。傲慢工坊9×9真实配方页/转移处理器尚未迁（目标客户端不再向模组暴露旧getAllRecipesFor，需目标配方展示/同步），高压锅两分类仍缺未迁机器，当前未注册；尚无页面视觉操作验收。KubeJS：开发runtimeOnly锁定beta `26.1.2-8.0.9+neoforge`，必需Rhino beta `2101.2.8-build.91+Rhino-1.21`（实机证明旧release build.85被KubeJS拒绝）及Better Advanced Tooltips release `2601.1.0-build.11`；三者仅开发测试、最终jar不捆绑。整合客户端已同时加载KubeJS/Rhino/工具提示/JEI/本模组：startup/client/server脚本0 errors/0 warnings，KubeJS扫描1550配方skipped0/modifications0；开发期`ServerEvents.recipes`探针已分两次实测：(1)精确定位`superbia:virtual_universe`（count=1）并remove，KubeJS扫描Found1550/skipped0后报告removed1/failed0；(2)`event.shaped('superbia:superbia_nugget',['S'],{S:'superbia:superbia_ingot'}).id('superbia:kubejs_probe_nugget')`以两个Superbia自定义注册物品新增有序配方，KubeJS报告Added1/removed0/modified0/failed0，目标RecipeManager随后Loaded1551 recipes且进入整合世界，ERROR/FATAL0。探针只在开发run目录、不打包、测后已移除。已验证KubeJS能删除本模组自定义序列化配方及用本模组物品新增原版类型配方；**替换材料/产物或修改自定义配方、机器/核心事件、专属插件与客户端联动未验证**，不能据此宣称全面兼容。

- 暗物质强化三叉戟（第44个物品）：目标`TridentItem`流程已适配为`InteractionResult`/boolean `releaseUsing`/`ServerLevel`，近战+26、投掷与激流×3、移除激流水中/雨中限制；配套`MixinThrownTridentDamage`按目标`projectile.arrow.ThrownTrident`重定向 `EnchantmentHelper.modifyDamage`，Mixin总数10。目标物品定义改用旧有`artificial_dark_matter_trident_flat`生成模型，旧自定义三叉戟渲染器/同步标记Mixin未迁；实际投掷、激流、浴雨限制与3倍伤害未受控实测。
- 暗物质强化重锤（第45个物品）：按目标重构适配——`hurtEnemy`改void并在super后结算记录的下落AoE、`ItemUseAnimation.SPEAR`/`InteractionResult`/按堆冷却、目标风弹新包与带`WeightedList`爆炸重载；保留+17近战、-3.4攻速、下落分段加成×2、主目标周围4格敌对生物原始伤害AoE、持主手摔落免疫、地面右键10tick蓄力触发双倍击退(2.44)风爆并进入20tick冷却。注册显式加入目标`WEAPON`组件使`ItemStack.hurtEnemy`承认武器命中；旧自定义即时风爆仅瞬时触发不进世界，未受控验证实际伤害、AoE、风爆击退/粒子/音效与摔落免疫。
- 暗物质强化弩与箭（第46物品 + 第3实体类型）：`DarkMatterCrossbowItem`无弹药装填，保留0.2/0.5进度音效、多重射击占位箭、3.15力度/1.0散布，`createProjectile`忽略占位始终生成`DarkMatterArrow`。目标弩改由`onUseTick`满蓄力装填，故将旧release装填移到进度≥1，`releaseUsing`改boolean，注册显式`enchantable(1)`。箭继承目标`projectile.arrow.AbstractArrow`，固定基础6.0、暴击随机、20tick插地寿命、紫粒子`VIOLET_CRIT`、自定义crossbow伤害绕过末影人/凋灵投射物豁免；适配ValueInput/Output、isInGround/hurtServer、KILLED_BY_ARROW。目标渲染器`ArrowRenderer<T,ArrowRenderState>`配紫黑贴图。新增`AbstractArrowAccessor`、铁砧与附魔台多重/穿透共存Mixin（总13）；首次实机暴露铁砧旧`createResult`注入0/1崩溃，已重定向目标`createResultInternal`并最终加载成功。未受控实际装填/射击/附魔/铁砧/末影人凋灵命中与渲染，不能仅凭注册宣称这些行为通过。
- 伤害来源基础层：`combat/ModDamageTypes`与`SwordDamageSource`已按目标Identifier、`RegistryAccess.lookupOrThrow`、`Registry.getOrThrow`适配并编译，提供bow/crossbow/superbia_sword/annihilation的ResourceKey与构造工厂；当前尚无已迁武器/炸弹调用这些新工厂（伤害数据文件此前已加载），不视为对应玩法已恢复。

## Layout

- `src/main/java/com/superbia/Superbia.java` — `@Mod` 主类 + mod bus / game bus 注册点
- `src/main/java/com/superbia/storage/core/` — 无 Minecraft 依赖的账本、规则、编解码与限额
- `src/main/java/com/superbia/ModDataComponents.java`、`ModAttachments.java`、`ModParticles.java` — 已迁入的 P3 首批注册
- `src/main/resources/assets/superbia/` — 从旧线逐字节迁入的客户端资源，另有目标装备资产 JSON/映射 PNG 和目标 `items/*.json` 定义；完整模型烘焙与图集实机加载无错，装备纹理外观及星光着色器视觉尚未验收
- `src/test/java/` — 当前 10 个纯 JVM 测试类；构建不通过不等于玩法通过
- `src/main/resources/META-INF/neoforge.mods.toml` — 26.x 形态（无 modLoader/loaderVersion，license 必填）
- `build.gradle` — moddev 2.0.147 + Java 25 toolchain，无映射配置块（官方 MDK 现状）
