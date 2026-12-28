# World files in 0.2.0

Open [server/worlds](server/worlds) for the 190 complete Anvil masters. Every directory contains level.dat and four region files. Use the [lobby](server/worlds/Lobby-0-false), [editor](server/worlds/Editor-0-false), [UHC](server/worlds/UHC-0-false) and [sand FFA](server/worlds/Sand-17-true) as starting points. All files target Minecraft Java 1.21.11, DataVersion 4671. Use copies for external inspection. DarkCore and FancyNpcs supply menu actions, live holograms, NPCs and rank previews on Paper.

The name consists of the kit key, zero-based design number and FFA flag. Each of 17 duel kits has ten designs. Party and war sessions have independent instances. Public and private FFA use the same immutable master for each mode and different live copies. The extra sand map uses the Anchor kit. Runtime copies use server/dark_<uuid>. Restart never hands an old instance to a new match. Keep server/worlds and server/worlds.sha256 together. server/world is the Paper bootstrap world.

| ID | Duel | FFA |
|---|---|---|
|0|Obsidian Court|Blade Square|
|1|Crimson Crater|Split Oak|
|2|Void Bridge|Hammer Rise|
|3|Ashen Temple|Pike Road|
|4|Violet Foundry|Storm Run|
|5|Eclipse Garden|Night Wings|
|6|Shard Basin|Nether Well|
|7|Raven Keep|Diamond Baths|
|8|Ember Rail|Broken Village|
|9|Moon Dial|Prism Flats|
|10–17| |Rift Plain, Deep Quarry, Switchyard, Arrow Vale, Golden Grove, Iron Ring, Last Disc, Dune Fault|

The lobby has gilded archways, stained-glass towers, amethyst rings, obsidian lighting and illuminated routes. Arena detail stays along the perimeter. The maps share a procedural architectural style and kit-specific floor, height and lane geometry. NPCs and decorative podium figures appear only on the running server.

## Editing and verification

Use /dadmin → Duel arenas for a named logical clone, minX minZ maxX maxZ corners, enablement, inspection, per-kit access and confirmed deletion of copies. Clones share base terrain. Original masters are protected. The rectangle must include the central 17×17 area and is clamped to each kit's barriers. The custom bounds restrict movement, teleports, building and fluid spread. Physical perimeter blocks remain on the master perimeter.

Edit offline on a copy for terrain changes, keep chunk coverage and safety boundaries, then run python3 check_worlds.py --index after reviewing the diff. Restart to discard warmed copies. For a complete procedural rebuild use worlds.py with numpy and nbtlib, world-base.dat and the matching server/plugins/DarkCore/templates/*.bin. This overwrites authored regions. Follow with the index step. A normal install requires neither Python package. Use python3 check_worlds.py to check 7,926 chunks, coordinates, data versions and hashes without changing anything.
