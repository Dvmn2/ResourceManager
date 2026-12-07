# ResourceManager

Fabric client mod that shows what the enabled resource packs provide: item models, custom model data
variants, custom name variants and armor variants, each in its own creative inventory tab.

Companion project: none.

## Requirements

- Minecraft 1.21.11
- Java 21
- Fabric Loader 0.19.5 or newer
- Fabric API 0.141.6+1.21.11 (the version the mod is built against)

## Build and run

```bash
./gradlew build        # build/libs/ResourceManager-2.0.1.jar (and the -sources jar)
./gradlew runClient    # start a development client
```

## Architecture

All code lives in the `client` source set. Package tree under `net.dvmn2.resourcemanager.client`:

```text
client
├── ResourceManagerClient          entry point
├── group                          creative tabs
├── scanner                        resource reload listener and parsers
│   └── handler                    one handler per shape of an item definition
├── state                          scan results
└── util                           stateless helpers
```

| Class | Responsibility |
|---|---|
| `ResourceManagerClient` | Client entry point; registers the tabs and the reload listener |
| `ModItemGroups` | The four creative tabs; rebuilds them and the creative search index |
| `ResourcePackModelScanner` | Reload listener; runs both parsers in order and triggers the refresh |
| `ItemDefinitionParser` | Reads `items/`, hands each `model` object to the first matching handler |
| `EquipmentAssetParser` | Reads `equipment/`, builds armor variants from asset file names |
| `ItemDefinitionHandler` | Handler contract; one implementation per tab fed from `items/` |
| `ScannedItemsState` | The scan results, one list per tab |
| `JsonUtils`, `ResourcePackUtils`, `ModConstants` | JSON access, pack names and resource paths, shared constants |

Lifecycle: the reload listener runs on the client thread at game start and after every resource reload. It
clears `ScannedItemsState`, scans `items/` and then `equipment/` of every enabled pack, logs one summary line
and, if a world is open, refreshes the tabs and the creative search index.

Threading: everything runs on the client thread, so the state needs no locking.

## Public API

None.

## Protocol

None. The mod is client-only and sends and receives no packets.

## Data and files

The mod reads no files of its own and writes none. It has no configuration. The scan results exist only in
memory and are rebuilt on every resource reload.

Every item taken from a tab carries the name of its pack in the `custom_data` component:

```text
custom_data: { pack_name: "<pack name without file/ prefix and .zip suffix>" }
```

| Tab | Item | Components |
|---|---|---|
| `item_model` | paper | `item_model` = id of the item definition |
| `custom_model_data` | the base item | `custom_model_data` with the first value as a string, `custom_name` |
| `custom_name` | the base item | `custom_name` with the name from the `select` case |
| `equippable` | the base item or elytra | `equippable` with the asset as model, `custom_name`, optional `item_model` |

## Conventions and constraints

- Item definitions from the `vanilla` pack are skipped, otherwise the `item_model` tab would list every
  default item.
- Equipment assets are recognised only by file name, `name_materials_types`. Materials: `l` leather, `m`
  chainmail, `c` copper, `i` iron, `g` gold, `d` diamond, `n` netherite. Types: `h` helmet, `c` chestplate,
  `l` leggings, `b` boots, `e` elytra. Files with other names are skipped.
- An equipment variant takes the first fitting `item_model` entry as its icon (exact name, then name and slot
  keyword, then a single name match) and that entry disappears from the `item_model` tab.
- The equip sound is the `sounds.json` key equal to the full asset name, or else the sound of the base item.
- Unreadable or malformed files are skipped. Each skip is logged at debug level; the total is part of the
  info summary line.
- The scan results are not cleared on disconnect, unlike other client state. They come from the player's own
  resource packs, not from a server, and are built only by a resource reload; clearing them would leave the tabs
  empty in the next world.
- The creative search box queries the indexes of the connection's `SearchManager`, not the tabs. Vanilla rebuilds
  them only when the creative screen sees a changed display context, which a resource reload does not cause.
  After a reload `ModItemGroups` therefore feeds the refreshed search tab into the indexes itself, using the
  public methods of `SearchManager`. No mixin is needed.
- The display context built for the refresh uses the same operator flag as `CreativeInventoryScreen`:
  creative level-two operator and the "operator items tab" option.

## License

All rights reserved.
