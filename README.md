# Dark PvP • Private test release

[Download the complete private test bundle](https://github.com/fczavian/drkpvp/releases/tag/v0.1.0-test). Use the release ZIP for the installation instructions below. The Git checkout omits generated maps, databases and third-party runtime dependencies. Keep CombatCore private. Review configuration changes for credentials before committing.
For the owner only. CombatCore is private. Do not publish the bundle, database, forwarding secret or backups. This is a development build. Keep the whitelist and loopback bindings until the security review in TESTS.md passes. Do not expose Paper or run it without Velocity.

## Install on Linux

1. Use an empty directory on a trusted private host. Allow 8 GiB RAM or more, fast SSD storage, Python 3, Bash, Java 21 for Paper and Java 25 for the proxy. Both JDKs may coexist. The larger Java requirement comes from VeloAuth 1.6.5 bytecode. Python uses only standard libraries.
2. Extract the ZIP with unzip. Run these commands at its root. Ensure JAVA25_HOME refers to your Java 25 installation and java on PATH is Java 21, or set JAVA21_HOME. The owner accepted the Minecraft EULA for this private test. Other deployments must review https://aka.ms/MinecraftEULA before starting.
   
   ```bash
   sha256sum --check --quiet SHA256SUMS
   python3 configure.py
   bash server/start.sh
   ```

   configure.py creates a new 256-bit forwarding secret and writes it to Paper. Run it once before startup. Keep the secret private and backed up with the matching Paper configuration. The checksum list applies before first configuration. First boot needs internet for Paper's official Mojang download and some plugin libraries. In this workspace the verified vanilla JAR was already cached. If Java cannot use the host's outbound proxy, fix the host proxy and trust store. Never disable certificate checks or player identity verification to solve network errors.
3. In a second terminal at the same root, run `bash proxy/start.sh`. Check that VeloAuth reports “Ready - player connections allowed” and the Paper console shows 11 enabled plugins, including DarkCore and CombatCore. If either check fails, stop both. The Velocity “Done” message alone does not establish authentication readiness.
4. For a local test run `python3 status.py 25565 25567`. Only the Velocity address 127.0.0.1 port 25565 is a game endpoint. Use a trusted private tunnel for remote testing. Both listeners remain private. Paper on port 25567 requires modern forwarding and a whitelist. An open status response is expected on loopback. Offline-mode settings here depend on VeloAuth and modern forwarding. Never disable those protections.
5. Use a verified premium test identity first. Add it with `whitelist add <player>` on the Paper console. Verify the forwarded UUID before granting permissions. A new offline identity might require a manually reviewed whitelist entry by offline UUID while stopped. Never assign staff by display name. Enable two-factor protection before staff grants. Record authentication provider and UUID test results. See RANK_PERMISSIONS.md.
6. Run `darkcheck` in the Paper console only on an empty test instance. The check creates temporary worlds and intentionally mutates a disposable UHC copy. Check for DARKCHECK PASS and ASYNC CHECK PASS. Use `shutdown` on the proxy and `stop` in Paper. Wait for both to finish before backup.

## Build

Gradle 8.14.3 and a Java 21 JDK build DarkCore. Run Paper once first to populate server/libraries. From this directory run `./gradlew clean build`. The local dependencies include the exact supplied CombatCore and the 1.21.11 Paper API. Stop Paper before copying build/libs/DarkCore.jar to server/plugins/DarkCore.jar. Never use Bukkit reload. The wrapper needs network on first use. `fetch.py` independently verifies and caches upstream Paper and plugin artifacts. The bundle already contains the selected server and plugin binaries.

## Operations

- Use /guide, /settings, /party, /clan, /leaderboard, /stats, /kiteditor, /kitcode and /pa. Player commands are registered under darkcore. The hotbar opens the main flows. Use /leave or /spawn to leave a fight when CombatCore allows it.
- /dadmin controls maintenance, kit rules, arena availability and inspection, FFA resets, webhook testing and war arrangement or cancellation. /dadmin war takes two online clan leaders. For console maintenance use `maintenance on` or `maintenance off`. Use /history, /freeze, /vanish and the temporary moderation commands only within assigned roles. Store and webhook URLs ship empty. Set them in server/plugins/DarkCore/config.yml privately. Keep the store off pending a commercial usage review.
- Edit server/plugins/DarkCore/kits.yml offline. Inventory tokens use Minecraft material names, : for stack size, * for repeated slots, @ for offhand. The three potion names heal, speed and strength are defined in Kits.java. Keep the 17 kit keys and order unchanged. Recheck saved layouts after any change. Use config.yml for rules and intervals. Generated snapshots are indexed in SQLite. The generator checks them against its current definition and fails on changed bytes. Back up before updating.
- Run `python3 backup.py` with both services stopped. Keep the resulting private archive encrypted on separate storage. Restore into a new directory over a clean copy of the same release with both servers stopped. Restore the matching database, configs, maps and secrets as a unit. Verify SQLite and test a local startup before switching. Keep previous releases available. Script excludes regenerable runtime caches.
- Review logs after every restart. Old dark_UUID world directories from interrupted runs are never reused. Inspect disk use and archive obsolete instances while stopped. The private proxy is a separate process. A plugin failure must block public traffic at the host layer.

## Identity changes

A premium rename keeps the authenticated Mojang UUID. A new offline name creates a separate identity. Verify ownership and UUIDs independently and stop both services before using `python3 transfer.py OLD_UUID NEW_UUID`. This preview prints a confirmation phrase for the selected pair. Require staff review, back up all stores and only then repeat with the quoted confirmation argument. Existing destinations are rejected. The tool copies a safety backup and rewrites DarkCore references, including penalties and immutable code ownership, in one transaction with an audit record. It does not change passwords, proxy data, LuckPerms membership or CombatCore. Coordinate those separately with their supported administration tools. Do not grant access to a new identity until all stores agree.
