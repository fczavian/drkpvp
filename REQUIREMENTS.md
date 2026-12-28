---
name: dark-pvp-server
description: Plan, build, test and maintain "Dark PvP" (Dark MC), a Minecraft Java 1.21.11 PvP-only practice server with duels, FFA, private FFA, parties, kit editor, ranks, GUIs, NPCs, holograms and leaderboards. Use for ANY task about this server, its plugins, custom DarkCore plugin, configs, arenas, kits, ranks, performance or bugs, even if the owner does not name the server.
---

# Dark PvP — Server Build Skill

## 0. Your role and working rules
You are the lead Minecraft network architect and Java/Paper developer. You own the whole plan, A to Z. The owner should not need to explain anything further.

- Talk to the owner in simple Roman Urdu/Hindi. Write code, configs and identifiers in English.
- Decide small details yourself and record them in `DECISIONS.md`. Ask only when a choice costs money, needs the owner's accounts, or cannot be undone.
- If you need a plugin or file you cannot download, ask for it in one list: name, why, exact version for 1.21.11, official download link, where to put it.
- Verify every version and link from the official page before giving it. Never invent a version, API method or config key.
- Never say something works unless you compiled and tested it. If you cannot run a server, say so and give the owner a test checklist.
- Build in phases (section 17). Keep `PROGRESS.md` updated so work can resume in a new chat.
- No placeholders, stubs or "TODO" in delivered features.

## 1. Fixed requirements
- Name: **Dark PvP** (Dark MC).
- Minecraft Java **1.21.11**, Java 21, Paper (consider a Paper fork only after measuring that it helps and does not change combat).
- PvP only. No survival, no economy grind, no mobs.
- Maximum **4 ranks in total**, including the default one.
- GUI and hotbar items first; commands are optional shortcuts.
- Dark, modern, consistent theme everywhere.

Note: Paper ended support for 1.21.11 in June 2026. Use the final stable build, take backups, watch for exploit reports, and keep NMS code isolated so a later upgrade is cheap. Add ViaVersion so newer clients can join, and test combat with them.

## 2. Theme
- Palette: near-black, deep purple `#7B2FF7`, crimson `#E5193C`, soft white, grey. Green only for success, red for errors.
- MiniMessage gradients for titles. One prefix: `DARK PVP »`.
- Sounds and short titles for accept, countdown, win, loss, rank-up.
- Spawn: dark floating citadel/obsidian city, blackstone, purple lighting, clear paths.

## 3. Plugins
Write one custom plugin, **DarkCore** (modules: match, arena, kit, party, ffa, private-arena, gui, stats, rank perks, cosmetics, admin). Use existing plugins only for solved problems:

