# Superbia Add-on Extension Contract

This document describes the small Java surface that add-ons may compile against. It combines
identity/read-only accessors with opt-in client search hooks and a server-thread storage facade
that performs permission-checked logical account operations.
The `com.superbia.api` packages are the only surface covered by the `API_VERSION` compatibility promise.

| Item | Value |
|---|---|
| Minecraft / loader | 26.1.2 / NeoForge 26.1.2.130 |
| Superbia version | 3.1.1 |
| `SuperbiaApi.API_VERSION` | 1 |
| API packages | `com.superbia.api`, `com.superbia.api.storage` |

Everything outside `com.superbia.api` is an internal implementation detail and may change without notice.
The API never registers items, changes equipment behaviour, replaces gameplay logic or branches on another
mod's id. Add-ons own their integrations; the core only exposes the stable hooks and operations
documented here.

## Dependency

Publish the core to your local Maven repository once:

```text
gradlew publishToMavenLocal
```

The publication coordinates are `com.superbia:superbia:3.1.1`. An add-on compiles against it with:

```groovy
repositories {
    mavenLocal()
    mavenCentral()
}

dependencies {
    compileOnly "com.superbia:superbia:3.1.1"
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

`Supplier<Item>` constants for the 37 tools, equipment and utility items.
Accessors are lazy; call `.get()` at runtime only, never while registries are still being built.

- Superbia series: `SUPERBIA_SWORD`, `SUPERBIA_BOW`, `SUPERBIA_PICKAXE`, `SUPERBIA_AXE`, `SUPERBIA_SHOVEL`,
  `SUPERBIA_HOE`, `SUPERBIA_HELMET`, `SUPERBIA_CHESTPLATE`, `SUPERBIA_LEGGINGS`, `SUPERBIA_BOOTS`,
  `SUPERBIA_HORSE_ARMOR`, `SUPERBIA_WOLF_ARMOR`, `SUPERBIA_SPEAR`, `SUPERBIA_NAUTILUS_ARMOR`,
  `SUPERBIA_HARNESS`
- Artificial bedrock series: `ARTIFICIAL_BEDROCK_SWORD`, `ARTIFICIAL_BEDROCK_PICKAXE`, `ARTIFICIAL_BEDROCK_AXE`,
  `ARTIFICIAL_BEDROCK_SHOVEL`, `ARTIFICIAL_BEDROCK_HOE`, `ARTIFICIAL_BEDROCK_BOW`, `ARTIFICIAL_BEDROCK_HELMET`,
  `ARTIFICIAL_BEDROCK_CHESTPLATE`, `ARTIFICIAL_BEDROCK_LEGGINGS`, `ARTIFICIAL_BEDROCK_BOOTS`,
  `ARTIFICIAL_BEDROCK_HORSE_ARMOR`, `ARTIFICIAL_BEDROCK_WOLF_ARMOR`, `ARTIFICIAL_BEDROCK_SPEAR`,
  `ARTIFICIAL_BEDROCK_NAUTILUS_ARMOR`, `ARTIFICIAL_BEDROCK_HARNESS`
- Artificial dark matter series: `ARTIFICIAL_DARK_MATTER_SHIELD`, `ARTIFICIAL_DARK_MATTER_TRIDENT`,
  `ARTIFICIAL_DARK_MATTER_CROSSBOW`, `ARTIFICIAL_DARK_MATTER_MACE`
- Utility: `ADVANCED_UNDYING_TOTEM`, `UNSTABLE_SUPERBIA_BOMB`, `ARTIFICIAL_BLACKHOLE_DRIVE`

Example: `stack.is(SuperbiaItems.ARTIFICIAL_BEDROCK_HELMET.get())`.
The constants identify items only; they do not expose attributes, components, durability, recipes or behaviour.
`SuperbiaItems` is intended to cover every tool, armour piece, weapon and utility item of the mod: when a new
such item is added, a matching `Supplier<Item>` accessor is added in the same update and listed here. Adding
accessors is a backward-compatible API addition and does not increment `API_VERSION`. Materials, blocks and
recipe internals are not covered by this promise.

`ARTIFICIAL_BLACKHOLE_DRIVE` is the storage-drive identity accessor: it only identifies the Artificial
Black Hole Drive item. It does not expose stored contents, ledger data or any storage behaviour, and the
Artificial Black Hole Drive Array block (including its block item) is outside the API scope.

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
| `static RecipeType<?> prideCraftingTableType()` | The shaped recipe type of the 9×9 Precision Matter Crafting Table (`superbia:pride_crafting_table`). |
| `static RecipeType<?> prideCraftingTableShapelessType()` | The shapeless recipe type of the same table (`superbia:pride_crafting_table_shapeless`). |

Recipes of either type can be read through vanilla `Recipe` methods such as `getIngredients()`,
`getResultItem(HolderLookup.Provider)` and `getType()`. The internal recipe class, pattern matching and
serialization are not part of the API. For shapeless recipes `getIngredients()` lists one required
ingredient per occupied grid slot, in no particular order; the grid must contain exactly that many
non-empty slots and each one is consumed once per craft.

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

### `PortableReaderApi` and external reader sources

Generic registry for add-ons that hold a Portable Black Hole Information Reader outside the
player's main inventory (for example, an equipment or attachment slot managed by the add-on).
It requires no third-party mod at load time; with no registered source all core behaviour is
unchanged. `PortableReaderApi.API_VERSION = 1`.

| Member | Meaning |
|---|---|
| `static void registerSource(PortableReaderSource source)` | Register a source. Null is rejected; registering the same instance twice is a no-op. |
| `static boolean unregisterSource(PortableReaderSource source)` | Remove a previously registered source and return whether it was present. |
| `static List<PortableReaderSource> sources()` | Immutable snapshot in registration order for diagnostics/tests. |

- `PortableReaderSource.find(Player player)` returns `Optional<PortableReaderHandle>` for the reader currently held for that player. It is called on the server thread with a server player.
- `PortableReaderHandle.stack()` returns the current reader stack (a copy is acceptable; never null, empty if gone).
- `valid(Player player)` reports whether the handle still refers to a reader held by this source.
- `commit(Player player, ItemStack updatedStack)` must persist and synchronise the updated stack back into the source's own slot, replacing the old stack, and return whether it was stored.

The registry is thread-safe and preserves registration order. The player's main inventory is
always searched first; external sources are queried in order only when no main-inventory reader is
available. A `RuntimeException` or `LinkageError` from a source or handle is isolated and treated
as no result for that source. Opening a reader, binding a channel and unbinding all use the same
handle lifecycle: validate the handle, apply binding component changes to the updated stack, then
call `commit`. If the handle becomes invalid before commit, the source is treated as gone and no
other item is modified.

### `com.superbia.api.storage`

This subpackage is the public storage surface. It contains client search registration, server-side
channel operations and read-only records. Internal classes such as `StorageManager`, ledgers, type
tables and block entities are not part of the API.

#### `StorageApi` (`API_VERSION = 1`)

All methods taking a `MinecraftServer` or `ServerLevel` must run on the server thread; calls from
another thread throw `IllegalStateException`. Mutating operations check access for `actorId` and
return the amount actually moved. They are logical account credits/debits: `insert` does not consume
source items and `extract` does not create delivered items, so callers own physical item movement
and duplication safety.

| Member | Meaning |
|---|---|
| `static Optional<StorageChannelInfo> channel(MinecraftServer, UUID)` | Read-only channel summary. |
| `static List<StorageChannelInfo> accessibleChannels(MinecraftServer, UUID viewerId)` | Channels the viewer may access, ordered by name then id. |
| `static boolean canAccess(MinecraftServer, UUID channelId, UUID actorId)` | Current channel access check. |
| `static List<StorageStoredType> contents(MinecraftServer, UUID channelId, UUID viewerId, int offset, int limit)` | Stable read-only page ordered by internal type id; limit is capped at `MAX_CONTENT_PAGE` (1024). Descriptors are count-1 defensive copies. Unauthorized/unknown channels return empty. |
| `static long count(MinecraftServer, UUID channelId, UUID viewerId, ItemStack prototype)` | Total stored amount matching item and components (count ignored). |
| `static long insert(MinecraftServer, UUID actorId, UUID channelId, ItemStack stack, long amount, boolean simulate)` | Credit up to `amount` of the stack's type. `simulate=true` never mutates ledger or type table and returns the acceptable amount. `simulate=false` performs exactly one real ledger insert, runs `afterContentMutation` once when something was added, and returns that amount. Drive items themselves are rejected with `0`. |
| `static long extract(MinecraftServer, UUID actorId, UUID channelId, ItemStack prototype, long amount, boolean simulate)` | Debit up to `amount`; simulate never mutates. Real removals notify content listeners once. |
| `static Optional<StorageInterfaceBinding> interfaceBinding(ServerLevel level, BlockPos pos)` | Read-only active binding lookup for a black hole interface. |

`insert` returns truncated amounts at the total-count and per-channel type-slot limits. A real insert
of a new type interns the descriptor only after simulation succeeds; a simulation never allocates a
type id or marks data dirty. `StorageApi.insert` has regression coverage for existing types, new
types, `Long.MAX_VALUE` truncation and exhausted type slots.

Records:

- `StorageChannelInfo(UUID id, String name, UUID ownerId, boolean publicAccess, int installedDrives, int typeCapacity, int typeCount, long totalCount)`.
- `StorageStoredType(ItemStack descriptor, long count)` with defensive count-1 copies on construction and `descriptor()`.
- `StorageInterfaceBinding(UUID channelId, UUID actorId, long revision)`: `channelId` is the bound channel, `actorId` is the player whose access authorises the binding (`boundBy`), and `revision` is the bound channel's current content ledger revision.

`interfaceBinding(level, pos)` requires non-null arguments and the server thread. It returns
`Optional.empty()` when the position is not a live black hole interface, it is unbound, the channel
no longer exists, or the binding player can no longer access that channel. It is side-effect free.
`revision` is intended only as a cache-invalidation token: it changes when channel content may have
changed (real insert/extract, drive mount/unmount/aggregate mount, restored ledger state). It is not
a network protocol, persistence format or player-facing value. Callers should re-check
`interfaceBinding` rather than caching an authorisation decision.

#### `StorageSearchApi` (`API_VERSION = 1`)

Client-side optional search matching for the storage terminal. Register during client setup and
never as a hard gameplay dependency.

| Member | Meaning |
|---|---|
| `static void register(String id, int priority, StorageSearchProvider provider)` | Register or replace by id. Lower priority values run first; order only affects short-circuiting because results are OR-ed. Thread-safe. |
| `static boolean unregister(String id)` | Remove a provider by id. |
| `static List<String> providerIds()` | Ids in current call order. |
| `static boolean matchesOptional(StorageSearchEntry entry, String normalizedQuery)` | Called by the core per stored row; providers normally do not call this directly. |

- `StorageSearchEntry(String itemId, String displayName, String modId)` is immutable; displayName is the current localized plain text. Query text is trimmed and lower-cased with `Locale.ROOT` before reaching providers.
- `StorageSearchProvider.matches(StorageSearchEntry entry, String normalizedQuery)` returns whether the optional matcher accepts the item. It is OR-ed with the built-in localized-name/item-id substring search and never disables it. Exceptions from a provider are isolated.
- With no registered provider, the core search is unchanged. Core ships no pinyin data or pinyin logic.

## Compatibility policy

- Adding new API members, new content accessors or fixing an API method to match its documented logical-account behaviour does not change `API_VERSION`.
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
