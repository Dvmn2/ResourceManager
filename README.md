# ResourceManager

Fabric client mod that shows what the enabled resource packs provide: item models, custom model data
variants, custom name variants and armor variants, each in its own creative inventory tab, and tabs that
the packs define themselves.

Companion project: none.

## Requirements

- Minecraft 1.21.11
- Java 21
- Fabric Loader 0.19.5 or newer
- Fabric API 0.141.6+1.21.11 (the version the mod is built against)

## Build and run

```bash
./gradlew build        # build/libs/ResourceManager-3.2.0.jar (and the -sources jar)
./gradlew runClient    # start a development client
```

## Architecture

All code lives in the `client` source set. Package tree under `net.dvmn2.resourcemanager.client`:

```text
client
├── ResourceManagerClient          entry point
├── group                          creative tabs
├── mixin                          accessors for the title of a creative tab and for rebuilding all tabs
├── scanner                        resource reload listener and parsers
│   └── handler                    one handler per shape of an item definition
├── state                          scan results
└── util                           stateless helpers
```

| Class | Responsibility |
|---|---|
| `ResourceManagerClient` | Client entry point; registers the tabs and the reload listener |
| `ModItemGroups` | The four creative tabs; rebuilds them and the creative search index |
| `CustomGroupTabs` | The pool of tabs for pack-defined groups; hands the groups out to them |
| `ItemGroupAccessor` | Mixin accessor that replaces the title of a tab after registration |
| `ItemGroupsAccessor` | Mixin invoker of `ItemGroups.updateEntries`; rebuilds and lays out all tabs |
| `ResourcePackModelScanner` | Reload listener; runs the three parsers in order and triggers the refresh |
| `ItemDefinitionParser` | Reads `items/`, hands each `model` object to the first matching handler |
| `EquipmentAssetParser` | Reads `resourcemanager:equipment/`, builds armor variants from the metadata block |
| `EquipmentType`, `EquipmentMaterial` | Type id to slot; material id to the four vanilla items |
| `GroupParser` | Reads `resourcemanager:groups/`, resolves the listed equipment assets, model ids and model id masks |
| `PreviewComponentApplier` | Sets on a preview the components that a nested `select` on `minecraft:component` needs |
| `ItemDefinitionHandler` | Handler contract; one implementation per tab fed from `items/` |
| `ScannedItemsState`, `ScannedGroup`, `GroupIcon` | The scan results: one list per tab, an equipment index, a model id index, the groups |
| `JsonUtils`, `ResourcePackUtils`, `ModConstants` | JSON access, pack names and resource paths, shared constants |

Lifecycle: the reload listener runs on the client thread at game start and after every resource reload. It
clears `ScannedItemsState`, scans `items/` of every enabled pack, then `equipment/` and `groups/` of the
`resourcemanager` namespace, gives the groups to the tabs of the pool, logs one summary line and, if a world
is open, rebuilds and lays out all tabs (`ItemGroups.updateEntries`) and refreshes the creative search
index.

Threading: everything runs on the client thread, so the state needs no locking.

## Public API

None.

## Protocol

None. The mod is client-only and sends and receives no packets.

## Data and files

The mod reads no files of its own and writes none. It has no configuration. The scan results exist only in
memory and are rebuilt on every resource reload.

Equipment assets and groups are read only from the `resourcemanager` namespace of the enabled packs. The items
a group lists may come from any namespace.

Equipment asset, `assets/resourcemanager/equipment/<name>.json`, in any subfolder; folders have no meaning
and only become part of the name. The asset id, and so the `equippable` model, is `resourcemanager:<name>`. The
game reads only `layers` and ignores the rest, so the mod keeps its data in an extra block:

```json
{
  "resourcemanager": {
    "type": ["helmet", "leggings"],
    "material": ["leather", "iron"]
  },
  "layers": {}
}
```

`type` is one id or a list: `helmet`, `chestplate`, `leggings`, `boots`, `elytra`. `material` is one id or a
list: `leather`, `chainmail`, `copper`, `iron`, `gold`, `diamond`, `netherite`. One preview item is made for
every pair, from the vanilla item of that material and slot. An elytra needs no material. A file without a
valid type, or without a valid material where one is needed, is skipped with a warning.

Group, `assets/resourcemanager/groups/<id>.json`:

```json
{
  "name": "Food",
  "order": 100,
  "icon": { "item": "minecraft:apple", "custom_model_data": "Banana" },
  "items": ["bmc:custom_model_data/food/*", "resourcemanager:anarch"]
}
```

`name` is required. `order` is an optional integer in `-1000000..1000000`, `0` by default; groups are shown by
ascending `order`, then by id. `icon` is either an item model id (a string) or an object with `item`, an item
model id, and an optional `custom_model_data` string; it defaults to `minecraft:paper`. An item model id is
the id of an item definition (`assets/<ns>/items/<path>.json`), a vanilla item id works.

Each entry of `items` is resolved in this order, and the first rule that finds previews wins:

1. An equipment asset id: every preview made from the asset, whatever its type or material.
2. A model id: the `custom_model_data` and `item_model` previews that show this model. The model of a
   `custom_model_data` preview is the first model found in its `select` case (nested `select`,
   `range_dispatch` and `condition` nodes are searched depth first); the model of an `item_model` preview is
   the `model` of its definition.
