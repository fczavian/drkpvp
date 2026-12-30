# DarkMC 1.7 verification

Run `bash qa/darkmc/smoke.sh` on Node 24. The protocol test loads the
pinned Mineflayer entity and physics plugins with an in-memory client.
For Java 1.21.11 the lpVec3 codec decoded Y = 0.3999877922. Before the
compatibility listener, the entity received 0.0000499985. Test all axes,
position deltas and input releases again when updating the dependencies.

The 1.6 rematch recorded 13 server hits, 75 attempts, 383 forced moves,
no splash attempts and three occupied potion slots. There is no server
console attribution for the forced moves. They can include teleports.

## Private staging

Keep Grim enabled. Back up the idle worker and retain its existing volume.
Select ghcr.io/fczavian/darkmc-testing:1.7 and restart once. Confirm status
1.7.0 before a controlled QA duel. Keep 1.6 available for rollback.

- Compare server hit count with swings, hurtEvents and pausedAttacks.
- Correlate timestamped PracticeQA1 console warnings with corrections,
  actual movement and five-tick impacts. Exclude corrected samples when
  assessing uncorrected travel. Compare events per second of combat.
- Check refillState and refillAttempts against the hotbar. A regular
  potion can move to the reserve's former slot. Confirm splashSpent
  (item disappearance), actual HP and any nearby opponent healing separately.
- Confirm progress resumes after a blocked chase. Check retreat, repeated
  corrections, stop, results and lobby restoration. Record failures even
  if recoveries stays zero.

## 1.7.1 rolling update

Keep the worker on `ghcr.io/fczavian/darkmc-testing:1.7`. Refresh the
image on the worker host when idle and verify MCP status reports 1.7.1.
A cached 1.7.0 image may survive a restart if the host skips pulls.
The previous image digest was
`sha256:07aaa723cc6d2639949702e4e95684d59e32fff1ff6aec8e9012472cbf3e70d7`.
Retain the prior image locally for rollback before refreshing.

The 1.7.0 baseline was 6 registered hits in 32 swings over 1408 controller
ticks. Of 74 incoming impacts, only three reached five ticks without a
forced move. The console showed 63 NoSlow, 13 Simulation, 8 AntiKB,
6 MultiActionsC and one Reach line. These are log lines, not a count of
canceled attacks. The local physics tests use an in-memory client on a flat
floor. Repeat live measurements before drawing conclusions about Grim.

The controller now runs on duelInput before physics integration. Recheck
the Mineflayer PlayerState control reference and attribute mapping if
dependencies change. The slowdown applies to the duel controller's eating
and drinking actions. Splash potions are instant.
