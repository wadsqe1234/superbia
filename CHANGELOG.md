# Changelog

All notable changes to Superbia are documented here.
Version 1.1.1 is the **first public release**.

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
