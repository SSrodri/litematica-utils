# Litematica Utils

Building helpers for [Litematica](https://github.com/sakura-ryoko/litematica) on Minecraft 26.2 (Fabric, client only).

| Option | Default key | What it does |
|---|---|---|
| `breakGuard` | J | Stops you from breaking blocks that already match the schematic |
| `placeGuard` | K | Stops you from placing the wrong block, or the right one in the wrong direction |
| `highlightMissingItem` | | Highlights the right item for 3 seconds in the inventory when it is not in the hotbar |
| `safePickBlock` | | Picking a schematic block in survival only selects a hotbar slot |
| `highlightHeldBlock` | | Outlines the nearby gaps where the block in your hand goes |
| `buildProgress` | | Shows how much of the layer and of the schematic is built |
| `layerDoneMessage` | | Shows a message when a layer is finished |
| `lowMaterialWarning` | | Warns when the block in your hand is running out |
| `chestContents` | | Remembers which materials are in the chests you opened |

Press **M + U** to open the settings.

The mod never clicks, places or moves items for you. It only stops your own actions and shows information. Servers have
their own rules about Litematica and similar mods, so check them first.

## Requirements

Fabric Loader, Fabric API, Litematica 0.28.9 and MaLiLib 0.29.7, all for Minecraft 26.2.

## Building

Java 25 is needed. Copy these two files, which are not part of this repository, into `libs/`:

- `litematica-fabric-26.2-0.28.9.jar`
- `malilib-fabric-26.2-0.29.7.jar`

Then run `./gradlew build`. The jar is written to `build/libs/`.

The game tests start a real client. Choose a suite with the `BREAK_GUARD_TEST` variable (`break`, `place` or `helpers`)
and run `./gradlew runClientGameTest`.

## License

CC0-1.0
