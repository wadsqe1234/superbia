# Changelog

All notable changes to Superbia are documented here.
Version 1.1.1 was the **first public release**.

## [3.1.2] - 2026-12-30

### Added

- **9×9 recipe remainders and durability costs:** both `superbia:pride_crafting_table` (shaped)
  and `superbia:pride_crafting_table_shapeless` now accept two optional maps. `remainders` maps a
  shaped `key` character or a 0-based shapeless ingredient index (as a JSON string) to an explicit
  non-empty item stack returned after that slot consumes one ingredient; omitted consumed
  ingredients use the target's own crafting remainder (for example a milk bucket returns an empty
  bucket). Remainders go to the player's inventory and drop at the player when it is full; they
  never return to the table grid. `durability_cost` maps the same keys/indices to a positive
  integer: the matched item is not consumed, stays in its slot, gains that much damage (ignoring
  Unbreaking), and breaks when damage reaches its maximum (including using its last durability
  point). Only damageable items with durability remaining match, so unbreakable items do not.
  A key/index cannot appear in both maps; invalid keys/indices, non-canonical shapeless indices,
  empty remainders and non-positive costs are rejected while loading. Recipes that omit both fields
  behave exactly as before. The server builds and executes a per-slot crafting plan for normal and
  shift-click pickup, validating full player-inventory capacity before a shift-click craft; both JEI
  categories show durability-cost and explicit-remainder tooltips.

- **Nether Star recipe added:** the Pride Crafting Table now crafts one `minecraft:nether_star`
  from the 3×5 pattern `ARA / HHH / SSS / BSC / ADA` (A empty): three Wither Skeleton Skulls,
  four Soul Sand or Soul Soil (a direct two-item ingredient, no new tag), one arrow of any kind
  (`#minecraft:arrows`), and the Artificial Bedrock Sword, Axe and Bow. The sword, axe and bow each
  lose 1 durability instead of being consumed; the skulls, base blocks and arrow are consumed
  normally.

- **Artificial Bedrock Chestplate + Elytra:** two shapeless 9×9 recipes (`superbia:pride_elytra`
  actions `install` / `remove`) merge a full-durability Elytra into an Artificial Bedrock Chestplate
  and take it out again. The chestplate result is copied from the actual input stack, so
  enchantments, custom names, damage and all other components survive installation and removal.
  Target 26.1.2's native `DataComponents.GLIDER` component is added/removed as the merged marker;
  an installed chestplate shows a gold "Elytra" / “鞘翅” line directly below its description,
  supports gliding, and a compatibility mixin keeps gliding from consuming its durability. Removal
  returns a fresh unenchanted full-durability Elytra through the standard remainder path.

### Changed

- **Recipe API consistency:** both 9×9 recipe types now override `getRemainingItems` to mirror
  their craft plan, and `PrideCraftingPlan.remainingItems` exposes the same explicit/automatic
  remainders and durability-damaged tools (or an empty slot when a tool breaks) to external recipe
  consumers.

- **Starfall Bow strengthened:** the area damage radius increased from 4 to 6 blocks. After the
  initial hit, the directly hit primary target takes two additional instances of the same damage;
  nearby enemies still take only the original area hit. Damage from this bow's arrows now uses the
  `superbia:bow` damage type added to `#minecraft:bypasses_armor` (the crossbow type is unchanged).
  The guides now state that the Artificial Bedrock Chestplate can have an Elytra installed or
  removed and use the shortened bow description (arrows bypass armor, nearby hostile creatures
  take the same damage, and the primary target takes two additional hits).

- **Dark Matter Laboratory production time:** Artificial Dark Matter now takes **300 seconds**
  per unit by default instead of 1200 seconds (`dark_matter_lab.base_ticks`: 24000 → 6000 ticks).
  The config key still overrides the cycle length at runtime; the guide text and the GUI/JEI/terminal
  time displays use the new default. An existing `config/superbia-common.toml` that still has
  `base_ticks = 24000` overrides the new default — change it to `6000` (or delete the entry and
  restart) for the new timing.

- **Unstable Starmatter Ingot recipe rebalanced (second pass):** the Pride Crafting Table recipe
  for `superbia:unstable_superbia_ingot` (output ×1) is now a 5×9 shaped grid using 24 Artificial
  Bedrock, 8 Artificial Dark Matter, **4** Galaxy in a Jar and 3 Tiny Artificial Black Holes, with
  **six** empty slots (`A`, one in each of the second and fourth rows plus four in the middle row):
  `BBBBBBBBB / BDGDADGDB / BAHAHAHAB / BDGDADGDB / BBBBBBBBB` — actual JSON rows
  `BBBBBBBBB`, `BDGD DGDB`, `B H H H B`, `BDGD DGDB`, `BBBBBBBBB` (the first 3.1.2 pass used 6
  Galaxy in a Jar and 4 empty slots; the old 3.1.1 recipe used 8 Tiny Artificial Black Holes and
  13 Galaxy in a Jar and no Artificial Dark Matter).