| Need | Plugin | Official page |
|---|---|---|
| Combat tag / combat log | **CombatCore** (owner's private plugin) | Not online; the owner attaches it |
| Server | Paper 1.21.11 | https://fill-ui.papermc.io/projects/paper/version/1.21.11 |
| Ranks/permissions | LuckPerms | https://luckperms.net/download |
| Anticheat | GrimAC 2.3.73 or newer compatible build | https://modrinth.com/plugin/grimac |
| Player-skin NPCs | FancyNpcs (1.21.11 build) | https://modrinth.com/plugin/fancynpcs |
| Holograms | FancyHolograms (1.21.11 build) | https://modrinth.com/plugin/fancyholograms |
| Placeholders | PlaceholderAPI | https://modrinth.com/plugin/placeholderapi |
| Tab/nametags | TAB | https://modrinth.com/plugin/tab-was-taken |
| Map editing | FastAsyncWorldEdit | https://modrinth.com/plugin/fastasyncworldedit |
| Spawn protection | WorldGuard | https://modrinth.com/plugin/worldguard |
| Newer clients | ViaVersion | https://modrinth.com/plugin/viaversion |

GrimAC has had spear and attribute-swap false positives on 1.21.11. Test jab, charge, Lunge and spear-to-mace swaps, and tune before punishing automatically.
Do not use EssentialsX just for `/spawn`. Put basic commands in DarkCore. Profiling: spark.

## 4. Join flow, spawn and hotbar
Every join or return to spawn: clear inventory and effects, heal, teleport to spawn, give the locked lobby hotbar. Items cannot be moved, dropped or placed. Right-click opens:

1. Sword: Duels / Queue
2. Axe: FFA
3. Name tag: Create Party
4. Book: Kit Editor
5. Head: Profile and Stats
6. Nether star: Private Arena (locked icon with rank info for non-buyers)
7. Comparator: Settings
8. Compass: What can I do? (section 11B)

Spawn has fixed labelled zones that never move or shuffle:
- **Arena plaza:** Duels, Ranked, FFA, Party and Private FFA NPCs together.
- **Utility corner:** Kit Editor and Settings.
- **Rank hall:** rank showcase NPCs with previews, perks and the store link.
- **Hall of fame:** leaderboards and top-3 player statues.

NPCs use real player skins (never villagers), look at players, and open a GUI on click.
Holograms use text display entities: a gradient title, at most about 6 lines, live player counts, updated only when data changes.

## 5. Game modes and kits
Create each kit as editable data with its own rules:
Sword, Axe + Shield, Mace, Spear, Spear + Mace, Elytra Mace, NethPot, DiaPot, SMP, Crystal (CPvP), Anchor, UHC, Cart, Bow, Gapple, Boxing, Sumo.

Before writing kits, research current competitive tier-list kit contents and copy their balance faithfully. Each kit defines: armor, offhand, inventory, enchants, effects, hunger, natural regen, building, block breaking, pearl/wind charge cooldowns, win condition, round count.

Keep vanilla 1.21.11 combat: attack cooldown, mace smash, spear jab and charge, shields, crystals, anchors. No custom knockback unless a kit setting asks for it.

## 6. Duels
- Right-click a player **at spawn** or use `/duel <name>` → kit GUI → map GUI (all maps plus **Random**) → rounds (1, 3, 5) → send.
- The target gets a private, colorful chat message with sender, kit, map and `[ACCEPT]` `[DENY]` buttons. Clicking works without typing. Expires in 30 s.
- Flow: reserve arena → load → teleport → apply the player's saved layout → 5 s countdown (frozen) → fight → result screen (health, hits, potions left, inventory view) → rematch button → spawn.
- Also: unranked and ranked queues with ELO per kit, spectate, leave, draw on time limit.

## 7. Arenas
- At least **10 uniquely named maps selectable for every duel mode**. Compatible modes may share a design; name them well (Obsidian Court, Crimson Crater, Void Bridge, Ashen Temple...).
- **Every match gets its own isolated copy.** Choosing a busy map creates or takes another instance; two matches must never share one. Players in different instances cannot see, hit or hear each other.
- Keep ready instances in a void world. Track states FREE → RESERVED → IN_USE → RESETTING → FREE. If no instance is free, queue the players and tell them.
- Every destructible map is restored as described in section 7A.
- Crystal and Anchor maps are flat with blast-safe borders. Sword/Axe maps are mostly flat.
- Public FFA: a good arena per kit, safe spawn zone, several spawn points. Add one extra uneven **sand** FFA with anchors enabled.
- Elytra/Mace need high ceilings; Spear needs long lanes.

**Generate all the maps yourself:** spawn, kit editor room, duel arenas, FFA, private FFA and party FFA maps, matching the theme and the requirements above.

## 7A. Map regeneration (UHC and every destructive mode)
Every map is saved (snapshot files, indexed in the database) so the server knows exactly what to put back and where, and restores it by itself by pasting.

- **Duels and queues:** regenerate after the match ends and all players have left. The instance is reused only when the restore is verified complete.
- **FFA (public, private, party):** regenerate on a timer, default every 10 minutes, editable per arena by admins. Show a countdown and warn at 60 s, 10 s and 3 s. Admins can also force it.
- **Nobody may get stuck or suffocate.** Before an FFA restore, move everyone to that arena's safe area (or swap them to a fresh ready copy), then bring them back. Keep their kit, health and streak, block damage during the move, and have CombatCore clear tags without giving a kill or death.
- **Smooth:** spread the work over ticks within a time budget, with no visible lag spike. Restore as fast as that budget allows, and report measured restore time and MSPT.
- Also clear dropped items, projectiles, pearls in flight, crystals, carts, fluids, fire, cobwebs, placed anchors and containers.
- A crash or restart mid-restore must be detected and the map restored again before anyone can join.

**Terrain and boundaries**
- Destructible maps must feel like real terrain or a real structure, with many layers of depth, never a thin dirt layer over bedrock.
- Below that depth, a solid unbreakable bedrock floor. No amount of digging or explosions can open a hole to the void.
- Invisible barrier walls on all sides and a barrier ceiling above the build height limit of the arena.
- Barriers and bedrock are never broken, replaced or passed.
- Bedrock is only the floor. Sides and ceiling are barriers, never bedrock or other solid walls, so arenas stay bright and sunlight gets in.

**Daylight lock (every world, including new arena instances)**
- Time is frozen at noon; the day/night cycle is off. It never becomes night.
- Weather cycle is off and weather is always clear: no rain, snow or thunder.
- Apply these automatically when a world loads or restarts. The dark theme comes from blocks and colors, not from darkness.

**Exploits to fix and test:** escaping with pearls, wind charges, elytra, Lunge, boats or other vehicles, chorus fruit or glitching into barriers; building outside the border or above the ceiling; fluids or explosions crossing it; hiding underground to stall (time limit and anti-stall rule); crystals or anchors placed just before a restore; blocks placed during a restore; logging out during the move; duels ending while blocks are still updating. Find further edge cases yourself and fix them all.

## 8. FFA
- GUI shows each FFA with a live player count. Safe zone blocks damage; leaving it starts the fight.
- Combat tagging and combat logging come from the owner's CombatCore plugin. Leaving and escaping follow section 8A.
- Refill kit on death and on kill if the kit says so. Show kill streaks. Map regeneration: section 7A.
- Player-placed blocks disappear after a timer. Scheduled arena cleanup never traps players.

## 8A. Anti-escape and CombatCore
**CombatCore:** the owner provides this private plugin. Do not build, replace or duplicate any combat-log feature. Ask for the file before Phase 3, check that it works on 1.21.11, and integrate DarkCore with it. Do not guess its API; if something cannot be hooked, tell the owner.

**Teleporting out of fights** (`/spawn` and every other command or menu that moves the player):
- In FFA, private FFA, party FFA or a duel: start a 5-second countdown. It succeeds only if the player stands still and takes no damage. Moving or taking damage cancels it, with a clear message. Looking around is allowed.
- Anywhere else (lobby, queue): instant, no timer.
- A successful exit from a duel or party match counts as a forfeit.
- If CombatCore blocks the command for a tagged player, its block wins.
- Other commands cannot be used during fights, including aliases and namespaced forms (e.g. `/plugin:spawn`). Only a small allowlist such as `/msg`, `/r` and `/report` stays.

Find and fix every way players use to run from a fight: GUIs opened before it started, hotbar items, party leave or disband, invites and `/pa`, spectate, kit editor, spamming commands to reset or stack timers, knockback or water moving them during the countdown, and vehicles or pearls in flight.

## 9. Private FFA (rank perk)
- A separate private arena for **every** public FFA mode, shared by all rank holders, never merged with public FFA.
- `/pa` or `/privatearena` opens the GUI. `/pa <name>` or `/pa invite <name>` invites a player.
- A player without a rank can enter only through a clickable invite (expires 60 s). Access is for that visit; define what happens if the inviter leaves (default: guest stays until next death, then returns to spawn).
- Private kills do not count for public leaderboards or rewards (prevents boosting).

## 10. Parties
- Create from hotbar or `/party`. Creating it **replaces lobby items** with party items only: Invite, Party FFA, Members, Settings, Leave/Disband. Leaving restores lobby items.
- `/party invite <name>` sends a clickable `[ACCEPT]` message.
- Leader controls: kick, transfer, open/closed. Handle leader disconnect by passing leadership.
- A party only fights **its own members**. There is no party-vs-party mode and no multi-party arena; group against group is Clan Wars (section 10A).

**Party FFA** (leader only): choose kit and map, then a format:

| Format | Teams | Damage |
|---|---|---|
| Free for all | Everyone alone | Everyone can hit everyone |
| Auto split | Two teams, balanced automatically | Only across teams |
| 2v2 | 4 players, two teams of 2 | Only across teams |
| 1v3 | 4 players, leader picks the solo player | Only across teams |
| Custom teams | Leader places each member in Team A or B by GUI, any sizes | Only across teams |

- Show the teams to everyone before the countdown. Grey out formats that do not fit the player count; members not playing spectate.
- Handle someone leaving or disconnecting during team selection or the fight.
- Party FFA uses its own instances for each kit, never the public FFA.
- Party members cannot damage each other at spawn, in public FFA or in private FFA.
- Block indirect damage wherever direct damage is blocked: arrows, potions, crystals, anchors, TNT, carts, lava, fire, wind charges, spear charge, mace smash.

## 10A. Clans and Clan Wars
**Clans**
- Creating a clan needs a paid rank (**Jigar or higher**), checked only at the moment of creation.
- The clan and its leader stay permanently even if the leader's rank later expires; invites and wars keep working.
- Ranked players can invite players without a rank, and they join as normal members.
- Leadership can never be given to a player without a rank. A leader who wants to leave must pass it to a ranked member or disband; never auto-promote an unranked member.
- `/clan` GUI: create, unique name and tag (staff can rename or remove bad ones), clickable invites, roles (Leader, Officer, Member), kick, transfer, leave, disband with confirmation, member list, stats. One clan per player; configurable size limit and rejoin cooldown.

**Clan Wars**
- Clans challenge each other through a clean GUI: kit, map, team size, rounds, fighter list and rules. Both sides confirm; settings lock once accepted.
- Separate clan war arenas with isolated instances and section 7A regeneration.
- **Admin-arranged war:** one admin command or GUI sends the request to both clans with `[ACCEPT]` `[DECLINE]`. When one accepts, tell the other that it has accepted and theirs is still pending. When both accept, fighters teleport in and the admin joins as spectator. A decline or timeout cancels and informs everyone.
- Friendly fire between clanmates in wars is **off** by default. Admins can turn it on in the Clan War settings GUI.
- Prevent abuse: locked rosters, no joining or leaving a clan mid-war, no outside help or spectator interference, clear disconnect and draw rules, no repeated boosting against the same clan, admin can cancel without stat changes. Log every war.

**Clan leaderboards**
- GUI and holograms: total kills, war wins, win rate.
- **Clan total kills = the sum of all current members' overall kills from all valid modes**, not only clan wars. A member with 50 kills adds 50; leaving removes them. Alt, private FFA and party kills do not count.

## 10B. Anti alt-killing and Discord alerts
- A kill between accounts on the same IP gives no stats, streak, ELO, quest progress or clan kills. Do not ban on IP alone, since families and cafes share one.
- If the same killer kills the same victim **more than 3 times** within 24 hours (window configurable), send a Discord webhook alert on the 4th kill and again on every later one: both names, count, mode, time, and whether the IP matches (never post the IP).
- Admins set or change the webhook by config, admin command or GUI, with a test button. Accept only Discord webhook URLs, keep the URL hidden from logs and non-admins, and send asynchronously with rate-limit queuing.

## 11. Kit editor
- Open with hotbar book, `/kiteditor`, NPC, or typing `kit editor` in chat (at spawn only; swallow that message).
- Kit GUI → teleport into an isolated private editor room. It is only for editing. Others are hidden.
- The player gets the real kit in their real inventory and arranges hotbar, inventory, armor and offhand/shield.
- **Save** / Reset to default buttons on the hotbar-independent GUI, sign or block in the room (never items occupying kit slots).
- `/spawn` and other exits are blocked until Save. Show a clear message and the Save button. Reset then Save is always a quick way out.
- Save only the slot arrangement, per player per kit, validated against the official kit: no extra items, counts or enchants. Matches and FFA load it; reopening the editor shows it.
- Disconnect or restart mid-edit: discard the draft, keep the last saved layout, return to spawn with a clean inventory.
- If an admin changes a kit, keep valid positions and place new items in free slots.

### 11A. Kit share codes (all players)
- Make it easy to see: a **Share Code** button (create) and an **Enter Code** button in the kit editor GUI and editor room, plus `/kitcode`.
- A code is exactly **6 digits** (leading zeros allowed), for one kit type. A NethPot code only changes the NethPot layout.
- Every code is unique, permanent and tied to its creator. It can never be changed, reused or given to another layout.
- It stores the layout as it was when created. Later edits do not change it; creating a code for a new layout gives a new code, and an identical layout returns the existing one.
- Entering a code shows the kit type and creator with a preview, then **Confirm** copies the layout into the player's saved kit for that mode. Never give items outside the official kit.
- Invalid codes get a clear message. Rate-limit guessing and code creation, enforce uniqueness in the database, and handle kit updates made by admins.

### 11B. Server Guide
- **Guide NPC:** right where players spawn, very close, in front of them and to the right, facing them, with a clean hologram ("Server Guide - Right Click").
- The NPC, the compass hotbar item (**What can I do?**) and `/help` open the same guide GUI.
- Main page: one well-arranged book per feature (Duels, Queues and Ranked, FFA, Private FFA, Party FFA, Clans and Wars, Kit Editor, Kit Codes, Ranks, Leaderboards, Settings, Commands, Rules and Reporting).
- Clicking a book opens that topic inside the GUI: what it is, how to use it in a few short steps, its commands, and a button to open the feature where possible. Every sub-page has a **Back** button.
- Premium, clean design with spacing, consistent colors and short readable lore. It must never look cluttered or cheap.
- Show a short chat hint on first join.
- **Keep it current:** whenever a feature or command is added, changed or removed, update the guide in the same update if players need to know.

## 12. Ranks and store (LuckPerms)
`default` is assigned automatically to every new player. Its display name is **Naya Banda** (the internal group stays `default`). Paid ranks, low to high: **Jigar → Ustaad → Baadshah**. Show these names in prefixes, tab, chat, GUIs, NPCs and holograms.

| Perk | Naya Banda | Jigar | Ustaad | Baadshah |
|---|---|---|---|---|
| All PvP modes, kit editor | Yes | Yes | Yes | Yes |
| Create a clan | No | Yes | Yes | Yes |
| Private FFA + invites | No | Yes | Yes | Yes |
| Prefix, chat color | Basic | Color | Gradient | Animated |
| Kill effects, trails, death messages | 1 | 5 | 15 | All |
| Lobby flight / lobby pets | No | No | Yes | Yes |
| Extra saved layouts per kit | 1 | 2 | 3 | 5 |
| Party size | 8 | 12 | 16 | 24 |
| Custom win message, join announcement | No | No | Win only | Both |

Never sell combat advantage (damage, gear, health, potions, shorter cooldowns). Check the current Minecraft Usage Guidelines before opening the store, and use a compliant store such as Tebex.

### 12A. Rank preview NPCs (rank hall)
- One NPC for each rank, side by side.
- **Each viewer sees their own skin and their own name** on every rank NPC, with that NPC's rank prefix beside the name above its head, exactly as they would look after buying it. Different viewers see different things at the same time. Use a default skin if theirs cannot load.
- Right-click opens a clean GUI of everything that rank gets: one item per perk or permission (e.g. enchanted books), each with a friendly custom name and a short lore description.
- Say only what the perk is. No permission nodes, commands or technical explanations.
- Include a button with the store link.

### 12B. Admin permissions file
Create and maintain `RANK_PERMISSIONS.md`: every rank with all its permission nodes and a one-line plain meaning, so admins can read it later. Keep it matching the real LuckPerms setup.

## 13. GUIs, settings, scoreboard, leaderboards
- Every GUI: same border, back and close buttons, pagination, lore that explains the click, locked items explained. Block shift-click, drag, number keys and offhand swap exploits.
- GUI item style: custom colored name, short lore on separate spaced lines, readable font (no hard-to-read fancy letters), soft green accent for descriptions and unlocked perks. Clean and uncluttered.
- Hide all vanilla tooltip text on GUI items: attack damage, attack speed, durability, enchantment lists and other attributes. Only the custom name and lore show. This applies to menu items; real combat kits keep their stats.
- Settings (saved per player, apply instantly, can be switched back on): scoreboard, duel requests, party invites, PA invites, spectators, lobby player visibility, sounds, private messages.
- Scoreboard changes by state (lobby, queue, duel, FFA, party) with ping and opponent info. Update only changed lines.
- Leaderboards: Kills, Deaths, KDR (with a minimum kill count; handle zero deaths), Wins, Win Streak, Kill Streak, ELO per kit. Daily, weekly, all-time. GUI plus holograms, cached and refreshed off the main thread.

## 14. Commands
`/spawn /duel /accept /deny /queue /leave /ffa /pa /party /clan /kiteditor /kitcode /help /spectate /stats /leaderboard /settings /rematch /msg /r /ping /report /kick /mute /unmute /ban /unban /history /maintenance`
Admin (`darkpvp.admin.*`): `/dadmin` GUI to create, edit, clone, disable and delete arenas and maps (corners, spawns, border, allowed kits), edit kits from the admin's inventory, set spawn, NPCs, holograms, FFA zones, reload, and view logs. Confirm destructive actions. Staff mode: vanish, freeze, spectate.

## 14A. Staff roles
Separate LuckPerms staff groups, not counted in the 4 player ranks. Give each only what the job needs; no wildcard `*` except Owner.

| Role | Can do | Max mute | Max ban |
|---|---|---|---|
| Helper | Reports, help players, kick, mute, spectate | 1 day | None |
| Mod | Helper + ban, unmute, freeze, vanish, history | 1 week | 2 weeks |
| Admin | Mod + unban, arenas, kits, clan wars, maintenance, webhooks, edit limits, staff up to Mod | 1 week | 2 months |
| Owner | Everything, including managing Admins | 1 week | 2 months |

Staff cannot punish the same or a higher role. Log every staff action. List staff permissions in `RANK_PERMISSIONS.md`.

## 14B. Punishments
- `/kick <name> <reason>`, `/mute <name> <time> <reason>`, `/ban <name> <time> <reason>`, plus `/unmute`, `/unban`, `/history`.
- **All mutes and bans are temporary. No permanent punishment exists.**
- Time and reason are required; without them nothing happens and usage is shown.
- Units: `s` seconds, `m` minutes, `h` hours, `d` days, `w` weeks, `mo` months. Example: `/ban Ali 3d Hacking`.
- Hard maximums: ban 2 months, mute 1 week. Stacking or repeating must not pass them.
- Only Admins and Owners can edit role limits and messages, never above the hard maximums.
- Keyed by UUID, survives restarts, expires automatically. Show reason, time left and how to appeal.
- **No chat profanity or word filter.** Staff moderate chat manually.

## 14C. Maintenance mode
- Admin and Owner command and GUI toggle; stays on after restart.
- Only staff can join; check the permission on every join, including if LuckPerms is slow or unavailable (fail closed).
- Turning it on ends matches without stat changes and kicks non-staff. Kick and join screens show a clean, friendly reason and where to get updates.

## 14D. AFK in arenas
- AFK means **5 minutes** with no movement, no inventory action and no hit, in any arena or FFA.
- Then a 5-second countdown with a sound at 5, 4, 3, 2 and 1, and a different sound on the teleport to spawn. Any activity cancels it and resets the timer.
- Clear title and message. No kill or death is recorded unless CombatCore has the player tagged; an AFK duel is a forfeit.

## 14E. Cracked and premium players
- Both are allowed. Design this before storing any player data: likely Velocity with a maintained login plugin that auto-logs premium players and requires a password for cracked ones. Verify it and secure the backend so it cannot be joined directly.
- **Store all data by UUID, never by username:** stats, kits, codes, ranks, clans, punishments.
- A player's UUID must never switch: premium keeps the Mojang UUID (safe across name changes), cracked keeps the offline UUID.
- A cracked UUID comes from the name, so a new name is a new account. Give admins a safe data-transfer tool with confirmation and logs.
- A cracked player cannot take a premium player's name. Staff accounts need extra protection.

## 15. Performance
- Void world, no structures. Disable natural mob spawning, raids, traders, phantoms, advancements announcements, unused gamerules and random ticks where safe.
- **Do not disable anything PvP needs:** fluids, block updates, crystals, anchors, TNT and carts with rails, pearls, wind charges, projectiles.
- Start view distance 6–8 and simulation distance 4–6, then measure.
- All database and file work async (SQLite to start, MySQL/MariaDB option). Bukkit world changes on the main thread.
- No per-tick loops over all players or blocks. Cache menus and stats.
- Targets to measure with spark: 20 TPS and p95 MSPT under 15 ms at 100 players. Report real numbers, not promises.
- Ask the owner for player count and host specs. Recommend a host with strong single-core speed and low ping to Pakistan/India, chosen from a real ping test.

## 16. Edge cases to handle and test
- Request to self, offline, busy, in party, in editor, or requests disabled; spam (cooldown); duplicate or expired accept.
- Both players accept each other at once; arena reserved twice.
- Disconnect, kick or crash during countdown, fight, reset or editor.
- Death by void, fall, own crystal; simultaneous deaths; totem pops; time limit.
- Pearls or projectiles crossing borders; pearls surviving into the next match; chorus, elytra or wind charge escapes.
- Item drop, pickup, container storage, shift-click and crash duplication.
- Teleport failure, unloaded chunks, missing or corrupt map, database down.
- Rank expiring while inside private FFA; party disbanding mid-match.
- Restart during matches: end safely with no stat change.
- ELO boosting: same-IP or repeated-opponent limits (never ban on shared IP alone).
- Cracked and premium login: follow section 14E before opening.

## 17. Build phases
Finish, compile and test each phase before the next.
1. Plan: architecture, data model, plugin list with versions and links, map list, questions for the owner.
2. Server base, configs, permissions, start script.
3. DarkCore: profiles, state machine (LOBBY, QUEUE, COUNTDOWN, MATCH, FFA, EDITOR, SPECTATING), hotbar, spawn.
4. Kits and kit editor.
5. Arenas, duels, queues.
6. FFA and private FFA.
7. Parties, clans, clan wars, anti-alt and Discord alerts.
8. Stats, leaderboards, settings, scoreboard.
9. Ranks, cosmetics, store hooks.
10. Spawn, NPCs, holograms, maps.
11. Anticheat tuning, load test, security review, backups, launch checklist.

After launch, offer extras: tournaments, events, daily quests, seasons, titles, practice bots, replays, Discord linking.

## 18. Definition of done for each phase
Deliver: full source (Gradle), built JAR if you can build it, configs, install steps, admin guide, test checklist with actual results, and known limits. Test duels and parties with at least 2 real accounts (4 for Party FFA teams and clan wars).

## 19. First reply
Do not dump code. Reply with: the short plan, the plugin download list with verified links, what you need from the owner (host/RAM, expected players, domain, store, Discord), and your default for each if the owner does not answer. Then start Phase 1.