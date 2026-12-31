# Changelog

All notable changes to Superbia are documented here.
Version 1.1.1 was the **first public release**.

## [3.1.2] - 2026-12-30

### Added

- **Flexible 9×9 recipe inputs:** both `superbia:pride_crafting_table` (shaped) and
  `superbia:pride_crafting_table_shapeless` now accept two optional maps for data-pack and KubeJS
  authors. `remainders` declares the stack returned after consuming an ingredient (shaped: keyed by
  pattern character; shapeless: keyed by 0-based ingredient index); inputs without an explicit entry
  automatically use vanilla's crafting remainder (for example milk buckets return empty buckets).
  Remainders are added to the player's inventory and drop at the player when the inventory is full.
  `durability_cost` declares how many durability points a matched tool loses instead of being
  consumed; the tool stays in its slot, other components are preserved, the final craft may damage it
  to 0 and break it, and Unbreaking does not reduce the cost. The two maps are mutually exclusive for
  the same ingredient, invalid keys/indices are rejected at recipe load, and all existing recipes
  without either field keep their previous consume-one behaviour. See the Chinese/English KubeJS and
  data-pack guides for shaped and shapeless examples.

- **Nether Star recipe added:** the Precision Matter Crafting Table now crafts one
  `minecraft:nether_star` from the 3×5 pattern `ARA / HHH / SSS / BSC / ADA` (A empty): three Wither
  Skeleton Skulls, four Soul Sand or Soul Soil (a direct two-item ingredient, no new tag), one Arrow
  of any kind (`#minecraft:arrows`), and the Artificial Bedrock Sword, Axe and Bow. The sword, axe
  and bow each lose 1 durability instead of being consumed; the skulls, base blocks and arrow are
  consumed normally.

- **Artificial Bedrock Chestplate + Elytra:** two shapeless 9×9 recipes (`superbia:pride_elytra`
  actions `install` / `remove`) merge a full-durability Elytra into an Artificial Bedrock Chestplate
  and take it out again. The chestplate result is copied from the actual input stack, so enchantments,
  custom names, damage and all other components survive installation and removal. An installed
  chestplate shows a gold "Elytra" / “鞘翅” line directly below its description and supports Elytra
  flight without consuming any durability. Removal returns a fresh unenchanted full-durability Elytra
  through the standard remainder path.

### Changed

- **Starfall Bow strengthened:** area damage radius is now 6 blocks. The directly hit primary target
  takes two additional instances of the same damage, while nearby enemies still take only the original
  area hit. Arrow damage uses `superbia:bow` in `#minecraft:bypasses_armor` (crossbow unchanged).
  The guides now also mention the chestplate's Elytra installation/removal and the bow's updated effects.

- **Recipe API consistency:** both 9×9 recipe types now override `getRemainingItems` to mirror
  their craft plan. External recipe consumers see explicit/automatic remainders and durability-damaged
  tools (or an empty slot when a tool breaks) instead of the vanilla default that ignored
  `remainders` and `durability_cost`.

- **Dark Matter Laboratory production time:** Artificial Dark Matter now takes **300 seconds**
  per unit by default instead of 1200 seconds (`dark_matter_lab.base_ticks`: 24000 → 6000 ticks).
  The config key still overrides the cycle length at runtime; the guide text and the GUI/JEI/terminal
  time displays now use the new default.

- **Unstable Starmatter Ingot recipe rebalanced:** the Precision Matter Crafting Table recipe for
  `superbia:unstable_superbia_ingot` (output ×1) is now a 5×9 shaped grid using 24 Artificial
  Bedrock, 8 Artificial Dark Matter, 4 Galaxy in a Jar and 3 Tiny Artificial Black Holes, with six
  empty slots (`A`): `BBBBBBBBB / BDGDADGDB / BAHAHAHAB / BDGDADGDB / BBBBBBBBB`. The old recipe used
  8 Tiny Artificial Black Holes and 13 Galaxy in a Jar and no Artificial Dark Matter.

- **Galaxy in a Jar recipe rebalanced:** the Precision Matter Crafting Table recipe for
  `superbia:galaxy_in_jar` (output ×1) is now the 9×9 grid using 14 Planks (`#minecraft:planks`),
  21 Glass Blocks (`#c:glass_blocks`), 16 Artificial Dark Matter, 4 Nether Stars
  (`#c:nether_stars`) and 1 Tiny Artificial Black Hole, with 25 empty slots (`A`):
  `AWWWWWWWA / AWWWWWWWA / AAGGAGGAA / AGDDDDDGA / AGDANNAGA / AGDDHDDGA / AGANNADGA / AGDDDDDGA / AGGGGGGGA`.
  The old recipe used 16 Artificial Dark Matter, 8 Nether Stars and 1 Tiny Artificial Black Hole.

