# DarkMC 1.3 • local controls

Back up the private worker volume and settings before switching images. On the Minecraft MCP worker only, keep the 1.2 settings, bearer, Nginx upstream and loopback-only Wings allocation. Change the Docker image to ghcr.io/fczavian/darkmc-testing:1.3 and restart when idle. If the panel limits image choices, add that reference in the admin egg settings. No reinstall. Revert the image to 1.2 for rollback. Refresh the MCMCP app tools so play lists route, spar and stop.

Use play with this input from an idle lobby hotbar to send one invitation to opite. Verify the player and availability first.

```json
{"bot":"PracticeQA1","action":"route","steps":[{"hotbar":0},{"label":"opite"},{"label":"ɴᴇᴛʜᴘᴏᴛ"},{"label":"Obsidian Court"},{"label":"Best of 1"}]}
```

A route accepts up to eight steps. Use exact labels or unique item IDs, optionally constrained by title and slot. Each click needs a distinct menu. Inspect state after failure. Earlier steps may already have executed. Check server chat for confirmation. Never replay an invitation blindly.

In a private sword match between the two QA bots, call play with {"bot":"PracticeQA1","action":"spar","duration":8000}. Run one call per bot concurrently. Only the verified second QA bot is eligible. This is a short chase on clear ground with timed sword swings, not full pathfinding or potion AI. Swings do not prove damage. Use state to observe and stop to cancel. Duration is 50–12000 ms for spar and forward. Remote cancellation is subject to client latency. State defaults to no wait. Explicit wait remains available for existing actions.

Before claiming live speed, time the full client call separately from elapsedMs on the worker. Verify on private staging that hotbar actions, menu transitions and server combat cooldowns work under real tick load.
