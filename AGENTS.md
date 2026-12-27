# SUPERBIA 26.1.2 项目工作准则（长期有效）

本文件是用户明确要求记录的硬性工作指令，优先级高于任何迁移便利性考虑。完整版见交接文档 `C:\SD\DSH\superbia-26-handoff.md` §216 与状态文档 `C:\SD\DSH\superbia-26-migration-status.md` §13。

## 目标
在 Minecraft 26.1.2（NeoForge 26.1.2.130）上，把 1.21.1 旧项目 `C:\SD\DSH\superbia` **尽量 1:1 复刻**——功能性、数值、文案、资源、外观观感都以旧项目为唯一金标准。**不做创新，只做复刻。**

## 硬性规则
1. **旧项目是唯一依据。** 旧 1.21.1 源码/资源（lang、模型、贴图、着色器、配方、数值表）能直接用的直接用；平台差异只改必须改的适配层（API 名、注册方式、管线基础设施），并逐项记录“旧值 → 新位置”的对应关系；不得在移植时顺手改参数或调“更好看”。
2. **不猜。** 对任何现象/原因的判断必须先有实测、反编译源码或参考实现依据；未验证的判断只能标注为“假设”。遇到多种可能时先做只读诊断（日志探针、逐帧截图、对照旧源码），不允许靠猜改代码。
3. **遇到麻烦点先提出来，不硬做。** 受 26.1.2 底层改造限制（无对应 API、数据驱动模型不兼容、渲染管线/图集限制等）时，立即停下向用户说明：现象、旧实现、目标版本差异、可选方案与代价、需要用户拍板的点。禁止为了“交付”而自创机制、过度修正或临时替代。
4. **编译通过 ≠ 完成；但非长任务不做图形客户端测试（用户 2026-12-27 决定）。** 不是长任务时，只需构建/单元测试/必要的服务端探针，**无需自动启动图形客户端**——由用户自己实机测试并把结果反馈回来；无法验证的部分必须明说未验证。长任务（大型实机验收、复杂 GUI/渲染改造等）再按需安排图形客户端验证。
5. **每轮记录。** 更新交接文档和状态文档；重大决定、遗留问题、被否决的方案写清楚。

## 当前状态（2026-12-28，第 72 轮后）
- 物品星空 `cosmic_shell.fsh` 已回到旧 1.21.1 基线：星场/星形/出星率 7/100/local 偏移 6.0 仅 GUI/半透明 `alpha=clamp(max(col)*1.6,0,1)*mask` 全部照旧线，只保留 26.1.2 必需的 `#version 330` + `SuperbiaParams` UBO 适配（见交接 §218）。此前 `6eb5bbf`（不透明 + 盔甲密度/boost）与 `2e32ec0`（局部旋转 + 不透明）方案**已被用户否决**，不要沿用其参数或思路。
- 基线实机已确认（launch-1065）：手持剑星场铺满整刃、底图棋盘明暗可见；创造/快捷栏图标底图色清晰、星点极细碎。**GUI 图标星点稀疏/细碎（旧参数 6.0 倍频=72 格/图标）与物品栏约 1.8 s 亮度周期（实测为底图 12 帧动画透过半透明覆层显现）尚未修改**——任何偏离旧参数的改法须先向用户说明并获确认。
- `update()` 每帧调用、`time` 每帧刷新（launch-1066 探针实测，探针已删）；不要再把“GUI 不重算”当原因。
- 第 66 轮已补齐终端图鉴的 12 条原版类型配方显示（定向同步增加 `RecipeType.CRAFTING`/`SMITHING`，`GuideRecipeClientCache` + `TerminalScreen` 锻造行/普通合成原料网格，launch-1069 实机逐项可见；专用服 35 探针全 PASS）。据此此前“唯一已知显示缺口”已关闭；剩余未验收项见交接 §209/§218 的验证边界与状态文档 §16。
- 第 67 轮：`superbia_*` 系列工具/盔甲（剑/镐/斧/锹/锄/四甲）的 `REPAIRABLE` 组件已移除（它们永不可破坏；此前 `.sword/.pickaxe…(ToolMaterial.NETHERITE)` 自动写入修复材料、四甲显式写 `SUPERBIA_INGOT`，JEI 铁砧分类据此列出修复配方）。`artificial_bedrock_*` 系列保留其应有的修复材料；`EquipmentRepairProbe` 已逐件断言（36 探针全 PASS），launch-1076 实测 JEI 剑的用途页不再有“铁砧”分类。
- 第 69 轮（用户客户端实测通过，一切正常）：`CosmicOverlayItemModel.bakeOverlayQuads` 不再手搓 0.25..15.75 内缩平面，改为逐句复刻目标 26.1.2 `ItemModelGenerator.bakeExtrudedSprite`（0..16 平面、z 7.5..8.5、SOUTH/NORTH 标准 UV、`bakeSideFaces` 侧面）以消除覆层相对底图的微小偏移；所有 15 件覆层物品（含弓 4 变体）共用该函数已一并修复（交接 §222）。
- 第 70 轮（项目自检，commits 18e573b / 808a536）：全部 36 个 dev-only `*RuntimeProbe.java` 已删除（专用服启动日志不再有 `[sync-probe] FAIL`）；保留 `DevFlags.DEBUG_TOOLS` 守卫的 dev 假实体与 `KillTestCommand`（与旧线 1:1、生产不生效）。清理 89 个未使用 import、14 个未使用 private 字段与 2 处过期注释。`README.md` / `CHANGELOG.md` 采用旧 1.21.1 项目的文件仅更新版本号（Minecraft 26.1.2、NeoForge 26.1.2.130、Java 25）；新增 `LICENSE`、`LICENSE-ASSETS`、`docs/extension-contract.md`、`docs/fixed-mode.md`、`docs/store-description.md`、英文目标版 `docs/kubejs-datapack-guide.md`。未发现产品 bug；clean build 28 suites / 138 tests 全过，jar `superbia-3.0.0.jar` 1,547,224 B（SHA-256 `4BD6C2BE...1E474D89`），0 个 Probe 类。交接 §223。
- 已实机验证通过、继续沿用的部分：物品覆层 z 顺序修复（`CosmicOverlayRenderer.flushBaseLayers` 刷四种物品 sheet 固定批次，对齐 Re-Avaritia 26.1.2 参考实现）；红名（`event/ItemNames.java`）；完整 55 条描述（`event/ItemDescriptions.java`）；语言键补齐；不可破坏提示隐藏；暗物质护盾 `DarkMatterShieldSpecialRenderer`。

