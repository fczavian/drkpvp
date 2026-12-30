# Acceptance checklist

Keep production closed until completion. Record client versions, timings and server logs for each scenario. No live account was used in the Cloud tests. Results below distinguish actual automated checks from planned player testing.

## Automated evidence

Gradle verification runs duration and role caps, duplicate and out-of-range layout rejection, and 100,000 rating symmetry checks. The Paper console test loads the CombatCore manager and resolves its internal tag expiry method. It compares 17 inventory round trips, validates all 190 generated templates on startup, checks 16 valid mannequins, their pedestals and 19 valid displays and tests candidate spawn coordinates across 170 duel layouts with 2–24 fighters. It mutates one UHC slot, compares a fresh slot in Duels, inspects floor, wall and ceiling and prepares a Crystal slot asynchronously. It does not prove GUI or combat behaviour. See reports and PROGRESS.md.

## Owner tests at the end

1. **Login and isolation** — Start with a secured test host. Check first premium login, renamed premium identity, offline registration, password retry limits, forced disconnect, two-factor login, reserved name and case variants. Confirm premium UUID against Mojang and offline UUID stability after reconnect. Verify an unverified connection cannot enter Paper directly, on auth service outage or if VeloAuth is missing. Keep a spare console. Never use real account passwords for offline registration.
2. **Two separate accounts** — Check fresh join cleanup, inventory locking, number keys, drops, drags, crafting, offhand, relog and settings restoration. Inspect the guide, rank mirrors, per-viewer names, kit and utility NPCs. Check all four tiers without OP. Confirm prefixes and expiry. Confirm unranked players cannot enter private FFA without an invitation.
3. **Kit editor** — Check every kit, reset, save, reopen, disconnect mid-edit, rejoin and compare items exactly. Try six digits with leading zero, repeated creation and preview from the second player. Change a kit offline after backing it up. Confirm no extra items or stale permissions.
4. **Duels** — Try direct request, denial, timeout, duplicate accept, vanished opponent, map choice, best of 1/3/5, death, disconnect, forfeit, draw, rematch, normal kit queue. Check frozen countdown, spectator access and result inventories. Test simultaneous requests on the same map with four accounts. Check visibility, sound, projectiles and remapped inventories.
5. **Combat** — Verify actual tag, command blocking, exits while stationary, knockback cancellation, aliases, delayed pearls, vehicles, no escape through GUIs, combat logout and death processing. Test spear jab, charge, Lunge, spear-to-mace swap, elytra, crystal, anchor and cart with Grim alerts monitored. Check boxing and sumo scoring. Test AFK for 305 seconds with and without a tag.
6. **FFA** — Public, private, party, guest, expired rank, block decay, safe zones, spawn camping, liquids, indirect damage, borders, void and fresh instances. Trigger a reset while hit, moving, opening a container, throwing a pearl and disconnecting. Confirm tags clear without rewards or deaths. Verify health, kit and streak preservation.
7. **Four or more accounts** — Party leader change, custom teams, auto split, 2v2 and 1v3. Check friendly fire through direct hits, projectiles, splash effects, wind, fire, TNT, carts, anchors, crystals and lava. Verify clan membership totals, transfers, retained leadership, war timeout, admin dual accept, decline, spectators, cancellation and restart without awards.
8. **Stats and moderation** — Use test identities on genuinely separate networks for rating checks. Shared IP must not earn rewards. Verify alert number four and later without exposing addresses. Verify private kills do not count. Test moderation hierarchy, missing reasons, duration caps, stacking, restart, expiry, unmute, unban and maintenance admission. Check scoreboard and daily/weekly rollovers in UTC.
9. **Load and recovery** — Stage 20 players before increasing to 100 on suitable hardware. Capture spark under queue bursts, active FFA and simultaneous restores. Measure reset latency and p95 MSPT including spikes. Require 20 TPS and p95 below 15 ms. Test a stopped backup restore on an isolated host. On disposable copies test a corrupt snapshot, unavailable storage, interrupted reset and plugin mismatch. Check rollback and stale directories.

## Shared world acceptance
Run two UHC duels on the same layout while a party fight runs. Check spectator visibility, arena chat, fluids and projectiles. End one duel and verify the others continue unchanged. Check the next round starts clean. Confirm the world list stays at seven.

## Moon Court player checks

Use two 1.21.11 clients. Confirm the four stage NPCs and the Duels host opposite Guide appear from the bridge on join, after FFA and after reconnect. Test a right click on every station. Visit the rank row together and confirm each player sees their own name and skin when available. Check the hotbar gaps, party controls and inventory locks. Confirm sidebar numbers are hidden and TAB shows rank, online count and latency. Check display readability at different GUI scales and after a full restart.

## Queue and perk menu checks
Use the gold sword, the Queue NPC and /queue. All three should show the same 17 kits. Check the tooltip counts from another client while queuing. Verify different kits wait separately and the red dye returns the player to the lobby. Pair two players on one kit, then confirm an eligible win increments that kit only and an eligible loss clears the current streak. Test direct challenges and rematches separately. Confirm the four rank colors match in the NPC labels, TAB, chat and profile. Inspect perk descriptions and check the right-click hint when changing hotbar slots.

