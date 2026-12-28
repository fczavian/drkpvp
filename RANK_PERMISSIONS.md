# LuckPerms groups

DarkCore reads the highest matching tier. Each group has one positive permission. The default group is automatic and receives all basic combat modes, editor access, guide, party creation, stats and settings. No combat bonuses.

| Group | Node | Meaning |
|---|---|---|
| default / Naya Banda | none | One layout, party of eight, one particle option |
| jigar | darkpvp.rank.jigar | Create clans, private FFA, two layouts, party of 12, five effects |
| ustaad | darkpvp.rank.ustaad | Jigar features, three layouts, party of 16, fifteen effects, flight, display pet and win text |
| baadshah | darkpvp.rank.baadshah | Ustaad features, five layouts, party of 24, twenty effects and join announcement |
| helper | darkpvp.staff.helper | Receive reports, maintenance access, kick and mute up to one day |
| mod | darkpvp.staff.mod | Helper features, freeze, vanish, history, unmute, seven-day mute and fourteen-day ban |
| admin | darkpvp.staff.admin | Mod features, unban, maintenance, /dadmin, sixty-day ban |
| owner | darkpvp.staff.owner and * | Administrative access including other plugins. Wildcard also grants paid permissions and combat bypasses. Never test as owner. |

Use the console after verified login. Run `lp user <uuid> parent add jigar` or `lp user <uuid> parent add helper`. Use `parent remove` to revoke. Keep staff roles separate from ranks. Give owner only to a secured and verified account. Never use OP for normal players. Commands to recreate groups on an empty database are in permissions.txt. Do not rerun them on a customized database.