- 第 71 轮（2026-12-28，仅注释清理）：清理 27 个 Java 文件中迁移中期遗留的“staged/unregistered/尚未迁移/后续批次”等失实注释，改为当前真实接线（存储三组注册与终端菜单已由 `Superbia` 接入 mod 事件总线、界面与网络已接线，JEI/图鉴/炸弹/客户端守护均已启用）。经 `git diff` 校验全部增删行均为注释，无代码、资源、API、行为或版本变更。`mc_gradle build --no-daemon` 实际重编译并执行测试成功：28 suites / 138 tests / 0 failures / 0 errors / 0 skipped；jar `superbia-3.0.0.jar` 1,547,216 字节，SHA-256 `ABD377AE098F15D4F8FC18BE8828AEBADA195571D249495FE5E22A0A2061BBA4`，1016 条目、0 个 Probe 类。未启动图形客户端；交接 §225、状态文档 §22。

- 第 72 轮（2026-12-28，R1 9×9 无序合成能力同步；commit `5bf0f82` 本地未推送）：按共享计划 §1.1 定稿契约从 1.21.1 正向移植 `PrideShapelessRecipe`（目标 `Recipe`/`ItemStackTemplate`/`StreamCodec`/`PlacementInfo`/`RecipeBookCategory` 适配）、`ShapelessMatching`、`ShapelessMatchingTest`（8 tests）、JEI `PrideShapelessCraftingCategory`；`ModRecipes` 注册 `superbia:pride_crafting_table_shapeless` 独立 type/serializer；`PrideCraftingTableBlockEntity.refreshResult()` 先 shaped 后 shapeless；定向同步增加 shapeless 类型，客户端缓存两类型；JEI 第二分类/催化剂/传输处理器；`TerminalScreen` 紧凑无序原料网格；`SuperbiaRecipes.prideCraftingTableShapelessType()`；中英 lang 与 CHANGELOG/extension-contract/KubeJS 指南同步（`[Unreleased]`，版本仍 3.0.0）。最终 clean build：**29 suites / 146 tests 全过**；jar `superbia-3.0.0.jar` **1,555,883 字节**，SHA-256 `2083EFBC05853BE184CD22575DA38569E37FB4FDD811960EDCE5F10367C43D6B`，1019 条目、0 个 Probe 类。隔离专用服探针 launch-1087 以 4 条临时探针配方经真实 BE 走完整取配方路径 **21/21 PASS**（shaped 优先、散落槽位/顺序无关、多余/错误/缺料拒绝、重复原料、标签成员/非成员）；探针与临时数据包已删除并重新 clean build。未启动图形客户端：JEI 真实页面/配方转移、图鉴紧凑网格视觉、客户端接收定向同步待用户实机确认。交接 §227、状态文档 §24；共享计划 R1 状态两线已实现，R2–R4 未开始。

## 版本与维护（用户 2026-12-27 拍板）
- 首发版本号 **3.0.0**，与 1.21.1 旧项目统一；`gradle.properties` 的 `mod_version=3.0.0` 是唯一来源（`build.gradle` 用 `project.mod_version`，jar 为 `superbia-3.0.0.jar`）。
- 后续维护**多版本同步**（1.21.1 线与 26.x 线同一版本号、同步更新），除非是高版本独占的物品——例如 1.21.1 没有的矛（spear）、挽具（harness）、鹦鹉螺铠（nautilus armor）之类，高版本独占内容不要求同步回 1.21.1。

## 工具与构建约定
- 构建只用 `mc_gradle`（`projectDir=C:\SD\DSH\superbia-26.1.2`，任务 `build --no-daemon`，发版/改元数据用 `clean build`）；启动只用 `mc_launch runClient`，停止用 `mc_launch_stop`。
- 测试分工：非长任务不启动图形客户端（用户自测并反馈）；需要验证服务端逻辑时用已授权的隔离专用服探针（`runServer` + `DevFlags.DEBUG_TOOLS` dev-only 探针）。
- 文档 UTF-8 无 BOM 追加；不要动用户自己的客户端窗口。
