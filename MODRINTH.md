# ResourceManager

See everything your resource packs change, right in the creative inventory. ResourceManager lists custom item
models, custom model data variants, renamed items and custom armor in four dedicated tabs, so you can find and
test them without digging through pack files.

## Features

- **Item Models** tab: every custom item model from your packs, shown on a paper item.
- **Custom Model Data** tab: every variant a pack selects by custom model data, already applied to the right
  item.
- **Custom Name** tab: every item name a pack reacts to, already applied to the item.
- **Equippable** tab: custom armor and elytra from your packs, ready to wear.
- Updates when you change resource packs, even while you are in a world.
- Items from the tabs carry the name of their pack in their data, so you can tell which pack they come from.
- Empty tabs show a short note instead of staying blank.

### Armor naming

Armor is recognised by the file name of its equipment asset: `name_materials_types`.

- Materials: `l` leather, `m` chainmail, `c` copper, `i` iron, `g` gold, `d` diamond, `n` netherite.
- Types: `h` helmet, `c` chestplate, `l` leggings, `b` boots, `e` elytra.

For example `anarch_i_c` is an iron chestplate, and `chaps_lig_hl` gives leather, iron and gold helmets and
leggings. Armor with other names is not listed.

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

Open the creative inventory. The four tabs appear next to the normal ones. Take an item with a click like any
other creative item. After you change resource packs the tabs update on their own.

## Privacy and safety

The mod only reads the resource packs you have enabled. It does not use the network, collects nothing and
writes no files. Items you take from the tabs contain the pack name as hidden data; on a server this data is
sent along with the item like any other item data.

## Troubleshooting

- **A tab is empty.** None of your enabled packs provides that kind of content. Check that the pack is enabled
  and that its item definitions are in the `items` folder.
- **My armor is missing.** Check the file name of the equipment asset against the scheme above.
- **The search box shows items of a pack I removed.** Known limitation. Reopen the creative inventory or
  restart the game.
- **A pack's items are missing although it is enabled.** The pack may contain a damaged file. It is skipped
  and mentioned in the game log at debug level.

## License

All rights reserved.
