# Dark PvP | Phase 1

Default sizing assumption pending owner answers is a private Linux staging host with 8 GiB total, 5 GiB Paper heap, fast local SSD and 20 simultaneous test players. Measure before selling slots. Use loopback, no DNS, disabled checkout and disabled outbound alerts until configured. No paid purchases.

## Trust boundary
Only Velocity may face players. Bind Paper to loopback on the same host, firewall its port, require modern forwarding with a restricted secret. Keep staging private. Evaluate [LimboAuth](https://github.com/Elytrium/LimboAuth) with LimboAPI before selecting builds. A premium command alone cannot establish ownership. Require authenticated Mojang sessions for registered premium names, preserve Mojang UUID across renames, require password registration for offline identities and preserve exact offline UUID. Reject ambiguous case collisions and unknown premium status during service outages. Never silently merge accounts. Restrict staff to verified premium identities with second factor. Require confirmed, audited migrations. Block player persistence until proxy tests pass.

## Runtime
Java 21, Gradle, Paper API, one DarkCore plugin. Main thread owns player transitions, inventory, teleports and world mutations. Async workers handle snapshots, SQL and webhooks. Validate session generation before applying callbacks. Lobby routes to queue, editor, spectating or FFA. Queue or accepted challenge reserves an instance before countdown and match. Return through one cleanup path. CombatCore alone controls tags and logout consequences. Require its documented hooks for safe resets. Fail closed on missing integration.

## Storage
SQLite WAL with a single write queue, migration versions and transactional results. Abstract repositories for later MariaDB. Proposed keys follow.
- profiles(uuid), settings(uuid), layouts(uuid, kit, revision, slots), codes(unique code, creator UUID, kit revision, layout). Validate permutations on import.
- matches(id, instance, kit, state, outcome), participants(match, uuid), ratings(uuid, kit), kills(event ID, killer UUID, victim UUID, timestamp, sameIP). Unique match settlement prevents double awards. Same-IP kills earn nothing. Index ordered pairs by time for rolling 24h alerts from kill four. Never send IPs.
- clans(id), membership(uuid, clan, role), wars(id, clans, match), punishments(id, uuid, expiry, reason), audit(id, actor UUID, action, timestamp). LuckPerms owns four rank groups. Keep staff permissions separate. Parties and invitations expire in memory.
- templates(id, revision, bounds, spawns, snapshot path, checksum), instances(id, template revision, state, lease, dirty). Persist dirty before admission. Recover interrupted matches without stats.

## Operations
Run python3 fetch.py with curl to stage verified files in cache. downloads.json rows contain project, release, URL and digest (Paper SHA256, plugins SHA512). Keep Paper at server root and Bukkit plugins in plugins on an isolated test server. Validate FAWE as WorldEdit provider before enabling WorldGuard protection. Avoid duplicate WorldEdit. Check ViaVersion placement before proxy rollout. Keep Grim alerts manual through spear and mace tests. Back up worlds, snapshots, SQL and configs before upgrades.

## Implementation record

- The running test build supersedes the exploratory login plan above. [Velocity 3.5.1 build 615](https://fill.papermc.io/v3/projects/velocity/versions/3.5.1/builds) and [VeloAuth 1.6.5](https://modrinth.com/plugin/veloauth) use strict premium checks, embedded limbo, BCrypt and modern forwarding. Proxy JVM 25 is required by the plugin's class version 69. Paper remains on JVM 21. H2 stores proxy and LuckPerms records separately. DarkCore uses SQLite WAL with UUID-prefixed record keys and a single writer. Only synthetic data was used for migration testing.
- Paper 1.21.11 build 133 is pinned. FancyNpcs and FancyHolograms 2.13.0 failed Java 21 startup. Both were replaced by verified 2.9.1 JARs. downloads.json supersedes earlier version lists. Actual combat integration uses the uploaded CombatCore 1.0.0 and checks the exact version. Its public API exposes isTagged but lacks a public forced expiry method. DarkCore resolves its private expireTag(UUID) at startup. Retest every plugin change. The original JAR has not been modified.
- Templates hold column height and decoration bytes interpreted by Terrain.java. Each world has a fresh random ID. Public and private FFA use separate worlds even when they share a template. This implementation swaps worlds and drops disposable copies. It does not depend on FAWE pastes. New chunk preparation is asynchronous after world registration. The administrator check deliberately also generates two synchronous UHC copies. Do not run it with players present.
- Daily and weekly counters use UTC, with weeks starting Monday. KDR requires ten kills. Elo starts at 1000 with K=32. Same IP and the fourth or later same-direction kill in the rolling day receive no kill credit. War rematches have a ten-minute in-memory cooldown. Ranked rematch requests start a fresh unranked challenge. Unranked private guests return to spawn at first death. Two months in the discipline policy is implemented as sixty days.
- Admin war invitations need both leaders. The default lineup takes each leader followed by available players sorted by name, balanced to the smaller side. Players outside the lineup remain in the lobby. Friendly-fire changes apply to new wars. Moderation limits are implemented in Rules.java. Rank checks come from LuckPerms and separate staff nodes. Checkout and live alerts remain off until the owner configures those accounts.

## 0.2.0 amendments

World staging now copies versioned Anvil masters before registration. The earlier generator supplies geometry checks and a fallback for surrounding chunks. Physical copies are never shared between matches. Live swaps use prepared worlds. No incremental FAWE edit is necessary to restore modified blocks. Preflight hashes catch missing or changed region files. New installations must keep server/worlds and the corresponding snapshot directory together.

Staff require a second factor in addition to any proxy setup. Staff enrollment material is deliberately excluded from the distribution. User-chosen kits and administrative overrides stay in the private database. Guest invitations retain the host UUID for the visit. At death, access ends if the inviter is absent from the room or has lost the qualifying rank. The earlier guest-on-first-death rule is superseded.

Rank benefits must remain cosmetic or social. Before turning on checkout consult the [Minecraft Usage Guidelines](https://www.minecraft.net/en-us/usage-guidelines), including restrictions on competitive advantages, pricing transparency, purchase records and branding. No live commercial approval has been asserted.