- The mod icon was updated to the new artwork (`icon.png`).

### Fixed

- **Nether Pressure Cooker sample slot:** the menu's sample slot and shift-click routing still
  checked the old Ancient Memory Core item, so Ancient Debris could not be placed even though the
  block entity and recipes required it. Both now use `minecraft:ancient_debris`, restoring the
  intended sample-driven operation.

- **Nether Pressure Cooker progress at 64:** when production failed because the output slot was
  full (or lava was insufficient), progress stayed at 64 and the old `progress < 64` loop never
  attempted production again. Pending output is now retried every tick before consuming input,
  surplus pressure is preserved, input consumption pauses while blocked, and processing resumes
  when output space or lava becomes available.

- **Matter Compressor blocked output:** completed outputs that could not fit in a full output slot
  were previously stored as a nearly-full progress value and were never emitted again unless more
  input arrived. Pending outputs are now tracked explicitly, persisted, retried every server tick,
  and emitted automatically once the output slot has room; the progress bar shows full while they wait.

- **Origin Analyst slot limits:** the black-hole catalyst slot now accepts a full stack of 64 (and
  consumes one per core) instead of being limited to one by both the menu and block entity. The
  menu material slot now also honours the existing "same material until the current core finishes"
  lock, matching the block entity.

- **Pressure Cooker shell/port right-click:** opening the formed multiblock through one of its
  shell or port proxies returned `PASS` on the client while the server opened the menu. The client
  therefore fell through to the held item (for example a shield or bow), and that use state stayed
  frozen behind the open GUI. Both proxies now return client `SUCCESS` and server `CONSUME`; the
  core and every other machine GUI block already used a sided success result.

- **Storage terminal JEI lookup:** items in the storage grid are custom-rendered and are not menu
  slots, so JEI had no clickable ingredient under the mouse and R/U did nothing there. A JEI
  `IGuiContainerHandler` for the storage screen now exposes the hovered storage item together with
  its 16×16 screen area through the clickable-ingredient factory; player inventory slots keep
  vanilla JEI handling, and JEI remains an optional client-side integration.

- **Storage terminal return from JEI:** opening a JEI recipe page replaces the current screen, and
  `StorageTerminalScreen.removed()` was clearing the subscribed channel, bound-reader context and
  scroll position. Closing JEI therefore landed on the channel list. Session reset now happens only
  in `onClose()`; `removed()` keeps the channel state across JEI's temporary screen switch, so ESC
  returns to the previous item-storage page.

## [3.1.1] - 2026-12-29

### Changed

- Single blits of pre-baked 18×18 textures (`textures/gui/storage_well.png` /
  `storage_well_hovered.png`) instead of 21 `fill` calls per slot, panels and `SuperbiaButton`
  gradients use two `fillGradient` bands instead of per-pixel-row fills, the channel total count is
  cached and invalidated on snapshot chunks/deltas instead of rescanned every frame, and the channel
  header joins `owner / mode / stats` with plain spaces instead of middle dots (zh/en stats strings
  updated to match). Rendering result is visually equivalent; no storage data or gameplay changes.

- Removed unused private UI/effect constants from
  `DarkMatterShieldEffect`, `DriveArrayScreen`, `NukeClientEffects`, `BlackholeInterfaceScreen`,
  `StorageManageOverlay`, `StorageTerminalScreen` and `SuperbiaSetGuard`. Removed unreferenced legacy
  assets: the unused `nether_pressure_shell_{bottom,side,top}` block models, four
  `nether_pressure_core_large*` textures (+ side `.mcmeta`), old `bedrock_upgrade_smithing_template.png`,
  `superbia_sword_base.png`, unused masks `superbia_{full,sword,armor,layer_1,layer_2}_mask.png`,
  ten `textures/misc/cosmic/superbia_motif_*.png` images and the two unused
  `superbia_star_cells_plates_{1,2}.png` textures. Pruned `assets/minecraft/atlases/blocks.json` of the
  `misc/` directory and stale single entries while keeping the `mask/` directory used by item overlays.
  Kept `superbia_block_base.png` / `superbia_nugget_base.png` (generator inputs) and the humanoid armor
  layer textures still used at runtime. No functional bug was found in this audit; recurring dev-log
  tag errors came from third-party `thetitansneo` references, not Superbia.

