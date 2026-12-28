# World files in 0.4.1

[server](server) contains seven Minecraft Java 1.21.11 Anvil worlds. Lobby is the default spawn. Editor holds private kit sessions. Duels hosts every ranked, unranked and direct duel. Party hosts party fights. ClanWars hosts wars. FFA and PrivateFFA separate public and private fights.

Duels, Party and ClanWars each hold 170 arenas. FFA and PrivateFFA each hold 18. The 190 .bin files are terrain templates. For each mode, sort the corresponding template filenames alphabetically with case preserved. Starting at index n = 0, centers are X = 256 + 1024 × (n % 128), Z = 256 + 1024 × floor(n / 128). Lobby uses (0, 0). A new round or duplicate selection gets fresh coordinates in the same world. Server restarts rebuild the arena grid. Repeated layouts use Terrain.java, so keep generator changes in sync with offline edits.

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

Edit offline on a copy for terrain changes, keep chunk coverage and safety boundaries, then run python3 check_worlds.py --index after reviewing the diff. Rebuild DarkCore.jar from clean source after any changes. Its embedded regions overwrite the six marked arena worlds on every startup. Never rebuild from a running instance. For a complete procedural rebuild use worlds.py with numpy and nbtlib, world-base.dat and the matching server/plugins/DarkCore/templates/*.bin. This overwrites authored regions. Follow with the index step. A normal install requires neither Python package. Use python3 check_worlds.py to check 22,512 chunks, coordinates, data versions and hashes without changing anything.