- **Galaxy in a Jar recipe rebalanced:** the Pride Crafting Table recipe for
  `superbia:galaxy_in_jar` (output ×1) is now the 9×9 grid using 14 Planks (`#minecraft:planks`),
  21 Glass Blocks (`#c:glass_blocks`), 16 Artificial Dark Matter, **4** Nether Stars
  (`#c:nether_stars` tag, replacing the old literal `minecraft:nether_star` item) and 1 Tiny
  Artificial Black Hole, with 25 empty slots (`A`):
  `AWWWWWWWA / AWWWWWWWA / AAGGAGGAA / AGDDDDDGA / AGDANNAGA / AGDDHDDGA / AGANNADGA / AGDDDDDGA / AGGGGGGGA`.
  The old recipe used 16 Artificial Dark Matter, 8 Nether Stars and 1 Tiny Artificial Black Hole
  under the old keys `X`/`S`/`O`; the new keys are `W`/`G`/`N`/`D`/`H` (`A` is never a key).

### Fixed

- **Nether Pressure Cooker sample slot:** the menu's sample slot and shift-click routing, the
  block entity's sample check and insertion validation, and JEI's sample display previously still
  referenced the old Ancient Memory Core item, so Ancient Debris could not be placed and the
  machine never recognized a sample. All now consistently use `minecraft:ancient_debris`, restoring
  sample-driven pressure and output (sample slot still holds one item and is not consumed; fuel and
  output rules are unchanged).

- **Nether Pressure Cooker progress at 64:** when production failed because the output slot was
  full (or lava was insufficient), progress stayed at 64 and the old `progress < 64` loop never
  attempted production again. Pending output is now retried every tick before consuming input
  (even with an empty input slot), surplus pressure (64..67) is preserved, input consumption
  pauses while blocked, and processing resumes automatically when output space or lava becomes
  available. The GUI clamps the displayed pressure to 0..64.

- **Matter Compressor blocked output:** completed outputs that could not fit in a full output slot
  were previously stored as a nearly-full progress value and were never emitted again unless more
  input arrived. Pending outputs are now tracked explicitly, persisted, retried every server tick,
  and emitted automatically once the output slot has room; the progress bar shows full while they
  wait and the internal remainder is preserved.

- **Origin Analyst slot limits:** the black-hole catalyst slot now accepts a full stack of 64 (and
  consumes one per core) instead of being limited to one by both the menu and block entity. The
  menu material slot now also honours the existing "same material until the current core finishes"
  lock, matching the block entity; shift-click routes black holes to the catalyst slot first.

- **Pressure Cooker shell/port right-click:** opening the formed multiblock through one of its
  shell or port proxies returned `PASS` on the client while the server opened the menu. The client
  therefore fell through to the held item (for example a shield or bow), and that use state stayed
  frozen behind the open GUI. Both proxies now return client `SUCCESS` and server `CONSUME`; the
  core and every other machine GUI block already consume GUI-open clicks on both sides.

- **Storage terminal JEI lookup:** items in the storage grid are custom-rendered and are not menu
  slots, so JEI had no clickable ingredient under the mouse and R/U did nothing there. A JEI GUI
  container handler for the storage screen now exposes the hovered storage item together with its
  absolute 16×16 screen area through the clickable-ingredient factory; player inventory slots keep
  vanilla JEI handling, and JEI remains an optional client-side integration.

- **Storage terminal return from JEI:** opening a JEI recipe page replaces the current screen, and
  `StorageTerminalScreen.removed()` was clearing the subscribed channel, bound-reader context and
  scroll position. Closing JEI therefore landed on the channel list. Session reset now happens only
  in `onClose()`; `removed()` keeps the channel state across JEI's temporary screen switch, so ESC
  returns to the previous item-storage page.

## [3.1.1] - 2026-12-30

### Added

- **26.1.2-exclusive Artificial Bedrock gear (first batch)**:
  - **Artificial Bedrock Nautilus Armor** (`superbia:artificial_bedrock_nautilus_armor`): forged
    from diamond nautilus armor with the Artificial Bedrock Upgrade smithing template and
    Artificial Bedrock. It grants 20 armor, 6 armor toughness and 20% knockback resistance, and
    uses a recolored diamond nautilus armor texture on the artificial bedrock grey ramp.
  - **Artificial Bedrock Harness** (`superbia:artificial_bedrock_harness`): forged from any of the
    16 vanilla harness colors with the same template and Artificial Bedrock. It grants 20 armor
    and 6 armor toughness, keeps vanilla harness behavior, uses a recolored harness texture, and
    cannot be dyed (the vanilla dye recipes only accept the 16 vanilla harnesses).
  - **Artificial Bedrock Spear** (`superbia:artificial_bedrock_spear`): forged from a diamond
    spear with the same template and Artificial Bedrock. It deals 10 attack damage with 0.87
    attack speed and has the series' 4683 durability and 20 enchantability; its GUI and in-hand
    models use recolored diamond spear textures on the artificial bedrock grey ramp.
  - All three join the Artificial Bedrock Gear guide entry and its smithing recipe list; the
    spear joins `minecraft:spears`, the harness joins `minecraft:harnesses`, and all three join
    the compressor blacklist and harden tags. `SuperbiaItems` adds the three read-only accessors
    (31 → 34), with the extension contract updated.