## [3.1.0] - 2026-12-28

### Added

- **Origin Core** (`superbia:pride_origin_core`, "Origin Core" / “本源核心”): an EPIC, fire-resistant
  crafting material shown in the creative tab immediately after the nine Pride cores. Its tooltip
  description reads “它距离完美只差最后一步。” / "One final step from perfection." and it is added
  to the `superbia:immortal` item tag. Its 16×16 icon is a 32-frame, 2-tick seamless animation
  (vertical strip + `.png.mcmeta`) of a cold-steel chaotic mass: every frame has a distinct
  silhouette and flowing metal bands use a fixed seven-tone cold-steel palette.

- **Origin Core advancement** (`superbia:progress/origincore`): a goal advancement titled
  “本源核心” / "Origin Core" with the description “迈向完美” / "Toward perfection". Its icon is the
  Origin Core, it follows Virtual Universe (`superbia:progress/virtualuniverse`), and it unlocks
  through `minecraft:inventory_changed` when the player obtains `superbia:pride_origin_core`.

- Added a dedicated guide-book entry for the **Origin Core** under the materials category, directly
  above the Superbia Ingot entry. It lists `superbia:pride_origin_core` and its 9×9 shapeless
  recipe, with zh/en title and body (材料目录 order 8; Superbia Ingot moved to order 9).

- **Artificial Bedrock Horse Armor** (`superbia:artificial_bedrock_horse_armor`): forged in a smithing
  table from diamond horse armor, Artificial Bedrock and the Artificial Bedrock smithing template.
  It grants 20 armor, 6 armor toughness and 20% knockback resistance. Its icon and horse armor
  entity texture are recolored from the vanilla diamond-horse-armor art to the Artificial Bedrock
  grey palette; the gold/yellow saddle region maps to the three darkest Bedrock grey steps so it
  stays visually distinct from the lighter armor plates.

- **Artificial Bedrock Wolf Armor** (`superbia:artificial_bedrock_wolf_armor`): forged in a smithing
  table from vanilla wolf armor, Artificial Bedrock and the Artificial Bedrock smithing template.
  It keeps the vanilla wolf-armor attributes (ARMADILLO material, 11 body armor, 0 toughness,
  0 knockback resistance, 64 max durability for display) but is unbreakable, so durability is
  effectively infinite. Its icon and wolf entity texture are recolored from the vanilla wolf-armor
  art to the Artificial Bedrock grey palette. Tamed wolves accept it from the player's hand,
  render it with the custom texture, absorb damage with it and can have it removed with shears.

- The Artificial Bedrock smithing template tooltip and the Artificial Bedrock gear guide entry now
  include horse and wolf armor; both items use the shared Artificial Bedrock item description
  ("Durable, reliable." / “耐用，可靠。”).

- **Starflow Horse Armor** (`superbia:superbia_horse_armor`): red-named EPIC horse armor granting
  30 armor, 20 armor toughness and 100% knockback resistance. Like leather horse armor it is added
  to `minecraft:freeze_immune_wearables`, so a horse wearing it cannot freeze. Its icon and
  64×64 horse armor entity texture are recolored from vanilla diamond horse armor to the four
  colors of the Superbia ingot, with the saddle kept on the two darkest navy steps. A dedicated
  render layer draws the existing cosmic starfield shader over the worn armor geometry. Its GUI and
  held item icon is registered in the same `CosmicBakedModel` / `cosmic_shell` overlay table as the
  other Superbia items, using a full-silhouette white star mask.

- **Stellar Hunter Wolf Armor** (`superbia:superbia_wolf_armor`): red-named EPIC wolf armor granting
  30 armor, 20 armor toughness and infinite durability (a max durability of 592 is kept for
  display and durability readers, while UNBREAKABLE prevents any loss). Its icon and 64×32 entity texture are recolored
  from vanilla wolf armor to the same Superbia-ingot palette, with a dedicated cosmic starfield
  render layer over the wolf armor geometry. Its GUI and held item icon uses the same cosmic overlay
  registration and a full-silhouette star mask. Tamed wolves accept and render it through the extended
  custom wolf-armor recognition. Like Starflow Horse Armor it is added to
  `minecraft:freeze_immune_wearables`, so a wolf wearing it cannot freeze.

- Both Superbia animal armors cancel `LivingIncomingDamageEvent` for their wearer (any
  `LivingEntity` carrying either item in the BODY slot, including horses and wolves), so the
  wearer takes no damage from that event. The two Artificial Bedrock animal armors are unchanged
  by this guard. Like the Superbia chestplate, both also allow only BENEFICIAL status effects on
  their wearer: harmful and neutral effects are rejected at `LivingEntity.addEffect` entry and any
  active non-beneficial effects are removed on the server entity tick.

