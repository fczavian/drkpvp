# Dark PvP 1.0.0-rc1 • upgrade from 0.6

Stop Paper and back up the full instance, including plugins/DarkCore, Lobby, all worlds and LuckPerms. Use a private staging copy first. Replace plugins/DarkCore.jar. Merge the three supplied TAB files if you have custom formatting. Keep your current kits.yml, config.yml, database, keys, proxy settings, whitelist and groups. Add spawn-duel-radius to plugins/DarkCore/config.yml if desired. Default 12, range 1 through 24. Keep level-name=Lobby. Run the normal Paper JAR directly with java -jar server.jar nogui. No startup script is required.

On boot the plugin rebuilds six managed arena worlds from the JAR. Changes made inside those marked folders are disposable. Known stock terrain snapshots are backed up as .pre-rc before migration. Unknown snapshots stop startup. Inspect them before replacing them. Lobby and player databases are separate. Run darkcheck from console with no players online and check for verified UHC recycling after cleanup.

## What to try

- Queue is on the old Duels pedestal. Duels is opposite Guide near spawn. Both players must be eligible and inside the spawn circle, Y 64–69 and within four blocks with line of sight for direct right-click. No Shift needed. The sword, NPC and /duel remain independent lobby entry points.
- Slots 1, 2, 3, 5, 7, 8 and 9 give Duels, Queue, public FFA, Party, Kit Editor, Profile and Navigator. Private FFA hosting requires Jigar or higher.
- Use /kiteditor. In Crystal, Anchor, Mace and Spear take items from Supplies, drop unwanted items to discard, hold gear and right-click Anvil to apply a compatible book. Refilling the shelf keeps your inventory. All splash potions use vanilla long fire resistance or strong speed and strength. The anvil costs no XP. Equipment still follows vanilla compatibility. These four modes allow custom gear in matches. Review balance with players.
- Read DARKCORE_PERMISSIONS.md before granting admin access. Back up before either reset. No saved layouts or codes are automatically cleared during the upgrade.
- For rollback stop Paper and restore the matching backup as a unit. Do not launch an older plugin against migrated templates or new layouts.