- **26.1.2-exclusive Superbia gear (second batch)**: three new Superbia-series items — no crafting
  recipes yet (to be supplied by the author in a later batch):
  - **Abyssal Elegy Nautilus Armor** (`superbia:superbia_nautilus_armor`): BODY equipment with
    30 armor, 20 armor toughness and 100% knockback resistance. Equippable through vanilla
    `nautilusArmor` behavior with its own `superbia_nautilus` equipment asset; wears the same
    Superbia armor-series palette as the existing Superbia animal armors, with a 0.35-opacity
    starfield overlay layer on nautilus and zombie nautilus renderers.
  - **Galaxy Roamer Harness** (`superbia:superbia_harness`): BODY equipment with 30 armor and
    20 armor toughness. Vanilla harness behavior (allowed entities, shearing, interaction
    equipping) with its own `superbia_harness` equipment asset, undyeable; starfield overlay
    layer on adult and baby happy ghasts.
  - **Dimensional Rift Spear** (`superbia:superbia_spear`): 5 attack damage, 0.87 attack speed,
    unbreakable with the label hidden, no repair/enchantability; its right-click charge
    currently matches the vanilla netherite spear (to be tuned later). GUI and in-hand models
    follow the Superbia tool palette, and the spearhead pixels carry a starfield overlay in the
    same way as the Superbia sword blade.
  - Both animal armors keep the existing Superbia animal-armor abilities (wearer immune to
    damage and freezing, beneficial-only status effects, tick cleanup). All three join the
    `immortal` and `compressor_blacklist` tags; the spear joins `anti_disarm` and
    `minecraft:spears`, the armors join `freeze_immune_wearables`, and the harness joins
    `minecraft:harnesses`. The Superbia Tools and Superbia Gear guide entries list the new items
    (without recipes); names are red, descriptions and both languages updated (457 keys each).
    `SuperbiaItems` adds three read-only accessors (34 → 37), with the extension contract updated.
    The final blue/cold-steel textures and masks were delivered by the art session (see Changed).
- **Pride Crafting Table recipes for the three 26.1.2-exclusive Superbia items** (output ×1 each,
  listed in the Superbia Tools / Superbia Gear guide recipe lists):
  - **Dimensional Rift Spear** (`superbia:superbia_spear`, 9×9): key `B` = Artificial Bedrock,
    `S` = Superbia Ingot, `U` = Unstable Superbia Ingot, `C` = Pride Origin Core; pattern
    `    SSSSS` / `    SUUCS` / `     SUUS` / `     BSUS` / `    B  SS` / `   B     ` /
    `  B      ` / ` B       ` / `B        ` (13 S, 5 U, 1 C, 6 B).
  - **Abyssal Elegy Nautilus Armor** (`superbia:superbia_nautilus_armor`, 3×4): key
    `B` = Artificial Bedrock Nautilus Armor, `S` = Superbia Ingot, `G` = Galaxy in a Jar; pattern
    ` GGS` / ` SBS` / `SSS ` (6 S, 2 G, 1 B).
  - **Galaxy Roamer Harness** (`superbia:superbia_harness`, 3×5): key
    `B` = Artificial Bedrock Harness, `S` = Superbia Ingot, `G` = Galaxy in a Jar; pattern
    ` SSS ` / `SGBGS` / `  S  ` (6 S, 2 G, 1 B).

### Changed

- **Mod icon**: replaced `src/main/resources/icon.png` with the author-provided
  `SuperbiaNewIcon.png` (1030×1017 RGB PNG, 152,361 bytes, SHA-256
  `63A9718C6E59D8A653B15A73F72523618A41FF268A767D32BCA0064AA578A0DD`);
  `META-INF/neoforge.mods.toml` already declares `iconFile="icon.png"`.
- **Final 3.1.1 self-check and release cleanup**: removed 26 unreferenced internal helpers and the
  five imports their removal left unused — `PrideCompressorBlockEntity.feed/asContainer`,
  `NukeConstants.ticket/chunkTicket/ChunkTicketKey`, `NukeTicketLedger.hasOwner/ownedChunkCount/mainRefCount/chunkRefCount`,
  `ModDamageTypes.isSuperbiaSword`, `ArtificialBedrockSet.isPiece`, `ItemDescriptions.hasDescription/addDescription`,
  `StorageSyncService.activeSubscriptionCount/subscriptionIdOf/onContentCleared`,
  `StorageClient.openStorageTerminalRequest`, `StorageClientState.derivedTypeCount`,
  `SuperbiaStorageData.putDrive/removeChannel/driveSlots`, `TypeTable.rawEntries`,
  `StorageCodecs.writeUuid/readUuid/writeItemStack/readItemStack`. No behavior change (only
  unreferenced members removed). Unused-import, private-member and unreferenced-asset scans are
  clean; all remaining models, textures, item definitions, blockstates, equipment assets,
  particles, sounds and atlas sources resolve. No product bug or log error was found in the final
  dedicated-server run. This entry marks the 26.1.2 **3.1.1 release as final**.
