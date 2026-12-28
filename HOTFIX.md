# Moon Court • DarkCore 0.6.0

This update changes the plugin and TAB styling. Existing Moon Court servers keep their worlds. The queue tracks per-kit win streaks from this version onward. The previous Elo records are retained offline. Membership ranks remain in place.

## Existing server
1. Stop Paper. Back up Lobby, plugins/DarkCore.jar, plugins/TAB and any custom settings.
2. Extract the update ZIP in the directory containing server.jar. It replaces DarkCore.jar and the TAB config, groups and animation files. Keep your existing player databases, kits, proxy settings and secrets. Remove duplicate copies of DarkCore from plugins.
3. Keep level-name=Lobby. Start server.jar normally. The stock 0.4.2 lobby is recognized by the old arch, central path and lamp. The upgrade removes matching old decorative blocks and installs Moon Court. Allow a few extra seconds on first startup. Keep the backup if you have customized any of those blocks. Empty lobbies are repaired automatically. A custom lobby with an intact floor may skip migration. To install the exact map in that case, stop Paper, back up the old Lobby/region folder and replace it with server/Lobby/region from the worlds download. Keep Lobby/playerdata.
4. Check the console for “Moon Court ready with 16 native lobby hosts”. On an empty server run darkcheck. Look for MOON COURT PASS, DARKCHECK PASS and ASYNC CHECK PASS.
5. Join with a Minecraft Java 1.21.11 client. Check /spawn at X 0.5 Y 65 Z -5.5, facing the golden crescent. Test the five stations, the guide at your right, and the rank mirrors on your left. Turn around for rankings.

## Navigating
The iron sword opens duels. The gold sword opens the single queue. Pick a kit and use the red dye or /leave to cancel. The axe offers public and private FFA. The central chest opens party controls. The head, compass and comparator open your profile, guide and tools. Find the kit editor and settings under Tools. In a party the five shortcuts are invite, fights, members, party settings and leave.

The main stage shows participation counts. The rear boards show top kills and rotating clan, player and kit rankings. Native mannequins and text displays run in Paper. Signed skins use available local player profiles. Older clients may need a protocol translation fallback.

Unmarked arena folders still move intact into darkcore-backup-* beside server.jar. The six marked arena worlds reset at startup. Keep any custom arena edits outside disposable worlds.
