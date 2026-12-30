# DarkMC 1.4 • private practice worker

Back up the separate Minecraft MCP worker volume and settings privately. With the bots idle, switch its image to ghcr.io/fczavian/darkmc-testing:1.4 in admin Startup and restart once. Preserve the old image reference for rollback. Keep the existing HTTP allocation on loopback, bearer, Nginx and MC_HOST / MC_PORT. No reinstall. Verify that status reports worker 1.4.0. Refresh MCMCP tools for the new play fields.

## Live drill

Join PracticeQA1. From the lobby with menus closed, send a single play request with action command and command /nethpot opite. That local shortcut opens Duels, selects opite, NethPot, Obsidian Court and Best of 1. Check the sent message before retrying. A player must accept. The same shortcut and /botstop work through older command schemas.

Auto duel starts on a new recognized DarkCore two-player round, including queue matches, even when the invite was sent manually. It reads system team assignments and round text. It does not take over an existing round on reconnect. State includes pilot phase, opponent, ticks, range, swing attempts and healing attempts. Compare actual hits in the server result. The controller uses physicsTick, independent of MCP polling. It drinks up to two regular potions from right to left during countdown, selects the first sword, pursues and strafes, checks the cursor before a swing and attempts a golden apple at 12 HP or below. Designed for the default NethPot loadout. It does not identify custom potion effects or solve complex paths. Missing target, death, results, menu opening or timeout can end control.

Use play stop or command /botstop to cancel and disable auto duel until auto, /botauto, /nethpot or reconnect. For immediate local shutdown use the worker's Pterodactyl stop command. Remote stop still has network latency.

## Manual controls

Use play with a bot and action. Examples of additional fields follow.

- move accepts keys such as ["forward","sprint","jump"] and duration in ms up to 12000.
- look accepts target or Minecraft yaw and pitch in degrees. attack and interact accept an in-reach player target.
- inventory lists occupied slots. swap takes slot and destination. select takes a hotbar slot. use activates an item. release stops use. drop drops the held stack. dig and place use the block under the cursor.
- chat and command take a single line in command. The server handles permissions. Do not supply private credentials.

The MCP bearer can now control both bots, including all player commands, chat and world interactions. Restrict it to trusted operators and keep the offline server isolated. Do not grant OP or wildcard privileges to offline profiles. Keep test players outside production staff groups. The worker does not execute host commands or grant server permissions.
