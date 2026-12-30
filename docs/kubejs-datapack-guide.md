# Modding Superbia with Datapacks and KubeJS

nodes, guide entries, tags, loot and advancements are all data-driven, and KubeJS can edit them from
scripts.

Everything here is optional. The mod ships complete data files; you are adding or overriding them.

---

## 1. What is data-driven, and what is not

| Content | Where | Editable |
|---|---|---|
| Recipes (all types) | `data/superbia/recipe/*.json` | ✅ datapack / KubeJS |
| Guide entries (terminal app) | `data/superbia/guidebook/*.json` | ✅ datapack / KubeJS |
| Item tags | `data/superbia/tags/item/*.json` | ✅ datapack / KubeJS |
| Loot tables | `data/superbia/loot_table/blocks/*.json` | ✅ datapack / KubeJS |
| Advancements | `data/superbia/advancement/progress/*.json` | ✅ datapack / KubeJS |
| Text (titles, descriptions, lang) | resource pack `assets/superbia/lang/*.json` | ✅ resource pack / KubeJS client script |
| Items and blocks (new ones) | registered in code | ❌ datapack (KubeJS can add *vanilla-like* items) |
| Machine speeds / costs | `config/superbia-common.toml` | ⚠️ config file only (restart) |

---

## 2. Datapack basics

A datapack is a folder (or zip) with a `pack.mcmeta`:

```
my_pack/
  pack.mcmeta
  data/superbia/recipe/my_recipe.json
  data/superbia/guidebook/my_entries.json
```

`pack.mcmeta`:

```json
{
  "pack": {
    "pack_format": 48,
    "description": "Superbia tweaks"
  }
}
```

- `pack_format` for 1.21.1 is **48**.
- Put the folder in `saves/<world>/datapacks/` (single player) or `world/datapacks/` (server).
  hidden-item state follows within about a second.

Files **override** files of the same path. To change an existing recipe, use the same file name; to
add a new one, pick any new name.

---

## 3. Recipes

### 3.1 The Pride Forge recipe (`superbia:pride_crafting_table`)

A 9×9 shaped recipe. `pattern` is a list of up to 9 strings of up to 9 characters; a space means "empty slot".
Blank rows and columns around the outside of the pattern are ignored for matching: only the bounding shape of
the non-space characters matters, and that shape may be placed anywhere inside the 9×9 grid. Empty cells inside
the shape must stay empty, and no extra items are allowed outside it.

```json
{
  "type": "superbia:pride_crafting_table",
  "pattern": [
    "         ",
    " SSSSSSS ",
    " SDDDDDS ",
    " SDXXXDS ",
    " SDXXXDS ",
    " SDXXXDS ",
    " SDDDDDS ",
    " SSSSSSS ",
    "         "
  ],
  "key": {
    "S": { "item": "minecraft:stone" },
    "D": { "item": "minecraft:deepslate" },
    "X": { "item": "minecraft:obsidian" }
  },
  "result": { "id": "superbia:artificial_bedrock", "count": 1 }
}
```

| Field | Meaning |
|---|---|
| `pattern` | up to 9 rows × 9 characters; outer blank rows/columns are ignored, the remaining shape can be placed anywhere in the 9×9 grid |
| `key` | character → ingredient (item, tag or any ingredient JSON) |
| `result` | `{ "id": "...", "count": 1 }` (1.21 item-stack format) |

Tags work as ingredients, e.g. `"D": { "tag": "c:glass_panes" }`.

**Shapeless variant (`superbia:pride_crafting_table_shapeless`).** A 9×9 recipe that ignores positions and order.
`ingredients` lists 1–81 ingredients (item, tag or any ingredient JSON); the grid may hold them in any slots, but the
number of non-empty slots must equal the number of ingredients. Extra non-empty slots reject the recipe; a single
occupied slot is consumed once per craft even if its stack has count > 1. Overlapping tag/alternative ingredients are
matched one-to-one. `result` uses the same item-stack format as shaped recipes:

```json
{
  "type": "superbia:pride_crafting_table_shapeless",
  "ingredients": [
    { "item": "minecraft:iron_ingot" },
    { "item": "minecraft:gold_ingot" },
    { "tag": "c:glass_panes" }
  ],
  "result": { "id": "minecraft:clock", "count": 1 }
}
```

| Field | Meaning |
|---|---|
| `ingredients` | ordered list only for display; 1–81 required ingredients, matched as an unordered multiset to the non-empty slots |
| `result` | `{ "id": "...", "count": 1 }` (same format as shaped recipes) |

**Remainders and durability costs (optional fields supported by both recipe types):**

- `remainders`: explicitly declares the item returned after consuming an ingredient in a matched slot. Shaped recipes
  index it by `key` character; shapeless recipes index it by the **0-based** position in `ingredients` (as a JSON string).
  The value is an item stack `{ "id": "...", "count": 1 }` and may include components. Each matched slot consumes one
  ingredient and returns the declared stack once per craft.
  - Without an entry, consumed ingredients automatically use vanilla's own crafting remainder (for example a milk bucket
    returns an empty bucket), so cake-style vanilla ingredients need no extra configuration.
  - An explicit entry overrides the automatic remainder for that ingredient. Remainders are added to the player's
    inventory and drop at the player when the inventory is full; they never go back into the workbench grid.
