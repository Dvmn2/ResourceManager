# ResourceManager

A client-side Fabric mod that shows what the enabled resource packs provide: item models, custom model data
variants, custom name variants and armor variants, each in its own creative inventory tab.

Companion plugin or mod: none.

## Requirements

- Minecraft 1.21.11
- Java 21
- Fabric Loader 0.19.5 or newer
- Fabric API 0.141.6+1.21.11 (the version the mod is built against)

## Build and run

```
./gradlew build        # build/libs/ResourceManager-2.0.0.jar (and the -sources jar)
./gradlew runClient    # start a development client
```

## Architecture

All code lives in the `client` source set under `net.dvmn2.resourcemanager.client`.

| Package | Role |
|---|---|
| `ResourceManagerClient` | Client entry point; registers the tabs and the reload listener |
| `group` | `ModItemGroups`: the four creative tabs and their refresh |
| `scanner` | `ResourcePackModelScanner` (reload listener), `ItemDefinitionParser`, `EquipmentAssetParser` |
| `scanner.handler` | One `ItemDefinitionHandler` per shape of the `model` object of an item definition |
| `state` | `ScannedItemsState`: the scan results, one list per tab |
| `util` | Stateless helpers for JSON, pack names and resource paths |

Lifecycle: the reload listener runs on the client thread at game start and after every resource reload. It
clears `ScannedItemsState`, scans `items/` and then `equipment/` of every enabled pack, logs one summary line
and, if a world is open, refreshes the tabs.

Threading: everything runs on the client thread, so the state needs no locking.

## Public API

None.

## Protocol

None. The mod is client-only and sends and receives no packets.

## Data and files

The mod reads no files of its own and writes none. It has no configuration. The scan results exist only in
memory and are rebuilt on every resource reload. They are not cleared on disconnect, because they come from
the player's own resource packs and not from a server.

Every item taken from a tab carries the name of its pack in the `custom_data` component:

```
custom_data: { pack_name: "<pack name without file/ prefix and .zip suffix>" }
```

| Tab | Item | Components |
|---|---|---|
| `item_model` | paper | `item_model` = id of the item definition |
| `custom_model_data` | the base item | `custom_model_data` with the first value as a string, `custom_name` |
| `custom_name` | the base item | `custom_name` with the name from the `select` case |
| `equippable` | the base item or elytra | `equippable` with the asset as model, `custom_name`, optionally `item_model` |

## Conventions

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
- Known limitation: after a reload the search box of the creative inventory can still show entries of
  removed packs. Rebuilding the client search index would need a mixin; it is not implemented.

## License

All rights reserved.
