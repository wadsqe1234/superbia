# Superbia Add-on Extension Contract

This document describes the small, read-only Java surface that add-ons may compile against.
It is the only package covered by the `API_VERSION` compatibility promise.

| Item | Value |
|---|---|
| Minecraft / loader | 1.21.1 / NeoForge 21.1.x |
| Superbia version | 3.0.0 |
| `SuperbiaApi.API_VERSION` | 1 |
| API package | `com.superbia.api` |

Everything outside `com.superbia.api` is an internal implementation detail and may change without notice.
The API never registers items, changes equipment behaviour, replaces gameplay logic or branches on another
mod's id. It only exposes identities and read-only data so add-ons can build their own integrations.

## Dependency

Publish the core to your local Maven repository once:

```text
gradlew publishToMavenLocal
```

The publication coordinates are `com.superbia:superbia:3.0.0`. An add-on compiles against it with:

```groovy
repositories {
    mavenLocal()
    mavenCentral()
}

dependencies {
    compileOnly "com.superbia:superbia:3.0.0"
}
```

`compileOnly` is enough to compile against the API. To load Superbia in an add-on's own development run,
supply the matching release jar or declare it as a development-only runtime dependency and make the
repositories of its optional development dependencies available.

## Contents

### `SuperbiaApi`

| Member | Meaning |
|---|---|
| `public static final int API_VERSION` | Current API version (`1`). Check it at add-on startup; log and disable features that need a newer version. |

### `SuperbiaItems`

`Supplier<Item>` constants for the 26 tools, equipment and utility items.
Accessors are lazy; call `.get()` at runtime only, never while registries are still being built.

- Superbia series: `SUPERBIA_SWORD`, `SUPERBIA_BOW`, `SUPERBIA_PICKAXE`, `SUPERBIA_AXE`, `SUPERBIA_SHOVEL`,
  `SUPERBIA_HOE`, `SUPERBIA_HELMET`, `SUPERBIA_CHESTPLATE`, `SUPERBIA_LEGGINGS`, `SUPERBIA_BOOTS`
- Artificial bedrock series: `ARTIFICIAL_BEDROCK_SWORD`, `ARTIFICIAL_BEDROCK_PICKAXE`, `ARTIFICIAL_BEDROCK_AXE`,
  `ARTIFICIAL_BEDROCK_SHOVEL`, `ARTIFICIAL_BEDROCK_HOE`, `ARTIFICIAL_BEDROCK_BOW`, `ARTIFICIAL_BEDROCK_HELMET`,
  `ARTIFICIAL_BEDROCK_CHESTPLATE`, `ARTIFICIAL_BEDROCK_LEGGINGS`, `ARTIFICIAL_BEDROCK_BOOTS`
- Artificial dark matter series: `ARTIFICIAL_DARK_MATTER_SHIELD`, `ARTIFICIAL_DARK_MATTER_TRIDENT`,
  `ARTIFICIAL_DARK_MATTER_CROSSBOW`, `ARTIFICIAL_DARK_MATTER_MACE`
- Utility: `ADVANCED_UNDYING_TOTEM`, `UNSTABLE_SUPERBIA_BOMB`

Example: `stack.is(SuperbiaItems.ARTIFICIAL_BEDROCK_HELMET.get())`.
The constants identify items only; they do not expose attributes, components, durability, recipes or behaviour.
`SuperbiaItems` is intended to cover every tool, armour piece, weapon and utility item of the mod: when a new
such item is added, a matching `Supplier<Item>` accessor is added in the same update and listed here. Adding
accessors is a backward-compatible API addition and does not increment `API_VERSION`. Materials, blocks and
recipe internals are not covered by this promise.

### `SuperbiaMachines`

| Member | Meaning |
|---|---|
| `record Conversion(Item material, Item core)` | One Origin Analyst conversion. |
| `static List<Conversion> originAnalystConversions()` | Immutable snapshot of all Origin Analyst conversions. |
| `static int compressorItemsPerOutput()` | Current configured item count per Tiny Artificial Black Hole. |
| `static int originAnalystItemsPerCore()` | Current configured material count per core. |

The two integer methods read the live configuration on every call, so add-ons that derive values (for example
EMC mappings) follow the player's config.

### `SuperbiaRecipes`

| Member | Meaning |
|---|---|
| `static RecipeType<?> prideCraftingTableType()` | The recipe type of the 9×9 Precision Matter Crafting Table. |

Recipes of that type can be read through vanilla `Recipe` methods such as `getIngredients()`,
`getResultItem(HolderLookup.Provider)` and `getType()`. The internal recipe class, pattern matching and
serialization are not part of the API.

### `GuideApi` and guide types

The stable data types are `com.superbia.api.GuideEntry` (record) and `com.superbia.api.GuideCategory` (enum).

`GuideEntry` fields: `id`, `category`, `order`, `icon`, `items`, `recipes`, `structure`, `aliases`, `machine`.
Its item/icon fields are `ResourceLocation`s; the displayed title and body come from the language keys
`guide.superbia.<id>.title` and `guide.superbia.<id>.text` in the add-on's own resource pack.

| Member | Meaning |
|---|---|
| `static boolean register(GuideEntry entry)` | Register an add-on entry. Call during mod initialization. Returns `false` for a duplicate id. |
| `static boolean unregister(String id)` | Remove an entry previously registered by the add-on. Returns whether it was found. |
| `static void mergeInto(Map<String, GuideEntry> entries)` | Internal core hook; add-ons must not call it. |

Lifecycle and precedence:

- Registered entries are stored by id under the core namespace (`superbia:<id>`).
- After every data-pack reload the core merges registered add-on entries into its server-side guide table,
  and the normal guide sync payload sends the combined table to clients. Add-ons do not need to listen to
  `OnDatapackSyncEvent` or modify `GuideData` themselves.
- Built-in entries win: an add-on entry whose id collides with a core entry is ignored and a warning is logged.
- `unregister` only removes entries that were registered through `GuideApi`. Registering or unregistering at
  runtime takes effect on the next guide sync or data-pack reload.

## Compatibility policy

- Adding new API members or new content accessors does not change `API_VERSION`.
- Removing or incompatibly changing an API member, type or documented behaviour increments `API_VERSION`.
- Outside `com.superbia.api`, only vanilla/NeoForge types appearing in API signatures are guaranteed by their
  own projects; no internal `com.superbia.*` class is a stable contract.

## Compatibility scope of the core

- Core gameplay does not branch on other mod ids. `com.superbia.compat.jei` is an optional client-side recipe
  viewer adapter only; JEI is never required to play.
- KubeJS appears only as a development/scripting dependency in the build. Core Java code does not reference
  KubeJS classes or require KubeJS at runtime.
- Data-pack and KubeJS customization (recipes, guide JSON, tags, loot tables, advancements, language) is
  documented separately in [kubejs-datapack-guide.md](kubejs-datapack-guide.md) / [kubejs-datapack-guide.zh_cn.md](kubejs-datapack-guide.zh_cn.md).
