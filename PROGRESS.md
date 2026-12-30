# Dark PvP • 1.0.0-rc1 private release

Download the complete [test release](https://github.com/fczavian/drkpvp/releases/tag/v1.0.0-rc1). Read [installation](README.md), [world files](MAPS.md), [staff enrollment](RANK_PERMISSIONS.md) and [player acceptance](TESTS.md). Keep the server private. No real account, external webhook or storefront was used.

## RC1

See [upgrade](HOTFIX.md) and [permissions](DARKCORE_PERMISSIONS.md). The editor includes owner-only displays, five supply pages for four custom modes, a free compatible-book anvil and two-step scoped or global reset. Stats permissions are independent. Per-kit counters and losses start when this update is installed. Historical losses cannot be inferred reliably. Win rate uses recorded wins and losses.

The world exporter and live generator share block runs. Designs are procedural variants using common landmark families. The editor is decorated on entry. See [Paper run](reports/paper-final.txt) and [earlier migration run](reports/release-paper.txt). Real multiplayer, visual review in vanilla, high concurrency, external authentication and large database reset latency still need validation. Reset commits synchronously and may briefly stall the server on large databases.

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
- [World checks](reports/worlds.txt) cover 22,588 chunks across seven worlds. The Paper check changes one UHC arena and checks another inside Duels, plus spawn floors in all other modes.
- [Security checks](reports/security.txt) exercised eight invalid local fixtures. [Archive and migration checks](reports/verify.txt) include UUID migration collision and backup checks. [Status](reports/status.txt) records the two protocol 774 responses.
- [Paper](reports/paper-final.txt) covers the seven-world build. [Velocity](reports/proxy-final.txt) and protocol status are from the previous proxy test. Cloud refused the Mojang public-key request. Player authentication remains unverified.
- The launch profile is private, with no production domain, checkout or Discord endpoint. Before public deployment verify host connectivity, actual account logins, reserves and team damage, guest expiry, GUI operation, Grim alerts, failure recovery and the 100-player spark target. [TESTS.md](TESTS.md) is the owner checklist.

## Verification details

The full plugin-stack run in paper-final.txt covers the corrected chunk lifecycle. The full and reduced plugin runs use the same release JAR. The [reduced Paper check](reports/reduced-paper.txt) includes explicit SQLite initialization with the updated Sumo gates and CombatCore, LuckPerms, PlaceholderAPI and TAB. The original cold migration run includes a temporary watchdog report while the console diagnostic loads a fresh chunk. Online service failures are recorded in the logs.

Run python3 check_scenes.py after building and copying the JAR into server/plugins. It checks the 188 combat scene resources against the shipped templates, clearance of central spawn areas and all 553 embedded Anvil files against the disk export. The check found an overhead structure crossing the Sumo spawn area. RC1 moves those gates beyond the ring. The rendered Greenvale preview uses a simple material palette and differs from the vanilla client.

## DarkMC deployment checkpoint after 6064968

The private repository egg already targets ghcr.io/fczavian/darkmc-testing:1.0. Anonymous Docker manifest inspection returned unauthorized. The GitHub integration received HTTP 403 on package metadata. Package visibility and the expected digest still need independent confirmation. Only the container package should be public. Leave this repository private.

Local worker checks passed as described in TESTS.md. Wings installation, external HTTPS, remote client discovery, bot login and Fabric screenshots remain pending. Use a separate worker with a private allocation and Fabric disabled initially. Practice startup and the repository plugin descriptor both showed DarkCore RC2. No RC3 artifact was supplied in the testing ZIP. Verify a production backup before replacing any server files.

## Cloudflare Tunnel 1.1 published

[Release workflow](https://github.com/fczavian/drkpvp/actions/runs/52624726340) succeeded. GHCR reported public visibility and a clean Docker configuration pulled all layers with matching digest. The 1.1 container rejected an invalid tunnel credential and served HTTP 401 on loopback with a simulated connector. See [setup instructions](qa/darkmc/TUNNEL.md). The 1.0 worker had previously reached readiness on Wings. The 1.1 image has not been deployed there. Cloudflare registration, HTTPS and authenticated remote calls remain pending.

## 1.1.2 startup correction

The 1.1 worker failed before Cloudflare sign-in. Both the egg and startup script enforced a 40-character minimum. Use the 1.1.2 egg and image together. The release separates absent and empty variables and delegates credential validity to cloudflared. Its anonymous manifest matched workflow 52627846119. No live worker settings were changed.

## DarkMC 1.2

Published the standalone worker without cloudflared in run 52631985881. Use [host Nginx and Certbot](qa/darkmc/nginx/README.md). The existing VPS, DNS and tunnel have not been modified.

## Private Practice live test

Remote MCMCP login, NethPot queue, forfeit return and targeted Duels menu passed. Both bots disconnected and remain individually whitelisted for private testing. Remove their whitelist entries before public access. See TESTS.md for scope.

## DarkMC 1.3

Published [the worker](https://github.com/fczavian/drkpvp/actions/runs/52639130460) and verified the anonymous manifest. [Controls and migration](qa/darkmc/FAST.md). The Practice connection does not manage the separate worker. Worker rollout, schema refresh and real-game timing remain pending.

## DarkMC 1.4

Worker-side automatic 1v1 control and broader player controls published in [run 52641874627](https://github.com/fczavian/drkpvp/actions/runs/52641874627). See [upgrade and permissions](qa/darkmc/REALTIME.md). The previous worker returned PracticeQA1 to the lobby with a draw result and disconnected on request from the connector. 1.4 still requires worker deployment and live verification. No server permissions changed.

## MCP 1.4 live checkpoint

Authenticated worker 1.4.0 verified. See [MCP handoff](qa/darkmc/HANDOFF.md) for active duel evidence, the close-range stall and remaining checks.
