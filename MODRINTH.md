# ResourceManager

See everything your resource packs change, right in the creative inventory. ResourceManager lists custom item
models, custom model data variants, renamed items and custom armor in four dedicated tabs, and lets packs add
tabs of their own, so you can find and test them without digging through pack files.

## Features

- **Custom Model Data** tab: every variant a pack selects by custom model data, already applied to the right
  item. If the variant also depends on another item property, such as the potion type, that property is set
  too, so the item shows the right model.
- **Custom Name** tab: every item name a pack reacts to, already applied to the item.
- **Item Models** tab: every custom item model from your packs, shown on a paper item.
- **Equippable** tab: custom armor and elytra from your packs, ready to wear.
- **Pack groups**: up to 256 more tabs that a pack defines, each with its own title, icon and items: armor,
  custom model data variants and item models.
- Updates when you change resource packs, even while you are in a world.
- Items from the tabs carry the name of their pack in their data, so you can tell which pack they come from.
- Empty tabs show a short note instead of staying blank.

## Requirements

- Minecraft 1.21.11
- Fabric Loader 0.19.5 or newer
- Fabric API

The mod works on the client only. Installing it on a server is not needed and has no effect.

## Installation

1. Install Fabric Loader for Minecraft 1.21.11.
2. Put Fabric API and ResourceManager into your `mods` folder.
3. Start the game.

## Commands

None.

## Configuration

None.

## Controls

Open the creative inventory. The four tabs (Custom Model Data, Custom Name, Item Models, Equippable) appear next
to the normal ones, followed by the group tabs if a pack defines any. Take an item with a click like any
other creative item. After you change resource packs the tabs and the search box update on their own.

## Armor files

The mod lists armor only from the `resourcemanager` namespace of your packs. An armor file lies at
`assets/resourcemanager/equipment/<name>.json`; folders inside `equipment` are allowed and have no meaning.

The type and the material go into the file itself, in an extra block next to the normal `layers`. The game
ignores it:

```json
{
  "resourcemanager": {
    "type": ["helmet", "leggings"],
    "material": ["leather", "iron"]
  },
  "layers": {}
}
```

- Types: `helmet`, `chestplate`, `leggings`, `boots`, `elytra`. Give one or a list.
- Materials: `leather`, `chainmail`, `copper`, `iron`, `gold`, `diamond`, `netherite`. Give one or a list. An
  elytra needs no material.
- Every pair of type and material becomes its own item in the tab.
- The armor model in the game is `resourcemanager:<name>`, for example `resourcemanager:anarch`.
- A custom icon: add an item definition with the same path, `assets/resourcemanager/items/<name>.json`.
- A custom equip sound: add a key with the path, for example `anarch`, to
  `assets/resourcemanager/sounds.json`.

## Group tabs

A file at `assets/resourcemanager/groups/<id>.json` adds a creative tab:

```json
{
  "name": "Food",
  "order": 100,
  "icon": { "item": "minecraft:apple", "custom_model_data": "Banana" },
  "items": ["bmc:custom_model_data/food/*", "resourcemanager:anarch"]
}
```

| Key | Required | Description |
|---|---|---|
| `name` | yes | Title of the tab |
| `order` | no | Whole number from `-1000000` to `1000000`, `0` by default; tabs go from the lowest to the highest, equal numbers by file name |
| `icon` | no | Either an item id such as `minecraft:iron_chestplate`, or an object with `item` and an optional `custom_model_data` text, which shows that variant of the item; `minecraft:paper` by default |
| `items` | yes | What goes into the tab, see below |

Each entry of `items` is one of these:

- An armor id, for example `resourcemanager:anarch`: every type and material of that armor.
- A model id, for example `bmc:custom_model_data/food/banana`: the item from the Custom Model Data or Item
  Models tab that shows this model. The model may be from any namespace.
- A model id ending with `*`, for example `bmc:custom_model_data/food/*`: every such item whose model id
  starts with the text before the `*`, including nested folders.

Up to 256 group tabs are shown. If two packs have the same file, the pack higher in the list wins.

## Privacy and safety

The mod only reads the resource packs you have enabled. It does not use the network, collects nothing and
writes no files. Items you take from the tabs contain the pack name as hidden data; on a server this data is
sent along with the item like any other item data.

## Troubleshooting

- **A tab is empty.** None of your enabled packs provides that kind of content. Check that the pack is enabled
  and that its item definitions are in the `items` folder.
- **My armor is missing.** Check that the file lies in the `resourcemanager` namespace and names a valid type and
  material. A broken file is reported in the game log as a warning.
- **My group tab is missing.** Check the game log: groups with no name, no entry that matches an armor or an
  item, or more than 256 groups are reported as warnings.
- **A pack's items are missing although it is enabled.** The pack may contain a damaged file. It is skipped
  and mentioned in the game log at debug level.

## License

All rights reserved.