- **Dimensional Rift Spear now shares the Pride Sword's full kill capability.** Non-guarded
  targets from both left-click stab and right-click charge (and the `hurtEnemy` backup) already
  route through `SpearCombat.strike` → `SwordKills.kill` → `ForceKill.kill`, so the new final
  entity-removal fallback, the real 3-tick retry queue and the `getHealth() <= 0` guard apply to
  spear kills exactly as they do to sword kills. In addition, `VetoOverride.onAttackHighest` now
  recognises a main-hand Dimensional Rift Spear: when a melee target is a full-set Superbia armor
  wearer the spear's fixed 5 damage is settled at the attack-event layer (the sword keeps its
  fixed 10); without this the LOWEST-priority armor guard cancelled `Player.attack` before the
  spear's STAB damage event could run. Same-tick dedupe, deficit ledger, breach window and combat
  lock are the shared ones in `SuperbiaSetGuard.applySpearHit`.
- **Armor guard lifecycle watchdog (detached-player recovery, synced from 1.21.1).**
  `GuardDetachWatchdog` runs on `ServerTickEvent.Post` (LOWEST) over the global online player
  list and only checks connected, guarded, non-death-committed players that are not changing
  dimension. A player is flagged when `isRemoved()` carries `KILLED`/`DISCARDED` or when
  `player.level().getEntity(uuid) != player` (in 26.1.2 the `LevelEntityGetter` UUID lookup only
  consults the visible index); three consecutive ticks are required. Recovery invokes the vanilla
  `Entity#unsetRemoved` through an invoker mixin, stops if the visible lookup still contains the
  player, clears the entity manager's `knownUuids` entry and re-adds the player through
  `addNewEntityWithoutEvent` + `onAddedToLevel` when the entity is gone from both indexes, then
  re-syncs the client with a standard teleport. If the player is still present in section storage
  but missing from the visible lookup, or recovery fails, the known UUID is cleared and the
  player is disconnected safely; recovery is budgeted at 3 attempts per 100-tick window.
  The section-storage probe uses the typed `getEntitiesOfClass(Entity.class, bbox, e -> e == player)`
  query: `Level#getEntities(except, bb, selector)` excludes `except`, so passing the player there
  would always return empty and make the partial-state branch unreachable (the 1.21.1 reference
  has that defect; corrected here as agreed with the author). `EntityRemovalMixin` now shares
  one `superbia$shouldBlock` check and also guards `remove`/`discard` at HEAD (all `require = 0`,
  still only `KILLED`/`DISCARDED` for online guarded non-committed players). Three vanilla
  accessor/invoker mixins are registered: `EntityAccessors`, `ServerLevelAccessors`,
  `PersistentEntitySectionManagerAccessor`. Only vanilla structures are used; no third-party
  mod identifiers appear in production code.
- **Pride Sword final-removal fallback + real 3-tick retry delay (synced from 1.21.1).**
  When the whole `ForceKill` pipeline and its retry chain (initial attempt + 8 retries) are
  exhausted for a target, `ForceKill.finalRemoval` removes it as a last resort — only for
  non-player `LivingEntity`; every `Player` is excluded and keeps the previous give-up behaviour.
  It first calls the virtual `remove(RemovalReason.KILLED)` (so target-mod cleanup overrides can
  run) and falls back to the final `setRemoved(RemovalReason.KILLED)` if the entity is still
  present; the `FINAL_ATTEMPTED` weak set prevents repeated hard removals and `ForceKillState`
  tracking is cleaned. The accepted cost is that this path fires no `die()`/`LivingDeathEvent`,
  drops, experience, statistics or death animation. Retries no longer use
  `server.schedule(new TickTask(now + 3, ...))`; they are queued with an explicit due server tick
  (`PENDING_RETRIES` / `PendingRetry`) and drained from `ServerTickEvent.Post`, so a full retry
  chain now really spans ticks and a target whose custom health syncs to vanilla health on its
  own tick is not misjudged as immune. `finalRemoval` also skips targets whose own
  `getHealth() <= 0.0F` (the kill is already in effect; let their normal death flow finish).
  `ForceKill` clears the queue and `FINAL_ATTEMPTED` on `ServerStoppedEvent`.