- `durability_cost`: changes a matched ingredient from "consume one item" to "keep the original stack and damage it by
  N". N is a positive integer. Shaped recipes index it by `key` character; shapeless recipes index it by the 0-based
  position in `ingredients`. The tool stays in its original slot and other components are preserved.
  - The ingredient must be a damageable item with durability remaining. The final craft may reduce durability to 0;
    the tool then breaks and disappears.
  - The cost is fixed by the recipe and is not reduced by Unbreaking. The same ingredient cannot appear in both
    `remainders` and `durability_cost`.

Shaped example: Flint and Steel + Raw Iron → Iron Ingot, costing Flint and Steel 1 durability:

```json
{
  "type": "superbia:pride_crafting_table",
  "pattern": ["FI"],
  "key": {
    "F": { "item": "minecraft:flint_and_steel" },
    "I": { "item": "minecraft:raw_iron" }
  },
  "durability_cost": { "F": 1 },
  "result": { "id": "minecraft:iron_ingot", "count": 1 }
}
```

Explicit remainder (shaped key character `M`) and shapeless 0-based index examples:

```json
"remainders": { "M": { "id": "minecraft:bucket", "count": 1 } }
```

```json
"remainders": { "0": { "id": "minecraft:bucket", "count": 1 } },
"durability_cost": { "1": 1 }
```

If a shaped recipe and a shapeless recipe both match the same grid, the shaped recipe wins. Use a separate recipe type
rather than mixing `pattern`/`key` with `ingredients`.

### 3.2 Vanilla shaped / shapeless

```json
{
  "type": "minecraft:crafting_shaped",
  "pattern": ["IGI", "RCR", "IGI"],
  "key": {
    "I": { "item": "minecraft:iron_ingot" },
    "G": { "item": "minecraft:glass_pane" },
    "R": { "item": "minecraft:redstone" },
    "C": { "item": "minecraft:book" }
  },
  "result": { "id": "superbia:pride_terminal", "count": 1 }
}
```

### 3.3 Removing a recipe

Datapacks cannot delete a recipe; **override it with a recipe you want instead**, or remove it with
KubeJS (`ServerEvents.recipes(event => event.remove({ id: "superbia:xxx" }))`, see §4).

---

## 4. Guide entries (the terminal app)

Guide entries live in `data/superbia/guidebook/<group>.json`; every file holds an `entries` array.

```json
{
  "entries": [
    {
      "id": "my_machine",
      "category": "machines",
      "order": 100,
      "icon": "superbia:pride_crafting_table",
      "items": ["superbia:pride_crafting_table"],
      "recipes": ["superbia:pride_crafting_table"],
      "aliases": ["my machine", "wo de jiqi"]
    }
  ]
}
```

| Field | Meaning |
|---|---|
| `id` | also the lang key suffix |
| `category` | guide page: `intro`, `machines`, `materials`, `utility`, `equipment` (default `intro`) |
| `order` | sort order inside that page (default `0`) |
| `icon` | icon shown in the entry list |
| `items` | items rendered in the entry's item grid (12 per page) |
| `recipes` | recipe ids shown as recipe cards (arrows page through them) |
| `aliases` | extra search terms (pinyin, abbreviations, English) |
| `structure` | *optional* multiblock preview: layers of rows, `N` nether bricks, `B` artificial bedrock, `C` core |
| `machine` | *optional*: `"origin_analyst"` shows the analyst conversion table |

Titles and body text come from the language file:

```json
"guide.superbia.my_machine.title": "My Machine",
"guide.superbia.my_machine.text": "Explain the machine here.",
"guide.superbia.my_machine.tips": "Optional tips line."
```

Inline item icons in the body use `{{item:superbia:superbia_ingot}}`.

> Lang files are not part of datapacks. Add them with a **resource pack**
> (`assets/superbia/lang/en_us.json`) or with a KubeJS client script (`ClientEvents.lang`).

---

## 5. Item tags

```json
{
  "replace": false,
  "values": [
    "minecraft:netherite_sword",
    "minecraft:netherite_pickaxe"
  ]
}
```

Save as `data/superbia/tags/item/my_tag.json` and reference it as `{ "tag": "superbia:my_tag" }` or

Built-in item tags:

- `superbia:compressor_blacklist` — items that the Matter Compressor refuses to accept (cannot be inserted and add no progress). By default it contains every Superbia item; add entries to allow other items to be blocked, or remove entries with a data pack/KubeJS override.
- `superbia:harden` — dropped items are indestructible, but still despawn after the normal lifetime.
- `superbia:immortal` — dropped items neither despawn nor get destroyed. This is a strict upgrade of `harden`; items in `immortal` are not added to `harden` (if both are present, `immortal` wins).
- `superbia:anti_disarm` — items protected from forced-disarm drops.

---

## 6. KubeJS

KubeJS 2101.7.x for Minecraft 1.21.1.

