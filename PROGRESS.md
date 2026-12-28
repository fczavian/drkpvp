# Dark PvP | Private test build 0.1.0

The current deliverable spans all eleven phases. It is a private vertical slice with working startup and automated checks. Full acceptance is still open. No public deployment or player login was attempted. The proxy and Paper were shut down after testing.

| Phase | In the bundle | Remaining work or dependency |
|---|---|---|
| 1 | Decisions, original brief, pinned dependencies, map catalog, proxy topology | Final host, budget, expected concurrency and regional latency |
| 2 | Paper 133, Java 21, Velocity 3.5.1, Java 25, VeloAuth mixed strict, whitelist, LuckPerms, scripts | Mojang connectivity, identity continuity, enforce staff two-factor policy, test failure paths |
| 3 | Gradle source, DarkCore JAR, SQLite WAL, state transitions, locked lobby, CombatCore version check | Real join, command conflicts, indirect combat and expiry tests |
| 4 | 17 editable loadouts, rule switches, isolated editor, saved slots, six-digit codes and preview | Competitive accuracy unverified. MCTiers returned HTTP 403. Layout mapping currently uses item order and falls back on size change. No full inventory-based admin kit capture |
| 5 | Best-of duels, queue pairing, Elo, rematch, result inventory, isolated procedural copies, async chunk preparation | No permanent ready pool. Capacity overflow on direct invitations can refuse. Large groups, stalls, resets, disconnects and simultaneous deaths need tests |
| 6 | Public and private FFA worlds, sand variant, safe area, 10-minute default swaps, countdown, invitations | Full indirect hazard attribution, party timed resets, guest lifecycle, exceptional teleport recovery and continuous load |
| 7 | Party formats, clan leaders and officers, invites, transfer, war GUI, admin double accept, friendly fire, IP suppression, webhook queue | Independent clan tags and rename tooling, manual selection of war rosters, persistent anti-boost windows for wars and live Discord validation |
| 8 | Settings, scoreboard, personal stats and UTC period leaderboards, three top-three text displays | Full clan and per-kit hologram coverage, all-time streak semantics, top-three statues, full menu pagination and stale-menu checks |
| 9 | Four player ranks, separate staff, particles, win message, display companion, flight, store button | Animated prefixes, full death-message options, role-limit editor, staff management GUI, store compliance and live account linkage |
| 10 | 190 template files, 13 NPC definitions, viewer placeholder, lobby zones, map inspection, enable/disable and kit restrictions | Detailed final art, NPC mirror tests, in-game map creation, cloning, deletion and corner editing. Generator creates fresh copies instead of incremental FAWE pasting |
| 11 | Startup, restart, isolated UHC restore, async map test, idle sample, backup and migration checks | Post-restore login, 100-player spark profile, Grim tuning, security and exploit acceptance with actual clients |

## Evidence

Gradle clean build and verifyRules passed on JDK 21. The final plugin JAR tested on Paper has SHA-256 201c75f117a1880f04925b01943c860d0b528759afd33b25c1019ad4d5ea6ad2. The owner's CombatCore JAR hash matched the original. All eleven plugins registered. Both status ports answered protocol 774. LuckPerms listed eight groups on restart. The proxy loaded VeloAuth with the embedded protocol translator and announced readiness. This did not exercise a Mojang session or offline registration.

Paper startup logged a refused Yggdrasil public-key request. FancyAnalytics reported an event error on the fresh installation. No Discord URL, live checkout credentials, DNS, host or public listener was configured. Backups contain secrets. The distribution excludes active forwarding secrets. Keep owner files private.

The last diagnostic created two UHC test copies in 1.060 and 1.682 seconds. The concurrent Crystal preparation completed in 6.560 seconds. These figures include diagnostic overhead. World registration still runs on the main thread. A preceding fresh-install run reported 17.1 TPS during the startup and world-creation window and a later idle p95 of 3.34 ms over 101 ticks. Neither is a production load test. See reports for the final restart measurements.

Read README.md before launch, then use TESTS.md for account and operational checks. Keep the instance private until the remaining security and performance checks pass.

The final restart showed 18.3 TPS in the diagnostic window and a subsequent empty-server p95 sample of 0.854 ms over 101 ticks. After shutdown the private backup was extracted to a separate directory. DarkCore storage, the plugin JAR, LuckPerms database and forwarding settings matched byte for byte. SQLite integrity and the restored index of 190 templates passed. A live post-restore login is still required.