- **Version 3.1.1**: the 26.1.2 release version now matches the 1.21.1 side's 3.1.1 — `gradle.properties` `mod_version=3.1.1`, README publication coordinates, `docs/extension-contract.md` and the jar name `superbia-3.1.1.jar`.
- **Dimensional Rift Spear guide line**: the old introduction (attack speed / infinite durability / starfield / right-click charge matching the netherite spear) is fully replaced by “维度裂隙之矛：戳刺和冲锋皆拥有极高的杀伤力，可以直接斩杀大多数生物。” / “Dimensional Rift Spear: both its stab and charge have devastating killing power and can directly slay most creatures.” The Artificial Bedrock Gear guide's animal-armor paragraph stays condensed to “所有人造基岩动物铠甲都拥有较高的防护属性和无限的耐久度。” / “All Artificial Bedrock animal armors have high protection and infinite durability.”
- **Creative tab order**: the Artificial Bedrock Spear now sits immediately after the Artificial Bedrock Sword and the Artificial Bedrock Bow immediately after the spear (sword → spear → bow → pickaxe → axe → shovel → hoe → armor).
- The **Dimensional Rift Spear** right-click charge was tuned and made permanent:
  `damageMultiplier` increased from 1.2 to **2.0** and `delay` shortened from 0.4 s to
  **0.25 s** (8 → 5 ticks). The `KineticWeapon` component is now built explicitly after
  `.spear(...)`: `contactCooldownTicks` stays 10, `forwardMovement` stays 0.38, the speed /
  relative-speed thresholds stay 9.0 (dismount), 5.1 (knockback) and 4.6 (damage), and the
  sounds stay `SPEAR_USE` / `SPEAR_HIT`, but **all three condition windows (dismount,
  knockback, damage) are now 72,000 ticks** — the vanilla `KINETIC_WEAPON` "infinite" use
  duration — so the charge never expires while right-click is held and only ends on release.
  The full-set Superbia Armor flat damage (5 for the spear, 10 for the sword), the vanilla
  `MINIMUM_ATTACK_CHARGE` 1.0 left-click gate and the sword-style instant kill are unchanged.
- **Black Hole storage terminal frame-time fix**:
  - `AstralUi.drawWell` no longer emits 21 `graphics.fill` calls per slot: the 18×18 well
    gradient is baked into `textures/gui/storage_well.png` and `storage_well_hovered.png`
    and drawn with a single `blit` per slot (up to 240 storage cells + 36 inventory slots →
    ~5,800 GUI fill elements per frame become 276 blits).
  - `AstralUi.paintPanel` uses two `fillGradient` bands instead of one `fill` per pixel row
    (up to 340 → 2 elements), and `SuperbiaButton` uses two `fillGradient` bands instead of a
    per-row fill loop (~16 → 2 elements per button).
  - `StorageClientState.derivedTotalCount()` is cached and invalidated only on snapshot chunks,
    deltas and resets instead of rescanning every stored type on every frame.
  - The storage channel header no longer joins its fields with middle dots (`·`): the owner,
    access mode and stats (zh/en `gui.superbia.storage.channel.stats`) are separated by plain
    spaces only.
- The **Superbia-exclusive gear second batch** received its final art pass: the nautilus armor
  and harness use the approved blue + cold-steel palette (no gold), the harness cloth adds the
  Superbia ingot blues, and the harness starfield overlay now binds a goggle-only mask
  (`superbia_harness_goggles_mask.png`, 316 opaque texels of the 128×128 UV map) at the same
  0.35 opacity so stars appear only on the goggles instead of the whole Happy Ghast harness.
  The Dimensional Rift Spear icons are now 12-frame animated strips (frametime 3, interpolate
  false) reusing the Superbia sword blade palette with the sword-style white pulse on the
  blade pixels; its spearhead masks were narrowed to the 48-pixel blade + star-gem region.
- The **Dimensional Rift Spear** now has sword-grade kill power on both attack modes:
  - Left-click stab (`PiercingWeapon.attack` / server STAB action) and right-click charge
    (`KineticWeapon.damageEntities`), both flowing through `stabAttack`, are arbitrated by the
    new `SpearAttackHandler` on `LivingIncomingDamageEvent` (HIGHEST, `receiveCanceled`):
    ordinary damage is canceled and `SpearCombat.strike` settles the hit. Every target other
    than a guarded full Superbia armor wearer is force-killed through the sword's
    `SwordKills.kill` path (same source, death message and kill guarantee); a player wearing the
    full Superbia set (or within its grace window) takes only a flat **5** damage through the
    shared deficit/breach/engage ledger — the sword stays at 10. `SuperbiaSpearItem.hurtEnemy`
    is the backup hook for other player-sourced `hurtEnemy` paths, and a same-tick guard settles
    each hit once.
  - The vanilla spear gate is untouched: `MINIMUM_ATTACK_CHARGE` stays 1.0 from `.spear(...)`
    and the attack speed stays 0.87, so a left-click stab is only attempted once the attack
    cooldown is ready (client tolerance 0 / server tolerance 5 via vanilla
    `cannotAttackWithItem`). `PIERCING_WEAPON`, `WEAPON` and `ATTACK_RANGE` still equal the
    netherite spear; `KINETIC_WEAPON` uses the tuned permanent-charge profile above.
  - The sword's cipher + rainbow "attack damage" tooltip line is now shared with the spear
    (`SwordTooltip` accepts `superbia_spear` as well, same red name, obfuscated bold cipher and
    two-phase rainbow hue).