### 6.1 Adding recipes

```js
// kubejs/server_scripts/recipes.js
ServerEvents.recipes(event => {
  // vanilla shaped
  event.shaped('superbia:pride_terminal', [
    'IGI',
    'RCR',
    'IGI'
  ], {
    I: 'minecraft:iron_ingot',
    G: 'minecraft:glass_pane',
    R: 'minecraft:redstone',
    C: 'minecraft:book'
  }).id('kubejs:my_terminal')

  // Pride Forge (9x9 pattern) via raw JSON
  event.custom({
    type: 'superbia:pride_crafting_table',
    pattern: [
      '         ',
      ' SSSSSSS ',
      ' SDDDDDS ',
      ' SDXXXDS ',
      ' SDXXXDS ',
      ' SDXXXDS ',
      ' SDDDDDS ',
      ' SSSSSSS ',
      '         '
    ],
    key: {
      S: { item: 'minecraft:stone' },
      D: { item: 'minecraft:deepslate' },
      X: { item: 'minecraft:obsidian' }
    },
    result: { id: 'superbia:artificial_bedrock', count: 2 }
  }).id('kubejs:my_bedrock')
})
```

`pattern` has at most 9 rows of at most 9 characters. Fully blank outer rows/columns are ignored for matching, and the remaining shape may be placed anywhere inside the 9×9 grid. Guide recipe cards automatically center the visible pattern, so manual padding is not needed.

For a 9×9 shapeless recipe, submit the raw JSON recipe type with an `ingredients` list (position/order do not matter):

```js
event.custom({
  type: 'superbia:pride_crafting_table_shapeless',
  ingredients: [
    { item: 'minecraft:iron_ingot' },
    { item: 'minecraft:gold_ingot' },
    { tag: 'c:glass_panes' }
  ],
  result: { id: 'minecraft:clock', count: 1 }
}).id('kubejs:my_shapeless_clock')
```

`event.custom` also accepts `remainders` and `durability_cost` directly. For example, Flint and Steel (losing 1
durability) plus Raw Iron → Iron Ingot:

```js
event.custom({
  type: 'superbia:pride_crafting_table',
  pattern: ['FI'],
  key: {
    F: { item: 'minecraft:flint_and_steel' },
    I: { item: 'minecraft:raw_iron' }
  },
  durability_cost: { F: 1 },
  result: { id: 'minecraft:iron_ingot', count: 1 }
}).id('kubejs:flint_iron_ingot')
```

For shapeless recipes both maps are keyed by the 0-based index in `ingredients`:
`remainders: { '0': { id: 'minecraft:bucket', count: 1 } }` and `durability_cost: { '1': 1 }`.

### 6.2 Removing or replacing recipes

```js
ServerEvents.recipes(event => {
  event.remove({ id: 'superbia:artificial_bedrock' })
  // then add your own with the same output, see above
})
```

### 6.3 Tags

```js
ServerEvents.tags('item', event => {
  event.add('superbia:my_tag', ['minecraft:iron_sword'])
})
```

### 6.4 Language strings

```js
// kubejs/client_scripts/lang.js
ClientEvents.lang('en_us', event => {
  event.add('guide.superbia.my_machine.title', 'My Machine')
})
```

### 6.5 What KubeJS cannot do here

- Change machine speeds/costs → edit `config/superbia-common.toml` and restart.
- Add new machines with their own logic → Java (KubeJS can add plain items and blocks).

---

## 7. Configuration

`config/superbia-common.toml` holds the gameplay numbers (compressor input, lab timing, analyst
cost, starter terminal toggle, combat-related options). It is read at startup; restart the game or
reload the world after editing. Datapacks and KubeJS scripts cannot change these values.

---

## 8. Troubleshooting

| Symptom | Fix |
|---|---|
| Nothing changes | Check the pack is enabled in the world, then `/reload` |
| Recipe invisible in JEI | JEI caching; wait a second or restart |
| New guide entry not visible | Check that `category` is valid, the file is under `data/superbia/guidebook/`, and the lang keys match the `id` |
| Text shows raw keys like `guide.superbia.x.title` | Missing lang entry (needs resource pack or KubeJS `ClientEvents.lang`) |

---

## 9. Minimal example pack

```
my_pack/
  pack.mcmeta
  data/superbia/recipe/cheap_terminal.json
  data/superbia/guidebook/my_entries.json
```

`cheap_terminal.json`:

```json
{
  "type": "minecraft:crafting_shapeless",
  "ingredients": [
    { "item": "minecraft:book" },
    { "item": "minecraft:redstone" }
  ],
  "result": { "id": "superbia:pride_terminal", "count": 1 }
}
```

`my_entries.json` (with resource-pack or KubeJS lang keys `guide.superbia.my_terminal.title/text`):

```json
{
  "entries": [
    {
      "id": "my_terminal",
      "category": "utility",
      "order": 100,
      "icon": "superbia:pride_terminal",
      "items": ["superbia:pride_terminal"],
      "recipes": ["superbia:pride_terminal"],
      "aliases": ["my terminal", "terminal"]
    }
  ]
}
```