- Both Superbia animal armors are added to the `superbia:immortal` item tag (protected drops) and
  moved to the end of the Superbia creative tab, directly after the Superbia armor set.

- The 9×9 Precision Matter Crafting Table now supports **shapeless recipes** through the new
  `superbia:pride_crafting_table_shapeless` recipe type. Its JSON takes `ingredients` (1–81 item,
  tag or alternative ingredients) and `result`; positions and order do not matter. The grid must
  contain exactly one occupied slot per ingredient, extra occupied slots reject the recipe,
  overlapping tag candidates are matched one-to-one, and each occupied slot is consumed once per
  craft. Shaped recipes still take precedence when both match. JEI shows a separate shapeless
  category with recipe transfer, the guide book renders unordered ingredient grids, and the
  add-on API exposes `SuperbiaRecipes.prideCraftingTableShapelessType()`.

### Changed

- Rebalanced two Precision Matter Crafting Table recipes:

  - **Artificial Black Hole Drive** (`superbia:artificial_blackhole_drive`): new 7×5 pattern
    `BBBBB / BDPDB / BDCDB / BCHCB / BDCDB / BDDDB / BBBBB`, yielding one drive; `B` = Artificial
    Bedrock (20), `D` = Artificial Dark Matter (9), `H` = Tiny Artificial Black Hole (1),
    `C` = Redstone Core (4), `P` = Copper Core (1).
  - **Artificial Black Hole Reader** (`superbia:artificial_blackhole_reader`): new 5×5 pattern
    `BBBBB / BDHDB / BDCDB / BDDDB / BBBBB`, yielding one reader; `B` = Artificial Bedrock (16),
    `D` = Artificial Dark Matter (7), `H` = Tiny Artificial Black Hole (1), `C` = Redstone Core (1).
    The old Copper Core (`P`) ingredient was removed from the Reader recipe.

- Virtual Universe has been replaced by the Origin Core in the Superbia equipment recipes that
  used it: `superbia:superbia_helmet`, `superbia:superbia_chestplate` and `superbia:superbia_sword`
  now use `superbia:pride_origin_core` for their `U` ingredient. The Origin Core's own 9×9
  shapeless recipe dropped its Virtual Universe entry and now requires 12 ingredients (one each
  of Tiny Artificial Black Hole, Artificial Dark Matter, the nine Pride cores and Galaxy in a Jar).
  The Artificial Black Hole Drive Array recipe's former central Virtual Universe (`V`) cell is now
  Tiny Artificial Black Hole (`H`), merged into the existing `H` key. All recipes now load with no
  reference to Virtual Universe.

- The **Unstable Superbia Ingot** (`superbia:unstable_superbia_ingot`) 9×9 Precision Matter
  Crafting Table recipe is now the 5×9 shaped pattern
  `BBBBBBBBB / BHGHGHGHB / BGGGGGGGB / BHGHGHGHB / BBBBBBBBB`, where `B` = Artificial Bedrock,
  `H` = Tiny Artificial Black Hole and `G` = Galaxy in a Jar, yielding one Unstable Superbia Ingot.
  It consumes B×24, H×8 and G×13 (45 filled cells) and no longer uses any of the nine Pride cores
  or Artificial Dark Matter; the old core keys/pattern were removed completely. The guide-book text
  for the Unstable Superbia Ingot now describes Artificial Bedrock, Tiny Artificial Black Holes
  and Galaxy in a Jar instead of cores.

- The **Artificial Bedrock** recipe now uses **stone for the outermost 7×7 ring** (24 stone)
  instead of deepslate, while the inner ring around the 3×3 obsidian core remains deepslate (16)
  and obsidian (9) is unchanged. The KubeJS guide examples in both languages were updated to the
  same pattern (`S` = stone, `D` = deepslate, `X` = obsidian).

- The **Superbia Ingot** (`superbia:superbia_ingot`) 9×9 Precision Matter Crafting Table recipe is
  now the 5×9 shaped pattern `BBBBBBBBB / BCHCUCHCB / BHCHCHCHB / BCHCUCHCB / BBBBBBBBB`, where
  `B` = Artificial Bedrock, `C` = Origin Core, `H` = Tiny Artificial Black Hole and `U` = Unstable
  Superbia Ingot, yielding one Superbia Ingot. It consumes B×24, C×11, H×8 and U×2 (45 filled cells);
  the old 16 Unstable Ingots, 4 Tiny Artificial Black Holes and Virtual Universe layout is gone.

