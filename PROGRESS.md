# Dark PvP • 0.6.0 private release

Download the complete [test release](https://github.com/fczavian/drkpvp/releases/tag/v0.6.0-test). Read [installation](README.md), [world files](MAPS.md), [staff enrollment](RANK_PERMISSIONS.md) and [player acceptance](TESTS.md). Keep the server private. No real account, external webhook or storefront was used.

The [Paper check](reports/paper-final.txt) uses the packaged lobby. The previous 0.5.0 [migration run](reports/release-paper.txt) tests the previous stock lobby on Java 25. Confirm client appearance with the checks in TESTS.md.

## Implementation since 0.1.0

| Area | Changes and remaining boundaries |
|---|---|
| Host | Private Linux test profile, 20 slots, four Paper processor threads, 5 GiB maximum heap. No paid host selected. Production budget, region and concurrency are unconfirmed. |
| Authentication | Velocity strict mixed authentication and modern forwarding. Added staff TOTP keypad, offline enrollment, replay protection, retry lockout and startup checks. Verify premium and offline session continuity on the deployment network. |
| Core | Persistent war cooldowns, retained win-streak peaks, session checks before executing menu actions, indirect hazard tracking for arrows, TNT, carts, crystals, anchors, fire, lava and splash. Actual event attribution requires multiplayer checks. |
| Kits | Admin inventory capture with confirmation and persistent overrides, material-aware item migration, 41-slot round trips. Sword, Axe, UHC, DiaPot, NethPot and SMP defaults reviewed against the [public CookieDuels practice reference](https://github.com/kagian2/cookieduels/blob/HEAD/src/main/java/dev/cookieduels/kit/DefaultKits.java). Official MCTiers site returned 403. Exact tournament parity remains unverified. |
| Arenas | Seven shared worlds, with 1,024 blocks between arena centers. Each round gets a clean slot inside its mode world. See [map index](MAPS.md). |
| FFA | Separate public and private copies, guest host tracking and rank check at death, party swaps with warnings, failed-teleport fallback, temporary protection during swaps. |
| Clans | Unique tags, administrative rename, manual reserves, roster locks and cooldowns across restarts. Leaders remain included. Both sides use the smaller available lineup. Webhook queue is disabled without a valid private URL. |
| Queue | One pool per kit. The live kit menu shows queue and fight counts, the top three eligible win streaks and your current streak. No rating changes. |
| Display | Sixteen native mannequins, sixteen labels and three ranking displays. Side panels cycle through clan, player and kit metrics. Lobby hotbar, sidebar and TAB use the Moon Court theme. |
| Ranks | Animated Baadshah TAB prefix, selectable death messages, staff management for lower roles, adjustable punishment ceilings. Checkout remains disabled pending commercial review and owner setup. |
| Maps | Gilded gateways, glass towers, lit paths, perimeter structures and protected boundaries. Admin creation clones an existing base, with independent restrictions and corners. Bespoke geometry is authored offline. See [map index](MAPS.md). |
| Operations | Restored three data stores into a separate installation. Checked compiler, startup, restart, Anvil readback, stored profiles, invalid configurations, missing auth plugin, corrupt data, status responses, NPC count and isolated reset. Real-client performance and anticheat tuning remain open. |

## Evidence

- [Gradle](reports/build.txt) includes 100 synthetic profiles and 1,700 ratings written and reopened, failed database initialization, staff MFA, role limits, rating symmetry and layout tests.
- [World checks](reports/worlds.txt) cover 22,512 chunks across seven worlds. The Paper check changes one UHC arena and checks another inside Duels, plus spawn floors in all other modes.
- [Security checks](reports/security.txt) exercised eight invalid local fixtures. [Archive and migration checks](reports/verify.txt) include UUID migration collision and backup checks. [Status](reports/status.txt) records the two protocol 774 responses.
- [Paper](reports/paper-final.txt) covers the seven-world build. [Velocity](reports/proxy-final.txt) and protocol status are from the previous proxy test. Cloud refused the Mojang public-key request. Player authentication remains unverified.
- The launch profile is private, with no production domain, checkout or Discord endpoint. Before public deployment verify host connectivity, actual account logins, reserves and team damage, guest expiry, GUI operation, Grim alerts, failure recovery and the 100-player spark target. [TESTS.md](TESTS.md) is the owner checklist.
