# 商店提交资料包（CurseForge / Modrinth）

> 一个文件放齐两个平台需要的所有字段，复制粘贴即可。正文（描述）见 `docs/store-description.md`。

---

## 通用信息（两个平台共用）

| 字段 | 填什么 |
|---|---|
| Project name / 项目名 | `Superbia` |
| Slug | `superbia` |
| Summary / 简介 | `An expensive cosmic endgame utility mod: a 9×9 crafting table, five machines, nine right-click cores, an immortal armour set and an artificial-bedrock gear tier.` |
| 简介（中文版，可选） | `昂贵的宇宙终局实用模组：9×9 合成、五台机器、九种右键核心、不朽套装与人造基岩装备。` |
| Icon | `art/modicon/superbia_icon_512.png`（Modrinth）/ `superbia_icon_400.png`（CurseForge） |
| License | `MIT` |
| Source | `https://github.com/wadsqe1234/superbia` |
| Issues | `https://github.com/wadsqe1234/superbia/issues` |
| Release notes | `https://github.com/wadsqe1234/superbia/releases` |
| Game version | `1.21.1` |
| Mod loader | `NeoForge`（只选这一项） |
| Environment | **Client + Server 都需要** |
| Autor / 作者 | `wadsqe1234` |

### 版本 1.1.1 元数据

| 字段 | 值 |
|---|---|
| Version name | `1.1.1` |
| Version number | `1.1.1` |
| Release channel | `Release`（不要勾 Beta/Alpha） |
| File | `superbia-1.1.1.jar`（972,866 字节，sha256 `18b559cc…`） |
| Dependencies | **JEI → optional**（不要标 required） |
| Changelog | 见下方"更新日志" |

---

## CurseForge

| 字段 | 填什么 |
|---|---|
| Project type | **Mods** |
| Primary category | **Miscellaneous** |
| Secondary category | **Equipment**（可选，再加 `Utility & QoL` 也行） |
| Game version | `1.21.1` |
| Mod loader | `NeoForge` |
| License | `MIT`（选标准项） |
| Project avatar | `superbia_icon_400.png` |
| Description | 粘贴 `docs/store-description.md` 全文 |
| Relations | `JEI` → **Optional dependency** |
| Allow modpacks | ✅ 允许（默认即可） |
| Wiki / Source / Issues | 填 GitHub 对应链接 |

**注意**

- 首次上传会进入人工审核（通常 1~3 天），常见退回原因：简介里带外部广告链接、jar 内含其它模组、License 与仓库不一致（我们已一致）。
- 上传文件时 File type 选 **Release**。

---

## Modrinth

| 字段 | 填什么 |
|---|---|
| Project type | **Mod** |
| Slug | `superbia` |
| Title | `Superbia` |
| Summary | 用上面的 Summary（≤ 256 字符，已符合） |
| Body | 粘贴 `docs/store-description.md` 全文 |
| Categories | `Utility`、`Equipment`（可选 `Miscellaneous`） |
| Additional categories / tags | `Endgame`、`Food` 之类不要乱选；可留空 |
| Loaders | `NeoForge` |
| Game versions | `1.21.1` |
| Client side | **Required** |
| Server side | **Required** |
| License | `MIT` |
| Source / Issues / Wiki | GitHub 对应链接 |
| Icon | `superbia_icon_512.png` |

**版本上传**

| 字段 | 值 |
|---|---|
| Name | `Superbia 1.1.1` |
| Version number | `1.1.1` |
| Channel | `Release` |
| Loaders | `NeoForge` |
| Game versions | `1.21.1` |
| Dependencies | `JEI` → **Optional** |
| Changelog | 见下方"更新日志" |
| File | `superbia-1.1.1.jar` |

**注意**

- Modrinth 支持 Markdown 但**不支持 HTML**；`docs/store-description.md` 里没有 HTML，安全。
- 表格在 Modrinth 上偶有渲染差异；如果表格显示异常，把 `## What's inside` 那段换成下面的"无表格版"。

