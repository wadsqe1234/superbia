# Datapacks and KubeJS Guide (Superbia 26 line)

This guide only describes the standalone `superbia-26.1.2` project migrated to
**Minecraft 26.1.2 / NeoForge 26.1.2.130 / Java 25**. It is not a direct compatibility
promise for old 1.21.1 worlds or scripts.

## 1. Supported ways and boundaries

- Superbia's core Java code does not reference KubeJS classes; KubeJS is an optional
  development / modpack scripting dependency, and the mod runs without it.
- JEI is optional as well; the final Superbia jar bundles neither JEI nor KubeJS.
- Data-driven content is read through server resource reloads: recipes, migrated machine
  rules, item tags, guide JSON, and so on.
- Items, blocks, entities, custom damage types and Menu/Screen classes registered in code
  cannot be created by scripts out of thin air. Superbia has no dedicated KubeJS plugin
  API; scripts cannot replace code for new machine logic or new screens.

## 2. Target-version format

Checked against the target's own `version.json`: Minecraft 26.1.2,
`pack_version.data_major=101`, `data_minor=1`. A datapack's `pack.mcmeta` should declare
the 26.1.2 data pack format; do not reuse the old 1.21.1 `pack_format=48`.

The target schema for models, item definitions, recipes, tags and advancements can be
seen in this project's `src/main/resources`; resource regression tests check that migrated
data contains no old object-shaped Ingredient.

## 3. Pride Crafting Table 9×9 recipe

Type: `superbia:pride_crafting_table`. The target codec consists of `pattern`, `key` and
`result`:

```json
{
  "type": "superbia:pride_crafting_table",
  "pattern": [
    " A ",
    "ABA",
    " A "
  ],
  "key": {
    "A": "minecraft:gold_ingot",
    "B": "#c:ingots/iron"
  },
  "result": {
    "id": "superbia:superbia_nugget",
    "count": 3
  }
}
```

- `pattern`: up to 9 rows of up to 9 characters; spaces must be empty. The non-space shape
  is matched anywhere inside the 9×9 grid, and everything outside the shape must be empty.
- `key`: character → **target Ingredient string**. Items are `"namespace:id"`, tags are
  `"#namespace:path"`.
- `result`: target `ItemStackTemplate` format `{ "id": "...", "count": n }`.
- The old 1.21.1 tutorial syntax `{ "item": "..." }` / `{ "tag": "..." }` is not used by
  examples for this target line; mixing the old syntax may make recipe parsing fail.

### 3.1 Shapeless variant (`superbia:pride_crafting_table_shapeless`)

A 9×9 recipe that ignores positions and order. `ingredients` lists 1–81 target Ingredient
strings (item `"namespace:id"`, tag `"#namespace:path"`, or any target ingredient JSON); the grid
may hold them in any slots, but the number of non-empty slots must equal the number of
ingredients. Extra non-empty slots reject the recipe; a single occupied slot is consumed once per
craft even if its stack has count > 1. Overlapping tag/alternative ingredients are matched
one-to-one. `result` uses the same `ItemStackTemplate` format as shaped recipes:

```json
{
  "type": "superbia:pride_crafting_table_shapeless",
  "ingredients": [
    "minecraft:iron_ingot",
    "minecraft:gold_ingot",
    "#c:glass_panes"
  ],
  "result": { "id": "minecraft:clock", "count": 1 }
}
```

| Field | Meaning |
|---|---|
| `ingredients` | ordered list only for display; 1–81 required target ingredients, matched as an unordered multiset to the non-empty slots |
| `result` | `{ "id": "...", "count": 1 }` (same format as shaped recipes) |

If a shaped recipe and a shapeless recipe both match the same grid, the shaped recipe wins. Use a
separate recipe type rather than mixing `pattern`/`key` with `ingredients`.

The same recipe submitted through KubeJS:

```js
event.custom({
    type: 'superbia:pride_crafting_table_shapeless',
    ingredients: ['minecraft:iron_ingot', 'minecraft:gold_ingot', '#c:glass_panes'],
    result: { id: 'minecraft:clock', count: 1 }
}).id('kubejs:my_shapeless_clock')
```

## 4. KubeJS tested support

The development runtime uses KubeJS `26.1.2-8.0.9+neoforge` beta, Rhino
`2101.2.8-build.91+Rhino-1.21` beta and `better-advanced-tooltips 2601.1.0-build.11`.
Development dependencies do not enter the Superbia release jar.

### 4.1 Adding a custom Pride Crafting Table recipe

Copy [`kubejs_examples/superbia.js`](../kubejs_examples/superbia.js) into the instance's
`kubejs/server_scripts/`. The core shape is:

```js
ServerEvents.recipes(event => {
    event.custom({
        type: 'superbia:pride_crafting_table',
        pattern: [' A ', 'ABA', ' A '],
        key: {
            A: 'minecraft:gold_ingot',
            B: '#c:ingots/iron'
        },
        result: { id: 'superbia:superbia_nugget', count: 3 }
    }).id('superbia:kubejs_example_nugget')
})
```

Verify with a single probe recipe first, then copy the whole bundled example temporarily
into a development instance; both scripts were removed from the run directory after
testing and are not loaded automatically by the mod.

Single probe log: script 0 errors/0 warnings, `Added 1 ... 0 failed`, RecipeManager
`Loaded 1556` (baseline 1555), JEI Pride Crafting Table `registered pride_crafting_table=26`
(original 25 + 1 new).

Full bundled three-recipe example log:

- `Loaded 2/2 KubeJS server scripts ... with 0 errors and 0 warnings`
- `Added 3 recipes, removed 0 recipes, modified 0 recipes, with 0 failed recipes`
- `RecipeManager Loaded 1558 recipes` (baseline 1555 + 3)
- JEI `registered pride_crafting_table=28` (original 25 + 3)

So on the target line it is empirically verified: KubeJS can add recipes for custom
serializers using both item and tag ingredients; the Pride Crafting Table sync sends new
recipes to the client, and the real JEI recipe page receives them all. The example file
itself is not installed automatically; modpack authors must copy it into
`kubejs/server_scripts/`.

### 4.2 Removing and replacing

- Removing by recipe id was verified in the target development runtime:
  `event.remove({ id: 'superbia:artificial_bedrock' })` removes the built-in recipe with 0 failed.
- The old line also verified adding vanilla-type recipes with the `superbia:` namespace via
  `event.shaped`.
- The example comments show removal by `output` + `type`; the target line has not been
  item-by-item verified for every filter combination.
- GUI/JEI refresh after automatic reload/replacement, clearing old client caches, etc. have
  not been fully tested. For production modpacks, change scripts and restart to verify.

### 4.3 What this mod's scripts cannot change

- KubeJS's general capabilities can add/remove vanilla and data-driven recipes, tags,
  language strings, and so on, but Superbia has no dedicated KubeJS plugin API.
- Machine speed, per-operation cost and config options come from server config and are not
  within the scope of KubeJS changes.
- Scripts cannot replace code to implement new machine logic or add new screens.

## 5. Release and troubleshooting

1. Players only need Superbia; JEI and KubeJS are not written into the jar's dependencies.
2. If a script does nothing, first check the log for `KubeJS Server/Added ... failed recipes`
   and `KubeJS/server_scripts` parse errors.
3. Object-shaped ingredients from old 1.21.1 examples (`{ "item": ... }` / `{ "tag": ... }`)
   must be rewritten to the target string format (`"minecraft:..."` / `"#c:..."`); output
   ids must be registered items.
4. Datapacks/KubeJS are optional extension entry points; see the project README and
   CHANGELOG for supported versions and full content.