- Guide text corrections: the Artificial Dark Matter Mace line now notes that holding it in the
  main hand grants fall-damage immunity; the Unstable Superbia Ingot entry no longer talks about
  further processing and instead notes that its instability may have great potential in weapons of
  mass destruction; the Origin Core entry now says it is forged from various kinds of matter
  instead of listing every ingredient.

- JEI previews for 9×9 **shaped** Precision Matter Crafting Table recipes now **center** shapes
  that do not fill the whole 9×9 grid instead of pinning them to the top-left: the trimmed material
  footprint is centered (for example the new 5×5 Starflow Horse Armor / Stellar Hunter Wolf Armor
  recipes start at row 2, column 2). This display rule applies to shaped recipes only;
  **shapeless recipes still fill from the top-left** in row-major ingredient order. Matching and
  the 81-slot recipe-transfer mapping are unchanged.

### Fixed

- The terminal guide book's shapeless recipe card now shows **nine ingredients per row** before
  wrapping, matching the 9×9 Precision Matter Crafting Table layout, instead of using a compact
  square-ish grid (which wrapped the 13-ingredient Origin Core recipe after only four items). The
  Origin Core recipe is now nine items on the first row and four on the second. At normal panel
  width the arrow/result remain to the right; on very narrow panels they are placed below the grid
  so the result stays inside the panel. Both shaped and shapeless cards now call the **single
  `TerminalScreen.drawRecipeIngredient` renderer** with one shared **12 px cell pitch and 0.75
  render scale** (a 16 px icon renders at 12 px inside its 12 px cell); the one-off layout helper was
  removed, so the nine columns no longer overlap, look oversized or use a second drawing system.
  Shapeless matching and the JEI preview/transfer mapping are unchanged.

### Removed

- **Virtual Universe** (`superbia:virtual_universe`) has been removed completely: item registration,
  creative-tab entry, item model, animated texture/`.mcmeta`, its crafting recipe, item/description
  translations, the `virtual_world` guide-book entry (materials guide renumbered so Origin Core is
  order 7 and Superbia Ingot is order 8), and its membership in the `superbia:immortal` and
  `superbia:compressor_blacklist` tags. This is a **breaking removal**: existing saves that contain
  Virtual Universe stacks will lose/ignore them as an unknown item.

## [3.0.0] - 2026-12-24

### Removed

- **The research system has been removed entirely** (breaking change). The progression
  gate, the Origin Research Console block, all research data/UI, and every research-based
  lock are gone: machines now open directly, recipes are no longer hidden or gated, and
  items are visible from the start. Existing worlds keep any placed console blocks as
  unknown blocks; datapacks that reference removed ids need updating.

### Added

- Player-level **Fixed Mode** (`H` by default, rebindable): while enabled, Superbia tools and
  armour in the hotbar, offhand or armour slots lock to those slots automatically, including gear that
  enters later. Toggling shows a brief action-bar status message; no permanent slot/HUD badge is
  drawn. While enabled, item cooldowns on carried Superbia equipment are cleared. Death drops are
  allowed only through the scoped settlement of a committed death; the
  switch persists across death and `keepInventory`, and operators can force it off with
  `/superbia fixed off <targets>`. Explicit operator commands such as `/clear` remain usable.
- Added the Artificial Black Hole Drive Array and the Artificial Black Hole Drive for frequency-based massive item storage.
- Refined the Superbia Sword's attack behaviour and the Superbia armour's protection.
- **Armour surface starfield**: the full Superbia armour set now renders an animated
  starfield directly on its plates (shader-based, follows the camera), and the same
  starfield continues onto the first-person arms.
- Guide book: recipe cards for all five machines (the nether pressure cooker previously
  pointed to JEI instead of showing its recipe), and the equipment category is renamed
  "Tools & Equipment" since it also holds the tools.
- Added five new items: the Artificial Dark Matter Shield, Artificial Dark Matter Trident,
  Artificial Dark Matter Crossbow, Artificial Dark Matter Mace, and Unstable Starmatter Annihilation bomb.
- **Storage add-on API**: added the public `com.superbia.api.storage` package with
  `StorageApi` server-thread channel queries and logical insert/extract operations,
  `StorageInterfaceBinding` lookup for black hole interfaces, the optional client
  `StorageSearchApi` extension point, and read-only storage records.
