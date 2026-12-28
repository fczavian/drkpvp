# DarkCore 0.4.2 • Existing arena migration

Stop Paper and back up the server before updating. Launch server.jar normally. Migration was tested with Java 25.0.5.1. Keep your proxy, forwarding secret, whitelist, player files and plugin databases.

1. Replace plugins/DarkCore.jar with the 0.4.2 JAR. Remove older duplicate DarkCore JARs from plugins.
2. Confirm level-name=Lobby and keep the existing Lobby folder. For Party, Duels, ClanWars, Editor, FFA and PrivateFFA, DarkCore moves each unmarked directory intact into darkcore-backup-<mode>-<id>/<mode> beside server.jar. It creates a fresh playable world from the JAR. Custom maps remain in the backups. Do not add marker files manually. Linked or already loaded arenas and invalid markers stop startup for safety.
3. Start Paper directly. Check for DarkCore v0.4.2 and seven mode worlds. Run darkcheck in the console on the empty server. Look for LOBBY FLOOR AND OFFLINE PODIUM PASS, DARKCHECK PASS and ASYNC CHECK PASS.
4. Join and try /spawn. Check the floor at X 0, Y 64, Z 0 and the leaderboard. Players stand at Y 65. Test reconnects and respawning. Check that missing player skins leave a default NPC with the correct label.

The recovery structure fills air in the standard lobby floor and decorations from Y 63 upward when floor blocks are missing. A 5×5 spawn pad and two blocks of headroom are reserved. Custom builds in that footprint may change. For a pristine lobby restore the bundled Lobby/region from the matching release while stopped, keeping a backup of your previous regions. Do not replace playerdata.

The podium reads signed textures from local online profiles when updating a caption. Offline players and profiles without signed textures use the default skin. No username lookup runs in the leaderboard task.