- The **Artificial Bedrock Spear** no longer has a dedicated description in the Artificial
  Bedrock Gear guide text: its sentence was removed from both languages (the general paragraph
  above already covers it). The Superbia Tools guide now describes the Dimensional Rift Spear,
  and the Superbia Gear guide lists the two new Superbia animal armors.
- The **Artificial Bedrock Spear** right-click charge was tuned: `damageMultiplier` increased
  from 1.2 to 1.4 and `delay` shortened from 0.4 s to 0.35 s (8 → 7 ticks). All other charge
  parameters (`attackDuration` 1.15, dismount/knockback/damage windows and thresholds) remain
  identical to the vanilla netherite spear. The final 26-exclusive textures were installed:
  the harness uses oxblood leather saddle/straps, mottled bedrock-grey stone panels, bedrock
  hardware and icy goggle glass; the spear uses all eight bedrock grey steps with a dark shaft
  and bright faceted head; the nautilus armor stays on the eight-step bedrock grey ramp.
- The **Artificial Black Hole Drive** and **Artificial Black Hole Reader** recipes were rebalanced:
  - Drive (`superbia:artificial_blackhole_drive`): 7×5 shaped pattern
    `BBBBB / BDPDB / BDCDB / BCHCB / BDCDB / BDDDB / BBBBB`, using `B` = Artificial Bedrock (20),
    `D` = Artificial Dark Matter (9), `H` = Tiny Artificial Black Hole (1), `C` = Redstone Pride
    Core (4) and `P` = Copper Pride Core (1), yielding one drive.
  - Reader (`superbia:artificial_blackhole_reader`): 5×5 shaped pattern
    `BBBBB / BDHDB / BDCDB / BDDDB / BBBBB`, using `B` = Artificial Bedrock (16),
    `D` = Artificial Dark Matter (7), `H` = Tiny Artificial Black Hole (1) and `C` = Redstone
    Pride Core (1), yielding one reader. The old `P` = Copper Pride Core key was removed and the
    `D` = Artificial Dark Matter key was added.
  - Both recipes keep the Pride Crafting Table type, result counts and the existing 9×9 centered
    JEI/terminal preview behavior.
- Virtual Universe has been replaced by the Origin Core in the Superbia equipment recipes that
  used it: `superbia:superbia_helmet`, `superbia:superbia_chestplate` and `superbia:superbia_sword`
  now use `superbia:pride_origin_core` for their `U` ingredient. The Origin Core's own 9×9
  shapeless recipe dropped its Virtual Universe entry and now requires 12 ingredients (one each
  of Tiny Artificial Black Hole, Artificial Dark Matter, the nine Pride cores and Galaxy in a Jar).
  The Artificial Black Hole Drive Array recipe's former central Virtual Universe (`V`) cell is now
  Tiny Artificial Black Hole (`H`), merged into the existing `H` key. All recipes now load with no
  reference to Virtual Universe.

### Removed

- **Virtual Universe** (`superbia:virtual_universe`) has been removed completely: item registration,
  creative-tab entry, item model/definition, animated texture/`.mcmeta`, its crafting recipe,
  item/description translations, the `virtual_world` guide-book entry (materials guide renumbered
  so Origin Core is order 7 and Superbia Ingot is order 8), and its membership in the
  `superbia:immortal` and `superbia:compressor_blacklist` tags. This is a **breaking removal**:
  existing saves that contain Virtual Universe stacks will lose/ignore them as an unknown item.
- The **Virtual Universe advancement** (`superbia:progress/virtualuniverse`) has been removed
  because its item no longer exists. `superbia:progress/origincore` and
  `superbia:progress/unstableingot` were reparented to `superbia:progress/galaxyinjar` in both
  advancement JSON and the advancement display order; `stableingot` remains under `origincore`.

## [3.1.0] - 2026-12-28

### Added

- **Origin Core** (`superbia:pride_origin_core`, "Origin Core" / “本源核心”): an EPIC, fire-resistant
  crafting material shown in the creative tab after the nine Pride cores, with the material order
  Galaxy in a Jar → Unstable Superbia Ingot → Origin Core → Superbia Ingot.
  Its tooltip description reads “它距离完美只差最后一步。” / "One final step from perfection."; it
  uses the 26.1.2 red-name registry (`ItemNames`) and is added to `superbia:immortal` and
  `superbia:compressor_blacklist` (immortal items stay out of `harden`). Its 16×16 icon is a
  32-frame, 2-tick seamless animation (vertical strip + `.png.mcmeta`) of a stable, round
  cold-steel pearl whose gloss flashes toward white (10-tone cold-steel pearl palette, unchanged
  silhouette across all frames). A dedicated `origin_celestial` shader overlays the inner
  120-pixel pearl disc, with a white alpha mask that leaves the steel rim visible: six differently
  coloured stars (red giant, emerald, blue-white, cyan, purple and gold), five small
  ice-blue/white star points and two black holes (a larger amber-gold accretion disc at upper
  right and a smaller violet-cyan one at lower left, each with an event horizon, rotating striped
  disc and photon ring). All time terms are integer multiples of `2π/6.4s` for a seamless
  6.4-second loop; world, hand and item-frame views rotate the far and near layers at different
  speeds and add parallax from camera yaw/pitch, while the GUI keeps a fixed orientation and only
  plays the time animation.
