# Superbia

[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![Assets: CC BY 4.0](https://img.shields.io/badge/assets-CC%20BY%204.0-lightgrey.svg)](LICENSE-ASSETS)
[![Minecraft 26.1.2](https://img.shields.io/badge/minecraft-26.1.2-62b47a.svg)](#requirements--运行环境)
[![NeoForge 26.1.2.x](https://img.shields.io/badge/neoforge-26.1.2.x-orange.svg)](#requirements--运行环境)
[![Latest release](https://img.shields.io/github/v/release/wadsqe1234/superbia)](https://github.com/wadsqe1234/superbia/releases)

**Cosmic endgame utility for Minecraft 26.1.2 (NeoForge).**

A small, self-contained endgame mod about a hubristic mind that tries to imitate the
fundamentals of Creation — expensive machines, nine right-click "core" curios, and a
large-grid crafting table.

Category: **Utility / Miscellaneous**. The mod adds no world generation, no new
dimension and no tech-tree progression on its own — it is an optional late-game
toolbox you can drop into almost any pack.

> 一个关于"狂妄者模仿造物主"的游戏末期**实用 / 杂项**模组：精密的机器、九种核心、
> 大网格精密合成。
> 本模组不添加世界生成、维度或独立的科技树，属于可选的游戏末期辅助内容。

---

## Requirements / 运行环境

|            |                                                     |
| ---------- | --------------------------------------------------- |
| Minecraft  | **26.1.2**                                          |
| Mod loader | **NeoForge 26.1.2.x** (built against 26.1.2.130)    |
| Java       | 25                                                  |
| Optional   | JEI — recipe preview only; the mod works without it |

**Client and server are both required** (this is not a client-only mod).

## Installation / 安装

1. Install **NeoForge 26.1.2.x** for Minecraft 26.1.2 (see <https://neoforged.net/>).
2. Drop `superbia-<version>.jar` into the `mods/` folder.
3. (Optional) Add JEI to the same folder if you want recipe lookups.
4. Launch the game.

Multiplayer: install the jar on **both** the server and every client.

## What's inside / 内容简介

| Content                                       | Notes                                                                                                        |
| --------------------------------------------- | ------------------------------------------------------------------------------------------------------------ |
| **Precision Matter Crafting Table / 精密物质工作台** | A large-grid (9×9) crafting table used for almost everything                                                 |
| **Matter Compressor / 物质凝聚器**                 | Turns bulk materials into tiny artificial black holes                                                                         |
| **Dark Matter Laboratory / 暗物质实验室**                  | Produces artificial dark matter                                                                                        |
| **Origin Analyst / 本源解析器**                    | Converts materials into the nine "cores"                                                                     |
| **Nether Pressure Cooker / 下界高压锅**            | A 3×3×3 multiblock that cooks nether materials with lava                                                     |
| **Nine cores / 九种核心**                         | Right-click curios: lightning, tools, wealth, treasure, villagers, smelting, inspiration, enchanting, memory |
| **Superbia set / 傲慢系列装备**                     | Sword, tools, bow, full armour — extremely expensive, extremely strong                                       |
| **Artificial Bedrock set / 人造基岩系列装备**         | Upgraded diamond gear: 3× durability, high damage, no gimmicks                                               |
| **Micro black hole / 微型人造黑洞**                 | Thrown item that briefly bends everything nearby                                                             |
| **Artificial Black Hole storage / 人造黑洞存储系统** | Channel-based bulk item storage with drives, arrays, readers, a container interface and cross-dimension access |
| **Annihilation bomb / 湮灭弹** | Launched destructive weapon with selectable coordinates, warning effects and configurable block destruction |

Everything is balanced around a long, deliberately absurd resource chain — you are
meant to automate it, not hand-craft it.

## Compatibility & add-ons / 兼容与附属

- **Compatibility scope:** core gameplay does not branch on other mod ids. JEI is an optional client-side recipe-viewer adapter (`com.superbia.compat.jei`), never required to play. KubeJS appears only as a development/scripting dependency in the build; core Java code does not reference KubeJS classes or require KubeJS at runtime.
- **Data packs / KubeJS:** recipes, guide entries, tags, loot tables, advancements and language can be modified as described in [docs/kubejs-datapack-guide.md](docs/kubejs-datapack-guide.md) (中文：[docs/kubejs-datapack-guide.zh_cn.md](docs/kubejs-datapack-guide.zh_cn.md)).
- **Java add-on API:** `com.superbia.api` exposes tool/equipment identities, machine data, the Pride Crafting Table recipe type, guide registration and external portable-reader sources; `com.superbia.api.storage` adds optional client search providers and permission-checked server-side channel operations. See [docs/extension-contract.md](docs/extension-contract.md). Run `gradlew publishToMavenLocal` to publish `com.superbia:superbia:3.1.1` for add-on builds.
- **Fixed Mode:** opt-in slot locking and cooldown protection for Superbia equipment. See [docs/fixed-mode.md](docs/fixed-mode.md) for behaviour and protection boundaries.

## Credits / 致谢

* **Author / 作者:** [wadsqe1234](https://github.com/wadsqe1234)

* Inspired by the design philosophy of classic endgame progression mods.
* Vanilla textures © Mojang Studios / Microsoft; modified textures are used under the
  terms that allow mods to work with the game's assets.

## License / 许可

* **Source code:** MIT — see [LICENSE](LICENSE).
* **Art & assets (original work):** CC BY 4.0 — attribution required, commercial reuse
  permitted. Assets derived from vanilla Minecraft textures remain under Mojang's terms
  and are not covered by the CC BY grant — see [LICENSE-ASSETS](LICENSE-ASSETS).

## Issues / 反馈

Please report crashes or balance problems on the project's issue tracker with:

* the full `latest.log` / `crash-report`,
* your NeoForge version and mod list,
* what you were doing when it happened.