## RC1 player checks

Use disposable accounts and an isolated backup for destructive tests.

1. Stand together at spawn. Right-click without Shift. Select kit, map and rounds. Repeat straddling the 12-block radius, behind a wall, in the editor, in queue, in a match and while vanished. Only the eligible spawn interaction should open a duel. Check the separate NPCs and hotbar at normal and large GUI scales.
2. Try Private FFA without Jigar, then accept a valid invitation. Check rank expiry. Compare the sidebar, TAB and lobby counts with a vanished moderator.
3. Enter two editors concurrently. Inspect label spacing and chest privacy. Exercise all five pages, empty slots, refill, incompatible books, full inventory, dropping, offhand, escape, relog, code copy and match equip. Confirm ordinary kits cannot access supplies.
4. Test admin only, reset only and both grants. Revoke permissions during capture and between confirmations. Check red, close, expired chat, double-click and stale codes. Verify a scoped reset leaves an unrelated saved layout usable. Test all-kit reset on the disposable database, restart and inspect both online and offline records.
5. Use separate connections for qualifying fights. Toggle each stat node separately. Inspect counters, KDR, losses and monthly boards across relog. Play on every arena, check safe spawn, projectiles and traversal, then reuse a damaged slot. Record tick times under expected concurrency.

## DarkMC worker checks

Run `bash qa/darkmc/smoke.sh` from the repository root with Node 24, npm, Python 3 and loopback port 18082 free. The script regenerates the egg in a temporary directory, compares it byte for byte, installs locked dependencies and starts the worker locally with an ephemeral key. Passed missing and wrong token rejection, foreign origin rejection, discovery of capture, join, play and status, and an idle status call. No Minecraft connections are made.

Run `bash qa/darkmc/check-image.sh` with Docker CLI and Buildx. It uses an empty Docker configuration and checks the reported 1.0 digest. Anonymous access failed before digest comparison. Verify any replacement digest against the trusted publishing run. A manifest check alone cannot verify layer downloads or actual Wings startup.

## Cloudflare Tunnel 1.1

The earlier 1.0 access failure is historical. The 1.1 anonymous manifest now matches the digest from workflow run 52624726340. Run bash qa/darkmc/check-image.sh to verify it. The SDK smoke test passed on 1.1 source. With locked dependencies installed in DarkMC, run python3 qa/darkmc/tunnel.py on Linux with port 18992 free. Passed missing token, unauthenticated 401, console shutdown and simulated tunnel process failure. The actual cloudflared binary rejected a dummy token. No live account or edge route was tested.

For 1.1.2 run python3 qa/darkmc/token.py for eight synthetic input cases. The 24-character input passed local parsing and simulated connector startup. Invalid dummy credentials were rejected by cloudflared. SDK smoke checks passed. The image check script now targets 1.1.2. Actual registration remains unverified.

## 1.2 standalone worker

Verified anonymous manifest digest, SDK smoke test and egg regeneration. Local Nginx 1.26.3 with a temporary TLS certificate and test ports passed authentication guards, tool discovery and status. Installer passed bash syntax checks. Live Certbot issuance, renewal, Wings allocation isolation and DNS cutover remain untested.

## Private Practice • first live MCMCP match

PracticeQA1 and PracticeQA2 joined via the authenticated remote connector after individual whitelist additions. Both spawned at (0.5, 65, -5.5), grounded on oak planks with 20 HP. Both used hotbar slot 1 and opened the queue picker. QA1 showed 17 kit entries. Both clicked slot 10 and entered NethPot round 1 on Obsidian Court on opposite teams with netherite swords. QA1 ran /leave and remained still through the five-second prompt. QA1 received a defeat with zero hits. Both received result menus, rematch prompts and the original seven lobby hotbar items at spawn. After closing results QA1 interacted with QA2 and opened the targeted Duels picker. Both disconnected and status returned an empty bot list.

This tested a forfeit only. Combat, full inventory contents, stats persistence, rematch execution, other queue kits and Fabric rendering remain unverified by this run.

## DarkMC 1.3

Before rollout one live play state call at zero requested delay took 3504 ms. A separate synthetic SDK run with four 120 ms menu transitions completed a five-step route in 588 ms inside the worker. These measure different things. Run bash qa/darkmc/smoke.sh for SDK routing, invalid input, authentication, discovery, cancellation, identity checks and simulated sword timing. A stationary simulated peer produced 20 iterations and two swing attempts over 1028 ms. Live speed, hits and navigation remain unverified.

## 1.4

bash qa/darkmc/smoke.sh passed on Node 24 including simulated server team announcements, countdown, pursuit, obstacle response, cooldown, cursor exclusion, apple selection, death, stop, result cleanup, SDK menu routing and HTTP authentication. Anonymous manifest matched the published digest. Real tick rate, hits, item consumption, obstacle navigation and additional manual controls still require live testing on the separate worker.

## First live 1.4 duel

The NethPot shortcut sent a Best of 1 invite. Opponent accepted. Autonomous pursuit and three apples consumed were observed. Pilot reached 44 swing attempts. Close-range progress stalled repeatedly and Grim logged AntiKB and Simulation. Final server hit count and outcome were not observed at handoff.
