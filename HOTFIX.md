# DarkCore 0.4.1 • Void lobby and NPC skin repair

Stop Paper and back up the server before updating. Use Java 21 and a normal server.jar launch. Keep your proxy, forwarding secret, whitelist, player files and plugin databases.

1. Replace plugins/DarkCore.jar with the 0.4.1 JAR. Remove older duplicate DarkCore JARs from plugins.
2. Confirm level-name=Lobby in server.properties and keep the existing Lobby folder. If upgrading from 0.3.0, move any unmarked Duels, Party, ClanWars, Editor, FFA and PrivateFFA folders beside server.jar into a backup outside the server. Do not mark these folders manually. DarkCore refuses to erase unmanaged worlds. Missing arena folders are rebuilt automatically.
3. Start Paper directly. Check for DarkCore v0.4.1 and seven mode worlds. Run darkcheck in the console on the empty server. Look for LOBBY FLOOR AND OFFLINE PODIUM PASS, DARKCHECK PASS and ASYNC CHECK PASS.
4. Join and try /spawn. Check the floor at X 0, Y 64, Z 0 and the leaderboard. Players stand at Y 65. Test reconnects and respawning. Check that missing player skins leave a default NPC with the correct label.

The recovery structure fills air in the standard lobby floor and decorations from Y 63 upward when floor blocks are missing. A 5×5 spawn pad and two blocks of headroom are reserved. Custom builds in that footprint may change. For a pristine lobby restore the bundled Lobby/region from the matching release while stopped, keeping a backup of your previous regions. Do not replace playerdata.

The podium reads signed textures from local online profiles when updating a caption. Offline players and profiles without signed textures use the default skin. No username lookup runs in the leaderboard task.