---

## 无表格版内容列表（备用）

```markdown
## What's inside

- **Pride Forge** — a large-grid (9×9) crafting table that gates almost every recipe.
- **Matter Compressor** — turns bulk materials into dark matter.
- **Dark Matter Lab** — refines dark matter further.
- **Origin Analyst** — converts materials into the nine cores.
- **Nether Pressure Cooker** — a 3×3×3 multiblock that cooks nether materials with lava.
- **Nine cores** — right-click curios: lightning, universal tools, wealth, treasure, villagers, smelting, inspiration, enchanting and memory.
- **Superbia set** — sword, pickaxe, axe, shovel, hoe, bow and full armour. Extremely expensive, extremely strong, immortal as dropped items.
- **Artificial Bedrock set** — diamond gear upgraded at a smithing table: 3× durability, 2× damage, decapitation on sword and axe.
- **Micro black hole** — a thrown item that briefly bends everything nearby.
- **Superbia ingot, nugget and block** — animated textures and a storage chain.
```

---

## 更新日志（1.1.1，粘贴到两个平台的 changelog 字段）

```markdown
First public release.

Added:
- Artificial Bedrock gear set (helmet, chestplate, leggings, boots, sword, pickaxe, axe, shovel, hoe, bow): 3× diamond durability, 2× damage, enchantability 20, mining speed 9.5, netherite-tier mining capability.
- Bow deals 2× vanilla damage, still scaling with draw time.
- Armour: 4/10/7/4 protection, toughness 3, +20% knockback resistance per piece.
- Full set: 5-damage cap per hit and instant extinguishing after leaving fire/lava.
- Any piece: piglins stay neutral, freeze immunity like leather armour.
- Decapitation on the Artificial Bedrock Sword and Axe, including player heads.
- Bedrock Upgrade Smithing Template with its Forge recipe and a vanilla-table duplication recipe.
- Superbia Nugget and Superbia Block with recipes and animated textures.
- Superbia Block: beacon base, end-stone hardness, blast resistance 3600, immune to wither and ender dragon.
- Item descriptions for every item, in Chinese and English.
- Mod icon and in-game logo.

Fixed:
- Damage cap now applies to final damage instead of raw damage.
- Hurt animation suppressed for every viewer of a full Superbia armour wearer.
- Artificial Bedrock Bow pulling models and textures.
- Superbia Block tooltip no longer shows a raw translation key.
- Creative tab ordering (Superbia first, Artificial Bedrock afterwards).

Requires NeoForge 21.1.x, Minecraft 1.21.1, Java 21. Client and server.
```

---

## 截图清单（建议 6 张，16:9 或 4:3）

| # | 画面 | 用途 |
|---|---|---|
| 1 | 创造模式物品页总览（能同时看到傲慢与人造基岩系列） | 首图，最能说明体量 |
| 2 | 精密物质工作台 GUI + 一个 9×9 配方（例如锻造模板） | 展示核心玩法 |
| 3 | 傲慢套装 tooltip（红名 + 描述 + 属性） | 展示风格与文案 |
| 4 | 下界高压锅结构成形（3×3×3 岩浆方块结构） | 展示多方块 |
| 5 | 人造基岩系列装备栏 + 锻造模板 | 展示新内容 |
| 6 | JEI 分类页（任意一个机器配方） | 展示 JEI 支持 |

截图建议：`F1` 隐藏 HUD、`F3` 关闭调试、用 `/time set noon` + `/weather clear` 保证光照。

---

## 提交后要补的链接

| 位置 | 填什么 |
|---|---|
| GitHub → Website | 你的 Modrinth 项目页（主）或 CurseForge 项目页 |
| README 顶部徽章（可选） | Modrinth / CurseForge 下载徽章 |
| 两个平台的描述里 | 互相链接（"Also on Modrinth / CurseForge"） |