- A rebindable key binding (default `B`) opens the Portable Black Hole Information Reader
  from the player's inventory, and its tooltip shows the current key in yellow. Added a guide
  entry for the Artificial Black Hole Storage System under Utility items and centered the
  terminal's Guide and Storage app icons and captions.
- Added `PortableReaderApi` so add-ons can supply a Portable Black Hole Information Reader
  held outside the main inventory; the hotkey, binding and unbinding flows use registered
  handles with the main inventory taking priority.

### Fixed

- Fixed Superbia boots fall immunity being gated behind the leggings: boots alone now cancel
  FALL damage. The guide text (zh/en) now lists fall damage immunity for the boots.
- Fixed the Superbia chestplate's flight controller revoking flight granted by other mods or
  items in survival mode (for example Re-Avaritia's chestplate). It now changes abilities only
  while its own flight grant is active and releases only that grant; landing, toggling off,
  removing the chestplate or spectating no longer clears unrelated flight providers.
- Fixed `StorageApi.insert` crediting an existing item type twice on a real insert.
  Simulation stays side-effect free and real calls now write exactly once; `insert`
  also rejects storage-drive items consistently with the storage rules.

### Changed

- Superbia chestplate effect protection is now a single-piece ability and accepts only
  BENEFICIAL effects: newly applied harmful and neutral effects are rejected at the source.
  The existing mixin approach still prevents them from ever entering the player, so no
  short-lived icons or particles are shown. A server player-tick fallback also removes
  harmful and neutral effects that were already active or arrived while the mixin was
  unavailable, while keeping the chestplate worn. The guide text was updated in both languages.
- Fixed English text overlaps across the UI: bomb launch coordinate labels now position their
  input fields dynamically and feedback text is fitted; machine/guide/JEI labels are shortened,
  widened or scaled to their available columns instead of colliding with neighbouring controls.
  Chinese and English language files remain key-for-key aligned.
- The Superbia helmet now grants a hidden infinite Night Vision effect and removes its own effect
  when the helmet is taken off, instead of periodically renewing a finite duration. This prevents
  brightness flicker when server ticks or network updates lag; player-visible external Night Vision
  is left alone when the helmet is not worn.
- Storage optimizations that preserve the existing wire format, save format and public API:
  interface extraction caches now refresh after drives are mounted or unmounted; terminal delta
  bursts rebuild the sorted view lazily on the next read and reuse cached plain item names;
  snapshot freezing and drive encoding sort primitive type-id arrays instead of boxed TreeMaps.
- Release cleanup: removed unused imports and dead helper methods, and refreshed README,
  store description, extension docs, and the Chinese/English KubeJS/data-pack guides for 3.0.0
  (the removed research system is no longer documented).
- Guide book recipe cards now center each crafting pattern's visible footprint inside the 9x9 display grid without changing recipe matching flexibility; the interface screen label is now "Interface Storage".
- Reduced the default Matter Compressor requirement for one Tiny Artificial Black Hole
  from 6,400 to 2,560 items; existing config files keep their saved value.
- Leggings now grant +100% movement speed while walking, sprinting and flying.

## [2.2.0] - 2026-12-12

### Added

- Item tags `superbia:immortal` and `superbia:harden`, both datapack-editable. Drops of tagged
  items are no longer destroyed by fire, lava, cacti or explosions; `immortal` drops also never
  despawn, while `harden` drops still disappear on the vanilla timer. Both are still removed by
  `/kill` and by falling into the void.
- Star overlay for items, rendered by a custom shader: the covered area follows a per-item mask of
  the texture's glowing region. Applies to the sword, pickaxe, axe, shovel, hoe, bow (including its
  three pulling models), ingot and nugget. The effect follows the camera, so the starfield shifts as
  the view turns.
- Redrawn textures for the nine pride cores, all animated.

### Changed

- The star veil worn by the full armour set is now more transparent, so the dark layer over the
  player reads lighter.
- The precision matter crafting table and its recipe type, menu, recipe viewer category and
  research id are now named `pride_crafting_table` throughout (`superbia:pride_forge` is gone).
  Existing worlds and datapacks that reference the old id need to be updated.
- Precision matter crafting table recipe: obsidian in the four corners and diamond blocks beside
  the centre (previously netherite ingots and a nether star).
- The bow no longer creates an explosion on impact. The in-game guide text was restored to match.

### Fixed

- Fixed possible fake-death cases for armoured players, including a respawn issue that could leave
  the player invisible to others.

## [2.1.5] - 2026-12-08

### Changed

- Tightened the internal reflective fallback used by combat handling: it no longer touches
  max/min/base-style health setters or methods declared by the base game.
