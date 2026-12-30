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
