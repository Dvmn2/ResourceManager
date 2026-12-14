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
./gradlew build        # build/libs/ResourceManager-3.0.0.jar (and the -sources jar)
./gradlew runClient    # start a development client
```

## Architecture

All code lives in the `client` source set. Package tree under `net.dvmn2.resourcemanager.client`:

```text
client
├── ResourceManagerClient          entry point
├── group                          creative tabs
├── mixin                          accessor for the title of a creative tab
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
| `ResourcePackModelScanner` | Reload listener; runs the three parsers in order and triggers the refresh |
| `ItemDefinitionParser` | Reads `items/`, hands each `model` object to the first matching handler |
| `EquipmentAssetParser` | Reads `resourcemanager:equipment/`, builds armor variants from the metadata block |
| `EquipmentType`, `EquipmentMaterial` | Type id to slot; material id to the four vanilla items |
| `GroupParser` | Reads `resourcemanager:groups/`, resolves the listed equipment assets |
| `ItemDefinitionHandler` | Handler contract; one implementation per tab fed from `items/` |
| `ScannedItemsState`, `ScannedGroup` | The scan results: one list per tab, an equipment index, the groups |
| `JsonUtils`, `ResourcePackUtils`, `ModConstants` | JSON access, pack names and resource paths, shared constants |

Lifecycle: the reload listener runs on the client thread at game start and after every resource reload. It
clears `ScannedItemsState`, scans `items/` of every enabled pack, then `equipment/` and `groups/` of the
`resourcemanager` namespace, gives the groups to the tabs of the pool, logs one summary line and, if a world is
open, refreshes the tabs and the creative search index.

Threading: everything runs on the client thread, so the state needs no locking.

## Public API

None.

## Protocol

None. The mod is client-only and sends and receives no packets.

## Data and files

The mod reads no files of its own and writes none. It has no configuration. The scan results exist only in
memory and are rebuilt on every resource reload.

Equipment assets and groups are read only from the `resourcemanager` namespace of the enabled packs.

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
  "name": "Anarch armor",
  "icon": "minecraft:iron_chestplate",
  "items": ["resourcemanager:anarch", "resourcemanager:steel"]
}
```

`name` is required. `icon` is an item model id and defaults to `minecraft:paper`. `items` are equipment asset
ids; every preview made from them, whatever its type or material, goes into the tab. Unknown ids are skipped
with a warning, and a group without items is skipped. If several packs have the same group file, the
highest-priority pack wins. Up to `CustomGroupTabs.POOL_SIZE` groups (16) are shown, in id order; the rest is
ignored with a warning.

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
| group | the previews of the listed assets | the same as in `equippable` |

## Conventions and constraints

- Item definitions from the `vanilla` pack are skipped, otherwise the `item_model` tab would list every
  default item.
- An equipment variant takes the `item_model` entry whose id equals the asset id as its icon, that is a
  definition at `assets/resourcemanager/items/<name>.json`, and that entry disappears from the
  `item_model` tab. There is no fuzzy matching.
- The equip sound is the `sounds.json` key of the `resourcemanager` namespace equal to the asset path (for
  example `anarch`), or else the sound of the base item.
- One equipment file can give several slots. A group takes all previews of an asset, not one slot.
- Unreadable or malformed files are skipped. Each skip is logged at debug level; the total is part of the
  info summary line. Problems in the mod's own formats (no material, unknown asset in a group, no name) are
  logged as warnings.
- The tab registry is closed after the game starts and the title of a tab is final, while groups are known only
  after the packs are loaded. Hence the pool of 16 tabs and `ItemGroupAccessor`. A pool tab without a group has
  no entries, and the game does not show a tab without entries.
- A tab caches its icon, so the icon stack of every pool tab is created once and changed in place; the icon
  is an `item_model` component on paper.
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
