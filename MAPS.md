# World files in 1.0.0-rc1

[server](server) contains seven Minecraft Java 1.21.11 Anvil worlds. Lobby is the default spawn. Editor holds private kit sessions. Duels hosts every queued and direct duel. Party hosts party fights. ClanWars hosts wars. FFA and PrivateFFA separate public and private fights.

Duels, Party and ClanWars each hold 170 arenas. FFA and PrivateFFA each hold 18. The 190 .bin files are terrain templates. For each mode, sort the corresponding template filenames alphabetically with case preserved. Starting at index n = 0, centers are X = 256 + 1024 × (n % 128), Z = 256 + 1024 × floor(n / 128). Lobby uses (0, 0). A new round reserves a separate clean slot. Retired arenas are compared against the material template, repaired and checked again before reuse. The allocation limit is one master plus 32 extra slots per design and mode. Failed checks quarantine a slot until restart. Server restarts rebuild the arena grid. Repeated layouts use Terrain.java, so keep generator changes in sync with offline edits.

| ID | Duel | FFA |
|---|---|---|
|0|Obsidian Court|King’s Meadow|
|1|Crimson Crater|Timberfall|
|2|Void Bridge|Skyreach|
|3|Ashen Temple|High Plains|
|4|Violet Foundry|Storm Citadel|
|5|Eclipse Garden|Cloudbreak|
|6|Shard Basin|Greenvale|
|7|Raven Keep|Azure Gardens|
|8|Ember Rail|Oakridge|
|9|Moon Dial|Fractured Basin|
|10–17| |Netherfall, Frontier Valley, Ironworks, Autumn Fields, Golden Orchard, Night District, Lotus Ring, Sunken Oasis|

Moon Court is a timber bridge plaza framed by cherry trees, copper roofs and a gold crescent. The lobby geometry comes from court.py through worlds.py. The JAR includes the recovery structure and legacy geometry for migration. Rebuild the JAR after regenerating the map.

## Editing and verification

Use /dadmin → Duel arenas for a named logical clone, minX minZ maxX maxZ corners, enablement, inspection, per-kit access and confirmed deletion of copies. Clones share base terrain. Original masters are protected. The rectangle must include the central 17×17 area and is clamped to each kit's barriers. The custom bounds restrict movement, teleports, building and fluid spread. Physical perimeter blocks remain on the master perimeter.

Edit offline on a copy for terrain changes, keep chunk coverage and safety boundaries, then run python3 check_worlds.py --index after reviewing the diff. Rebuild DarkCore.jar from clean source after any changes. Its embedded regions overwrite the six marked arena worlds on every startup. Never rebuild from a running instance. For a complete procedural rebuild run scenery.py then worlds.py with numpy and nbtlib, world-base.dat and the matching server/plugins/DarkCore/templates/*.bin. This overwrites authored regions. Follow with the index step. A normal install requires neither Python package. Use python3 check_worlds.py to check 22,588 chunks, coordinates, data versions and hashes without changing anything.