3. A model id prefix ending with `*`, for example `bmc:custom_model_data/food/*`: all previews whose model id
   is in that namespace and starts with that path, nested folders included. The result is ordered by model id.

An entry that matches nothing is skipped with a warning, and a group without items is skipped. A preview that
several entries match is added once. If several packs have the same group file, the highest-priority pack
wins. Up to `CustomGroupTabs.POOL_SIZE` groups (256) are shown; the rest is ignored with a warning.

Every item taken from a tab carries the name of its pack in the `custom_data` component:

```text
custom_data: { pack_name: "<pack name without file/ prefix and .zip suffix>" }
```

| Tab | Item | Components |
|---|---|---|
| `item_model` | paper | `item_model` = id of the item definition |
| `custom_model_data` | the base item | `custom_model_data` with the first value as a string, `custom_name` |
| `custom_name` | the base item | `custom_name` with the name from the `select` case |
| `equippable` | material's vanilla item, or elytra | `equippable` (asset as model), `custom_name`, `item_model` |
| group | the previews the listed entries resolve to | the same as in the tab they come from |

## Conventions and constraints

- Item definitions from the `vanilla` pack are skipped, otherwise the `item_model` tab would list every
  default item.
- An equipment variant takes the `item_model` entry whose id equals the asset id as its icon, that is a
  definition at `assets/resourcemanager/items/<name>.json`, and that entry disappears from the
  `item_model` tab. There is no fuzzy matching.
- The equip sound is the `sounds.json` key of the `resourcemanager` namespace equal to the asset path (for
  example `anarch`), or else the sound of the base item.
- One equipment file can give several slots. A group takes all previews of an asset, not one slot.
- A case of a `custom_model_data` or `custom_name` select may hold a nested `select` on `minecraft:component`,
  for example on `potion_contents`. A preview with only the outer component would match none of its cases and
  show the fallback model. `PreviewComponentApplier` follows the path to the first model, the same one
  `JsonUtils.findModelId` finds, takes the first `when` value of the first case of every such nested select and
  sets it on the preview, parsed with the codec of the component. The values are set before the variant's own
  components, so those win on a clash. The scan runs before any world is joined, so registry entries are
  resolved against the built-in registries. A value that needs a dynamic registry (for example enchantments)
  cannot be read; it is logged as a warning and the preview stays without it. Nested selects on other
  properties, such as `condition` or `range_dispatch`, are not evaluated.
- Unreadable or malformed files are skipped. Each skip is logged at debug level; the total is part of the
  info summary line. Problems in the mod's own formats (no material, unknown asset in a group, no name) are
  logged as warnings.
- The tab registry is closed after the game starts and the title of a tab is final, while groups are known only
  after the packs are loaded. Hence the pool of 256 tabs and `ItemGroupAccessor`. A pool tab without a group has
  no entries, and the game does not show a tab without entries.
- Fabric API orders the tabs of all mods by the text of their ids, not by registration order, and lays them out
  (page, row, column) in a hook at the end of `ItemGroups.updateEntries`: visible tabs first, empty ones last.
  The fixed tabs are therefore `fixed_<index>_<category>` (index = position in `Category`: `custom_model_data`,
  `custom_name`, `item_model`, `equippable`), and the pool tabs are `group_000` to `group_255`. `fixed` sorts
  before `group`, and the zero padding keeps `group_10` after `group_2`. Renaming a tab id changes the order.
- After a reload the tabs are rebuilt with `ItemGroups.updateEntries` through `ItemGroupsAccessor`, not with
  `ItemGroup.updateEntries` on each tab. The latter skips the Fabric API layout hook, so a tab that lost its
  entries would vanish while the others stayed in place until the next world join. `updateDisplayContext`
  cannot be used: it does nothing while the context is unchanged, and a reload does not change it.
- A tab caches its icon, so the icon stack of every pool tab is created once and changed in place. The icon is
  always a paper stack: `item_model` is set to the icon's item model id, and `custom_model_data` to its string
  or removed. A stack of another item cannot be swapped in place, and a paper stack renders a vanilla item
  definition with the components of the stack, so a variant such as a banana on `minecraft:apple` is shown.
- Previews of the `custom_model_data` and `item_model` tabs are indexed by model id, so a group can find them
  by id or prefix. The index is rebuilt on every reload and loses the entries that
  `EquipmentAssetParser` removes from the `item_model` tab.
- The scan results are not cleared on disconnect, unlike other client state. They come from the player's own
  resource packs, not from a server, and are built only by a resource reload; clearing them would leave the tabs
  empty in the next world.
- The creative search box queries the indexes of the connection's `SearchManager`, not the tabs. Vanilla rebuilds
  them only when the creative screen sees a changed display context, which a resource reload does not cause.
  After a reload `ModItemGroups` therefore feeds the refreshed search tab into the indexes itself, using the
  public methods of `SearchManager`.
- The display context built for the refresh uses the same operator flag as `CreativeInventoryScreen`:
  creative level-two operator and the "operator items tab" option.

## License

All rights reserved.