- Added the 9×9 **shapeless** Precision Matter Crafting Table recipe for the Origin Core
  (`superbia:pride_crafting_table_shapeless`, 12 ingredients, one each): Tiny Artificial Black Hole,
  Artificial Dark Matter, the nine Pride cores in creative-tab order (copper, iron, gold, diamond,
  emerald, netherite, coal, redstone, lapis) and Galaxy in a Jar.
- **Origin Core advancement** (`superbia:progress/origincore`): a goal advancement titled
  “本源核心” / "Origin Core" with the description “迈向完美” / "Toward perfection". Its icon is the
  Origin Core, it follows Galaxy in a Jar, and it unlocks through `minecraft:inventory_changed`
  when the player obtains `superbia:pride_origin_core`.
- Added a dedicated guide-book entry for the **Origin Core** under materials, directly above the
  Superbia Ingot entry, listing the item and its shapeless recipe (materials order 7; Superbia
  Ingot moved to order 8).
- **Artificial Bedrock Horse Armor** (`superbia:artificial_bedrock_horse_armor`): forged in a smithing
  table from diamond horse armor, Artificial Bedrock and the Artificial Bedrock smithing template.
  It grants 20 armor, 6 armor toughness and 20% knockback resistance. Its v2 icon and 64×64 horse
  armor equipment texture keep the vanilla silhouette and repaint the armor plates in a mottled
  multi-step Artificial Bedrock grey ramp, with a warm dark oxblood leather saddle, straps and
  undercoat for contrast.
- **Artificial Bedrock Wolf Armor** (`superbia:artificial_bedrock_wolf_armor`): forged in a smithing
  table from vanilla wolf armor, Artificial Bedrock and the Artificial Bedrock smithing template.
  It keeps the vanilla wolf-armor attributes (11 body armor, 0 toughness, 0 knockback resistance,
  64 max durability for display) but is unbreakable, so durability is effectively infinite. Its v2
  icon and 64×32 wolf equipment texture keep the vanilla silhouette and repaint the armor plates
  in mottled multi-step Artificial Bedrock greys with a dark oxblood leather undercoat, straps and
  claw pads. Tamed wolves accept it from the player's hand, render it with the custom texture,
  absorb damage with it and can have it removed with shears.
- The Artificial Bedrock smithing template tooltip and the Artificial Bedrock gear guide entry now
  include horse and wolf armor; both items use the shared Artificial Bedrock item description
  ("Durable, reliable." / “耐用，可靠。”).
- **Starflow Horse Armor** (`superbia:superbia_horse_armor`): red-named EPIC horse armor granting
  30 armor, 20 armor toughness and 100% knockback resistance. Like leather horse armor it is added
  to `minecraft:freeze_immune_wearables`, so a horse wearing it cannot freeze. Its v2 icon and 64×64
  horse armor equipment texture keep the vanilla silhouette and use the Superbia player-armor
  series palette (ink navy, slate blue and cyan glow highlights) for the plates, with a gold
  saddle, bronze harness and gold accents. A dedicated render layer draws the existing cosmic
  starfield shader over the worn armor geometry at 0.35 opacity so the base texture stays clearly
  readable. Its GUI and held item icon is registered in the same cosmic overlay mechanism as the
  other Superbia items, using a full-silhouette white star mask.
- **Stellar Hunter Wolf Armor** (`superbia:superbia_wolf_armor`): red-named EPIC wolf armor granting
  30 armor, 20 armor toughness and infinite durability (a max durability of 592 is kept for display
  and durability readers, while UNBREAKABLE prevents any loss). Its v2 icon and 64×32 wolf equipment
  texture keep the vanilla silhouette and use the same ink navy/slate/cyan-glow armor plates with a
  bronze undercoat and gold claw-tip accents, plus a dedicated cosmic starfield render layer over
  the wolf armor geometry at 0.35 opacity. Its GUI and held item icon uses the same cosmic overlay
  registration and a full-silhouette star mask. Tamed wolves accept and render it through the
  generic animal-equipment pipeline. Like Starflow Horse Armor it is added to
  `minecraft:freeze_immune_wearables`, so a wolf wearing it cannot freeze.
- Both Superbia animal armors cancel `LivingIncomingDamageEvent` for their wearer (any
  `LivingEntity` carrying either item in the BODY slot, including horses and wolves), so the
  wearer takes no damage from that event. The two Artificial Bedrock animal armors are unchanged
  by this guard. Like the Superbia chestplate, both also allow only BENEFICIAL status effects on
  their wearer: harmful and neutral effects are rejected at effect-application time and any active
  non-beneficial effects are removed on the server entity tick.
- Both Superbia animal armors are added to the `superbia:immortal` item tag (protected drops) and
  placed at the end of the Superbia creative tab, directly after the Superbia armor set. All four
  new animal armors are blacklisted from the matter compressor; the two Artificial Bedrock ones also
  join `superbia:harden`.