- The bundled KubeJS example no longer removes a core recipe when copied as-is.

## [2.1.4] - 2026-12-06

### Added

- Datapack and KubeJS guide: docs/kubejs-datapack-guide.md (English) and
  docs/kubejs-datapack-guide.zh_cn.md (Chinese).

### Changed

- Research screen text layout refined: long objective lines wrap instead of shrinking, lists scroll
  by real row height, and the objective area is clipped so it cannot overlap the result strip.
- Localization cleanup: remaining hardcoded labels now use language keys, separators are
  translatable, and config comments are in English.

## [2.1.3] - 2026-12-06

### Added

- New players now receive a Personal Smart Terminal on their first join. Can be turned off with the
  starter.give_terminal config option.

### Fixed

- English guide text now wraps on word boundaries instead of splitting words.
- Long entry titles and station names scale down to fit their panel.
- English research tabs no longer overflow their buttons.

## [2.1.2] - 2026-12-06

### Changed

- Improved some internal wording.

## [2.1.1] - 2026-12-06

### Added

- Guide entry for the **Artificial Bedrock Smithing Template** (basic tier), including both its
  crafting recipe and its duplication recipe (pageable cards).

### Fixed

- Recipe cards now show the result stack size (e.g. the template duplication recipe shows x2).
- Crash on clients without JEI installed (carried over from 2.1.0 hotfix).

## [2.1.0] - 2026-12-06

### Added

- **Personal Smart Terminal (`superbia:pride_terminal`)**: a hand-held device that opens a phone-style
  UI; crafted shapeless from iron ingot + redstone + any glass pane + book.
- **Guide app**: four tiers matching the research levels. Entries are grouped (e.g. all nine cores in
  one entry), hidden until the matching research is completed, and show description text, item grids
  and recipes.
- Inline item icons in guide text (`{{item:superbia:xxx}}`).
- Recipe cards render vanilla 3x3, 9x9 forge patterns, smithing rows and multiblock structure
  diagrams; multi-recipe entries page with arrows, item grids page at 12 items.
- Guide search (top-right button): matches title, body, id and pinyin aliases; jumps straight to the
  entry and returns to the correct tier list.
- Entry list scrolling (auto-scrolling once a tier has more entries than fit).

### Changed

- Ultimate research node `superbia_tools` now requires 64 (was 640) deepslate / netherrack / end
  stone.
- The Dark Matter Laboratory only runs with a black hole inserted; the unused `fast_ticks` config
  option was removed.

### Fixed

- Crash on clients **without JEI** installed (NoClassDefFoundError: mezz/jei/...): the JEI
  refresh ticker is now guarded by a mod-presence check and fails silently.
- Guide entries unlocked by group now resolve correctly (previously compared the group name against
  research ids).
- Recipe paging arrows now respond to clicks (they used estimated coordinates before).
- Header title now follows the current page (list pages show the tier name again).

## [2.0.0] - 2026-12-05

### Added

- **Research system (研发系统)**: a full progression gate for the mod's content.
  - 13 research nodes across four tiers (basic / advanced / expert / ultimate), each with one or
    more stages. Nodes must be started manually and confirmed manually after all stages finish.
  - 16 objective types: kill, observe (entity), observe block, walk while equipped, deplete
    durability, break an item, collect, craft, use, place, break, hold (item or tag), hold all of a
    set, reach a dimension, reach a biome, reach a height.
  - Star-field research screen with per-tier pages, prerequisite connections, hidden nodes,
    scrolling objective lists and completion flavour text.
  - Completion sound: level-up for basic/advanced/expert, challenge-complete for ultimate.
  - Decorative obfuscated descriptions for the two ultimate combat nodes.

### Added

- **Origin Research Console (superbia:pride_research_console)**: directional terminal block that
  opens the research screen; recipe on the vanilla crafting table (any glass pane colour).
- Machine GUIs and 9x9 recipes are now gated by research groups; locked recipes show no output
  at all in the Pride Forge.
- JEI integration: locked recipes, machine categories and locked items are hidden until researched.

### Changed

- Artificial bedrock smithing template now uses the vanilla smithing-template tooltip and its
  duplication recipe moved to the Precision Matter Crafting Table (9x9).
- Dark Matter Laboratory now requires a Tiny Artificial Black Hole to operate (no more passive
  generation); production time unchanged.
- Origin Analyst recipe gating and the Nether Pressure Cooker output group added.

## [1.2.1] — 2026-12-02

### Added

