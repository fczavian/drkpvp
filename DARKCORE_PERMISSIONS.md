# DarkCore permissions • 1.0.0-rc1

Use LuckPerms on Paper. Grant nodes by verified UUID. The server checks effective permissions, so inherited grants and wildcards matter. A user with a staff role must finish staff verification. Keep the editor nodes restricted to trusted staff. They confer control over items used by everyone.

## Kit administration

| Permission | Default | Effect |
|---|---|---|
| darkcore.kiteditor.admin | false | Routes the editor NPC, hotbar and /kiteditor to global defaults. Allows creative inventory capture in a private room. Saving requires confirmation. |
| darkcore.kiteditor.reset | false | Additional permission required alongside admin for permanent deletion of saved layouts and codes. Alone it grants nothing. |

Grant both nodes for full kit administration. Staff rank alone does not enable capture. Anyone with a wildcard granting these nodes already has access. Avoid wildcards. Use the following from the console, replacing UUID with the verified account ID.

```text
lp user UUID permission set darkcore.kiteditor.admin true
lp user UUID permission set darkcore.kiteditor.reset true
lp user UUID permission check darkcore.kiteditor.admin
lp user UUID permission check darkcore.kiteditor.reset
```

Take a consistent backup of the DarkCore database before a reset. Choose a kit, edit your inventory, right-click Save Default and confirm replacement. The recommended cleanup applies only to that kit. The red glass in Official kits targets all kits. Either action requires the account's clickable chat confirmation followed by green glass in slot 6 of a nine-slot menu. Red in slot 3 cancels. The other seven slots contain tinted glass. The request lasts 30 seconds across both steps. Closing the menu does not delete anything. A confirmed reset clears personal layouts, slot selection and sharing records including offline players. It preserves official kits, ranks and statistics. Players can customize again.

## Stat recording

| Permission | Default | Effect when false |
|---|---|---|
| darkcore.stats.kills.count | true | Skip this killer’s future total and per-kit kills, kill-streak gains and associated period counters. |
| darkcore.stats.deaths.count | true | Skip this victim’s death counters. Dying still ends the active streak. |
| darkcore.stats.wins.count | true | Skip the winner’s win counters and win streak gains, including queue streaks. |
| darkcore.stats.losses.count | true | Skip loss counters. Losing still breaks a win streak. |

KDR and win rate derive from recorded inputs. Excluding deaths alone can inflate KDR. For a test administrator set all four nodes false. This does not erase past records or suppress the other player's independent counters. Anti-farming rules and penalties still apply. Clan war outcomes remain team records.

```text
lp user UUID permission set darkcore.stats.kills.count false
lp user UUID permission check darkcore.stats.kills.count
lp user UUID permission unset darkcore.stats.kills.count
```

Unset restores inheritance. Use an explicit true to override a group denial. Recheck after changing roles.

## Membership and moderation

All nodes below are ungranted by default. Membership and staff levels are evaluated separately, highest matching tier first.

| Node | Access |
|---|---|
| No rank | Naya Banda, one layout, party of 8, basic cosmetics, public modes, invited private play |
| darkpvp.rank.jigar | Clan creation, host Private FFA, 2 layouts, party of 12, 5 effects |
| darkpvp.rank.ustaad | Jigar benefits, 3 layouts, party of 16, 15 effects, flight, pet and win text |
| darkpvp.rank.baadshah | Ustaad benefits, 5 layouts, party of 24, 20 effects and join announcement |
| darkpvp.staff.helper | Reports, maintenance access, kick and mute up to 1 day |
| darkpvp.staff.mod | Helper access, freeze, vanish, history, unmute, mute up to 7 days, ban up to 14 days |
| darkpvp.staff.admin | Mod access, maintenance, unban, administration and bans up to 60 days |
| darkpvp.staff.owner | Highest staff level. Assigning the bundled owner group also grants a server-wide wildcard. |

Staff cannot moderate equal or higher roles. Configured ceilings may be stricter. Follow RANK_PERMISSIONS.md for staff enrollment before assigning a role. Use /darkcheck from console. Ordinary gameplay commands use state, privacy, party leadership and membership checks. There is no separate ranked queue, kill bypass, global confirmation bypass or public creative permission.
