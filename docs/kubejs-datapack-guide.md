# Modding Superbia with Datapacks and KubeJS

This guide explains how to change Superbia's content without touching its code: recipes, research
nodes, guide entries, tags, loot and advancements are all data-driven, and KubeJS can edit them from
scripts.

Everything here is optional. The mod ships complete data files; you are adding or overriding them.

---

## 1. What is data-driven, and what is not

| Content | Where | Editable |
|---|---|---|
| Recipes (all types) | `data/superbia/recipe/*.json` | ✅ datapack / KubeJS |
| Research nodes | `data/superbia/research/*.json` | ✅ datapack / KubeJS |
| Guide entries (terminal app) | `data/superbia/guidebook/*.json` | ✅ datapack / KubeJS |
| Item tags | `data/superbia/tags/item/*.json` | ✅ datapack / KubeJS |
| Loot tables | `data/superbia/loot_table/blocks/*.json` | ✅ datapack / KubeJS |
| Advancements | `data/superbia/advancement/progress/*.json` | ✅ datapack / KubeJS |
| Text (titles, descriptions, lang) | resource pack `assets/superbia/lang/*.json` | ✅ resource pack / KubeJS client script |
| Items and blocks (new ones) | registered in code | ❌ datapack (KubeJS can add *vanilla-like* items) |
| Machine logic, research conditions | Java | ❌ |
| Machine speeds / costs | `config/superbia-common.toml` | ⚠️ config file only (restart) |

---

## 2. Datapack basics

A datapack is a folder (or zip) with a `pack.mcmeta`:

```
my_pack/
  pack.mcmeta
  data/superbia/recipe/my_recipe.json
  data/superbia/research/my_node.json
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
- Run `/reload` after changes. Superbia reloads research and guide data on every `/reload`; JEI's
  hidden-item state follows within about a second.

Files **override** files of the same path. To change an existing recipe, use the same file name; to
add a new one, pick any new name.

---

## 3. Recipes

### 3.1 The Pride Forge recipe (`superbia:pride_crafting_table`)

A 9×9 pattern. `pattern` must have **exactly 9 strings of 9 characters**; a space means "empty slot".

```json
{
  "type": "superbia:pride_crafting_table",
  "pattern": [
    "         ",
    " DDDDDDD ",
    " DDDDDDD ",
    " DDXXXDD ",
    " DDXXXDD ",
    " DDXXXDD ",
    " DDDDDDD ",
    " DDDDDDD ",
    "         "
  ],
  "key": {
    "D": { "item": "minecraft:deepslate" },
    "X": { "item": "minecraft:obsidian" }
  },
  "result": { "id": "superbia:artificial_bedrock", "count": 1 },
  "unlock": "artificial_bedrock_block"
}
```

| Field | Meaning |
|---|---|
| `pattern` | 9 rows × 9 characters |
| `key` | character → ingredient (item, tag or any ingredient JSON) |
| `result` | `{ "id": "...", "count": 1 }` (1.21 item-stack format) |
| `unlock` | *optional* research group; while locked the result is hidden and cannot be taken |

Tags work as ingredients, e.g. `"D": { "tag": "c:glass_panes" }`.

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
KubeJS (`ServerEvents.recipes(event => event.remove({ id: "superbia:xxx" }))`, see §5).

---

## 4. Research nodes

One JSON file per node, in `data/superbia/research/<id>.json`. The file name is the node id
(`superbia:<name>`).

```json
{
  "tier": "advanced",
  "hidden": false,
  "icon": "superbia:galaxy_in_jar",
  "x": 2,
  "y": 0,
  "requires": ["superbia:compress_matter"],
  "stages": [
    {
      "objectives": [
        { "type": "have_item", "target": "superbia:artificial_dark_matter", "count": 16 }
      ]
    },
    {
      "objectives": [
        { "type": "kill", "target": "minecraft:wither", "count": 1 }
      ]
    }
  ],
  "unlocks": ["material_galaxy"]
}
```

| Field | Meaning |
|---|---|
| `tier` | `basic`, `advanced`, `expert`, `ultimate` |
| `hidden` | hidden until every `requires` node is completed |
| `icon` | item id shown in the node box |
| `x` / `y` | grid position inside the tier canvas |
| `requires` | prerequisite node ids |
| `stages` | ordered stages; the player finishes stage 0, 1, … and then confirms |
| `unlocks` | research groups unlocked on completion (used by recipes and guide entries) |

### Objective types

| `type` | Extra fields | Counts when |
|---|---|---|
| `kill` | `target` (entity) | entity killed by the player |
| `observe` | `target`, `seconds` | looked at the entity for N seconds |
| `observe_block` | `target`, `seconds` | looked at the block for N seconds |
| `walk_equipped` | `items`, `require_all`, `movement` | walked distance while wearing items (`walk` / `sprint` / `fly` / `swim` / `any`) |
| `deplete_durability` | `target` | durability point spent |
| `break_item` | `target` | item broken |
| `collect` | `target` or `tag` | item picked up |
| `craft` | `target` or `tag` | item crafted |
| `use_item` | `target` or `tag` | item used |
| `place_block` | `target` | block placed |
| `break_block` | `target` | block broken |
| `have_item` | `target` or `tag` | item currently in inventory |
| `have_all` | `items` | all listed items held |
| `dimension` | `target` (dimension id) | player is in that dimension |
| `biome` | `target` (biome id) | player is in that biome |
| `height` | `min`, `max` | player is inside the Y range |

Common optional fields: `count` (default 1), `label` (custom display name key), `tag` (item tag
instead of a single item).

> `dimension`, `biome`, `height`, `have_item` and `have_all` are evaluated as "still true", so their
> count is always 1.

---

## 5. Guide entries (the terminal app)

Guide entries live in `data/superbia/guidebook/<group>.json`; every file holds an `entries` array.

```json
{
  "entries": [
    {
      "id": "my_machine",
      "tier": "advanced",
      "unlock": "machine_pride_crafting_table",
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
| `tier` | which guide page the entry appears under |
| `unlock` | research group **or** research node id; empty means always visible |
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

## 6. Item tags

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
via a `tag` field in a research objective.

---

## 7. KubeJS

KubeJS 2101.7.x for Minecraft 1.21.1.

### 7.1 Adding recipes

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
      ' DDDDDDD ',
      ' DDDDDDD ',
      ' DDXXXDD ',
      ' DDXXXDD ',
      ' DDXXXDD ',
      ' DDDDDDD ',
      ' DDDDDDD ',
      '         '
    ],
    key: {
      D: { item: 'minecraft:deepslate' },
      X: { item: 'minecraft:obsidian' }
    },
    result: { id: 'superbia:artificial_bedrock', count: 2 },
    unlock: 'artificial_bedrock_block'
  }).id('kubejs:my_bedrock')
})
```

### 7.2 Removing or replacing recipes

```js
ServerEvents.recipes(event => {
  event.remove({ id: 'superbia:artificial_bedrock' })
  // then add your own with the same output, see above
})
```

### 7.3 Tags

```js
ServerEvents.tags('item', event => {
  event.add('superbia:my_tag', ['minecraft:iron_sword'])
})
```

### 7.4 Language strings

```js
// kubejs/client_scripts/lang.js
ClientEvents.lang('en_us', event => {
  event.add('guide.superbia.my_machine.title', 'My Machine')
})
```

### 7.5 Research nodes, guide entries and other data

`kubejs/data/` is loaded as a datapack. To add a research node, drop the JSON at:

```
kubejs/data/superbia/research/my_node.json
kubejs/data/superbia/guidebook/my_entries.json
```

and run `/reload`. This is the simplest way to edit research and guide content from KubeJS; there is
no dedicated KubeJS API for these files.

### 7.6 What KubeJS cannot do here

- Change machine speeds/costs → edit `config/superbia-common.toml` and restart.
- Change research *conditions* or add new objective types → Java.
- Add new machines with their own logic → Java (KubeJS can add plain items and blocks).

---

## 8. Configuration

`config/superbia-common.toml` holds the gameplay numbers (compressor input, lab timing, analyst
cost, starter terminal toggle, combat-related options). It is read at startup; restart the game or
reload the world after editing. Datapacks and KubeJS scripts cannot change these values.

---

## 9. Troubleshooting

| Symptom | Fix |
|---|---|
| Nothing changes | Check the pack is enabled in the world, then `/reload` |
| Recipe invisible in JEI | JEI caching; wait a second or restart |
| Guide entry not visible | `unlock` group/node not completed, or the tier is wrong |
| Text shows raw keys like `guide.superbia.x.title` | Missing lang entry (needs resource pack or KubeJS `ClientEvents.lang`) |
| Locked recipe result cannot be taken | That is intended: the recipe's `unlock` group is not unlocked |

---

## 10. Minimal example pack

```
my_pack/
  pack.mcmeta
  data/superbia/recipe/cheap_terminal.json
  data/superbia/research/starter_kit.json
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

`starter_kit.json`:

```json
{
  "tier": "basic",
  "hidden": false,
  "icon": "superbia:pride_terminal",
  "x": 4,
  "y": 0,
  "requires": [],
  "stages": [
    { "objectives": [{ "type": "have_item", "target": "minecraft:book", "count": 1 }] }
  ],
  "unlocks": []
}
```
