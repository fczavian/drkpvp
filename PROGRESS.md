# Dark PvP • 0.2.0 private release

Download the complete [test release](https://github.com/fczavian/drkpvp/releases/tag/v0.2.0-test). Read [installation](README.md), [world files](MAPS.md), [staff enrollment](RANK_PERMISSIONS.md) and [player acceptance](TESTS.md). Keep the server private. No real account, external webhook or storefront was used.

## Implementation since 0.1.0

| Area | Changes and remaining boundaries |
|---|---|
| Host | Private Linux test profile, 20 slots, four Paper processor threads, 5 GiB maximum heap. No paid host selected. Production budget, region and concurrency are unconfirmed. |
| Authentication | Velocity strict mixed authentication and modern forwarding. Added staff TOTP keypad, offline enrollment, replay protection, retry lockout and startup checks. Verify premium and offline session continuity on the deployment network. |
| Core | Persistent war cooldowns, retained win-streak peaks, session checks before executing menu actions, indirect hazard tracking for arrows, TNT, carts, crystals, anchors, fire, lava and splash. Actual event attribution requires multiplayer checks. |
| Kits | Admin inventory capture with confirmation and persistent overrides, material-aware item migration, 41-slot round trips. Sword, Axe, UHC, DiaPot, NethPot and SMP defaults reviewed against the [public CookieDuels practice reference](https://github.com/kagian2/cookieduels/blob/HEAD/src/main/java/dev/cookieduels/kit/DefaultKits.java). Official MCTiers site returned 403. Exact tournament parity remains unverified. |
| Arenas | 190 real Anvil masters, async file staging, three-slot warm pool with initial Sword and Editor copies, direct-invitation capacity queue, custom named variants and bounded per-kit arenas. Reset by replacing the world with a fresh copy. Master files never receive player changes. |
| FFA | Separate public and private copies, guest host tracking and rank check at death, party swaps with warnings, failed-teleport fallback, temporary protection during swaps. |
| Clans | Unique tags, administrative rename, manual reserves, roster locks and cooldowns across restarts. Leaders remain included. Both sides use the smaller available lineup. Webhook queue is disabled without a valid private URL. |
| Display | 26 top-three text boards including all 17 Elo kits and three clan metrics. Three champion NPC positions use the leading kill profiles when available. Multi-page selectors and player leaderboards. |
| Ranks | Animated Baadshah TAB prefix, selectable death messages, staff management for lower roles, adjustable punishment ceilings. Checkout remains disabled pending commercial review and owner setup. |
| Maps | Gilded gateways, glass towers, lit paths, perimeter structures and protected boundaries. Admin creation clones an existing base, with independent restrictions and corners. Bespoke geometry is authored offline. See [map index](MAPS.md). |
| Operations | Restored three data stores into a separate installation. Checked compiler, startup, restart, Anvil readback, stored profiles, invalid configurations, missing auth plugin, corrupt data, status responses, NPC count and isolated reset. Real-client performance and anticheat tuning remain open. |

## Evidence

- [Gradle](reports/build.txt) includes 100 synthetic profiles and 1,700 ratings written and reopened, failed database initialization, staff MFA, role limits, rating symmetry and layout tests.
- [World checks](reports/worlds.txt) cover all 7,926 chunks, 760 region files and 190 level files. Paper loaded the decorated lobby. Two independent UHC worlds were created in 77 ms and 45 ms in the restored run. Async Crystal preparation took 235 ms. These are samples on this machine.
- [Security checks](reports/security.txt) exercised eight invalid local fixtures. [Archive and migration checks](reports/verify.txt) include UUID migration collision and backup checks. [Status](reports/status.txt) records the two protocol 774 responses.
- [Paper](reports/paper-final.txt) and [Velocity](reports/proxy-final.txt) are selected lines from the restored run. The Paper process still reported a refused Yggdrasil public-key request, even though a separate HTTPS request to the official public keys endpoint succeeded. A FancyAnalytics event also failed. Neither log should be interpreted as a verified user login.
- The launch profile is private, with no production domain, checkout or Discord endpoint. Before public deployment verify host connectivity, actual account logins, reserves and team damage, guest expiry, GUI operation, Grim alerts, failure recovery and the 100-player spark target. [TESTS.md](TESTS.md) is the owner checklist.