- **Origin Research Console / 本源研究终端** (superbia:pride_research_console): a new
  directional functional block that faces the player when placed. Top face shows a glowing
  screen and keyboard, sides use a PC-case look, bottom is dark metal. Functionality is
  still under construction (marked in red in its tooltip).
- **Artificial Bedrock Smithing Template** now uses the vanilla smithing-template tooltip:
  upgrade name, applicable items and required ingredient, plus proper empty-slot icons in
  the smithing table.

### Changed

- The Origin Research Console sits in the second creative-tab slot, right next to the
  Precision Matter Crafting Table.

## [1.2.0] — 2026-12-01

### Added

- **Advancement tree** ("Superbia" tab) with 18 entries covering the whole progression:
  machines, cores, materials, gear and the endgame chain.
- **Custom advancement triggers** `superbia:cooker_formed`, `superbia:full_bedrock_set` and
  `superbia:full_superbia_set` (plus two reserved ids for future content), so gameplay
  events that vanilla cannot detect can still unlock progress.
- **Deterministic advancement ordering**: Minecraft 1.21 dropped `display.x/y`, and sibling
  order comes from an identity-hashed set — a small mixin sorts our own nodes so the tree
  no longer shuffles between launches.
- Advancement names and descriptions in Chinese and English.

### Fixed

- **Nether Pressure Cooker shell block name**: now "下界高压锅外壳" /
  "Nether Pressure Cooker Shell", so Jade/TOP no longer show a raw translation key.
- **Landing dust particles** on the multiblock shells no longer render as missing textures
  (the shell block now has a particle icon in its model).
- Cooker ambience particles switched to vanilla lava/smoke instead of bubble pop, which
  could appear textureless with some resource packs.

## [1.1.1] — 2026-11-30

### Fixed

- **Artificial Bedrock set damage cap:** the 5-damage cap now applies to *final*
  damage (after armour/enchantment reduction) instead of raw damage, so the set no
  longer trivialises ordinary hits by stacking the cap with armour.
- **Hurt animation:** full Superbia armour now suppresses the hurt animation for
  *every* viewer, not just for the wearer's own screen.
- **Bow draw animation:** the Artificial Bedrock Bow now has proper pulling models and
  textures (it previously reused the idle texture while drawn).
- **Block description key:** the Superbia Block tooltip no longer shows a raw
  translation key.
- **Creative tab order:** Superbia items come first, Artificial Bedrock afterwards;
  the smithing template sits directly before the Artificial Bedrock set; the unstable
  ingot is placed before the Superbia ingot.

### Added

- **Artificial Bedrock gear set** (helmet, chestplate, leggings, boots, sword,
  pickaxe, axe, shovel, hoe, bow) — diamond gear upgraded at a smithing table with the
  Bedrock Upgrade Smithing Template and Artificial Bedrock.
  - 3× diamond durability, 2× diamond attack damage
  - enchantability 20, mining speed 9.5, netherite-tier mining capability
  - bow deals 2× vanilla damage, still scaling with draw time
  - armour: 4/10/7/4 protection, toughness 3, +20% knockback resistance per piece
  - full set: 5-damage cap per hit and instant extinguishing after leaving fire/lava
  - any piece: piglins stay neutral; freeze immunity like leather armour
- **Decapitation** — the Artificial Bedrock Sword and Axe always drop the matching
  head (including player heads).
- **Bedrock Upgrade Smithing Template** with its crafting recipe and a vanilla-table
  duplication recipe.
- **Superbia Nugget / Superbia Block** (ingot's 1/9 and 9× forms) with matching
  recipes, animated textures and immortal dropped-item forms.
- **Superbia Block** — beacon base, end-stone hardness, blast resistance 3600,
  immune to the wither and the ender dragon.
- **Item descriptions** for every item, shown right under the item name, in Chinese
  and English.
- **Mod icon** and in-game logo.

### Changed

- Superbia armour descriptions are pinned directly under the item name.
- Tool tooltips use bright yellow for mode state and light purple for the hint line.
- The Superbia Block texture was rebuilt from the vanilla netherite block with proper
  contrast, and the smithing template uses a neutral grey base with a violet arrow.
- All Superbia and Artificial Bedrock set effects (including the star-veil render)
  apply to players only; other mobs get plain armour values.
- All mixins are registered with `require = 0` so an injection mismatch degrades a
  feature instead of crashing the game.
- Project wording now describes the mod as a **Utility / Miscellaneous** mod rather than a
  tech mod: it adds no world generation, dimensions or tech-tree progression.

### Notes

- Versions 0.1.0, 1.0.0 and 1.1.0 were internal builds and were never published.