- Added the two 9×9 Precision Matter Crafting Table recipes:
  - Starflow Horse Armor: `G   G / GTDTG / GTBTG / GTDTG / G   G`, where `B` = Artificial Bedrock
    Horse Armor, `T` = Superbia ingot, `D` = Artificial Dark Matter, `G` = Galaxy in a Jar.
  - Stellar Hunter Wolf Armor: `G    / GT  G / GTBTG / GT TG / G   G`, where `B` = Artificial
    Bedrock Wolf Armor and `T` / `G` are the same as above. The supplied key listed `D`, but the
    supplied grid contains no `D` cell, so this recipe intentionally uses no Artificial Dark Matter.
  - The Superbia gear guide entry now lists both animal armors, their recipes and abilities.
- The 9×9 Precision Matter Crafting Table now supports **shapeless recipes** through the new
  `superbia:pride_crafting_table_shapeless` recipe type. Its JSON takes `ingredients` (1–81 item,
  tag or alternative ingredients) and `result`; positions and order do not matter. The grid must
  contain exactly one occupied slot per ingredient, extra occupied slots reject the recipe,
  overlapping tag candidates are matched one-to-one, and each occupied slot is consumed once per
  craft. Shaped recipes still take precedence when both match. JEI shows a separate shapeless
  category with recipe transfer, the guide book renders unordered ingredient grids, and the
  add-on API exposes `SuperbiaRecipes.prideCraftingTableShapelessType()`.
### Changed

- The starfield overlay on **Starflow Horse Armor** and **Stellar Hunter Wolf Armor** is softened
  to 0.35 opacity so the v2 mount textures remain clearly readable; the player armor starfield
  (`cosmicArmor`) and all item overlays remain at full 1.0 opacity.
- The Artificial Bedrock smithing template now follows the 26.1.2 vanilla naming: its item name is
  **人造基岩升级** / "Artificial Bedrock Upgrade" (instead of the generic 锻造模板 / "Smithing
  Template"), and its “applies to” line is shortened to **钻石装备** / "Diamond equipment" like the
  vanilla netherite upgrade template. The base-slot hint still mentions diamond horse armor and wolf
  armor.
- The **Unstable Superbia Ingot** recipe is now the 5×9 shaped pattern
  `BBBBBBBBB / BHGHGHGHB / BGGGGGGGB / BHGHGHGHB / BBBBBBBBB`, where `B` = Artificial Bedrock,
  `H` = Tiny Artificial Black Hole and `G` = Galaxy in a Jar (B×24, H×8, G×13), yielding one
  Unstable Superbia Ingot. All nine Pride cores and Artificial Dark Matter were removed from it.
- The **Artificial Bedrock** recipe now uses stone for the outermost 7×7 ring (24 stone), while the
  inner deepslate ring (16) and the 3×3 obsidian core (9) are unchanged.
- The **Superbia Ingot** recipe is now the 5×9 shaped pattern
  `BBBBBBBBB / BCHCUCHCB / BHCHCHCHB / BCHCUCHCB / BBBBBBBBB`, where `B` = Artificial Bedrock,
  `C` = Origin Core, `H` = Tiny Artificial Black Hole and `U` = Unstable Superbia Ingot (B×24,
  C×11, H×8, U×2), yielding one Superbia Ingot.
- Guide text corrections: the Unstable Superbia Ingot entry now describes Artificial Bedrock, Tiny
  Artificial Black Holes and Galaxy in a Jar and notes its instability may have great potential in
  weapons of mass destruction; the Artificial Dark Matter Mace line now notes that holding it in
  the main hand grants fall-damage immunity; the Origin Core entry describes it as forged from
  various kinds of matter instead of listing every ingredient.
- The **Superbia Ingot** advancement (`superbia:progress/stableingot`) now has the Origin Core
  advancement as its parent; the advancement display ordering places Origin Core between Galaxy
  in a Jar and the unstable-ingot branch (after Virtual Universe's removal, both Origin Core and
  the unstable-ingot branch are reparented to Galaxy in a Jar).
- JEI previews for 9×9 **shaped** Precision Matter Crafting Table recipes now **center** shapes
  that do not fill the whole 9×9 grid instead of pinning them to the top-left: the trimmed material
  footprint is centered (for example the new 5×5 Starflow Horse Armor / Stellar Hunter Wolf Armor
  recipes start at row 2, column 2). This display rule applies to shaped recipes only;
  **shapeless recipes still fill from the top-left** in row-major ingredient order. Matching and
  the 81-slot recipe-transfer mapping are unchanged.

### Fixed

- The terminal guide book's shapeless recipe card now shows nine ingredients per row before
  wrapping, matching the 9×9 Precision Matter Crafting Table layout instead of the earlier compact
  square grid. Shaped and shapeless cards share the single 26-native ingredient renderer with the
  same 12 px cell pitch and 0.75 render scale; narrow panels place the arrow and result below the
  grid so the result stays inside the panel.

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
