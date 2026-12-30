# DarkMC 1.6 private duel checks

Run `bash qa/darkmc/smoke.sh` with Node 24. This exercises simulated combat,
Prismarine item and inventory handling, MCP routing and authentication.
The pinned Java 1.21.11 server registry report assigns potion IDs 24 and 25
to healing and strong healing. Recheck them before changing protocol versions.

## Live test

Keep the existing worker volume, bearer and startup command. When idle, switch
the worker image to ghcr.io/fczavian/darkmc-testing:1.6 and restart once.
Confirm status shows 1.6.0. Roll back to tag 1.5 if the worker fails to join.
Use a controlled private QA duel and record both participants' results.

- Compare pilot.swings to server result hits. The last 12 attempts include
  aim, ground and range. hurtTick associates a self-attributed opponent hurt
  event within 500 ms with the latest swing. The association is approximate.
  DarkCore also checks the opponent's damage immunity timer.
- Check pilot.motion.back and side during apple and splash phases. Compare
  inventory counts and HP before and after. Apples and splashes are attempts.
  Reserve one empty or glass bottle hotbar slot for refills. Test blocked
  retreat, a full bar, and an opponent standing inside splash radius.
- Each of the last six impacts measures net horizontal travel and maximum
  rise in blocks over up to five ticks after a hurt event. This includes
  steering. Interrupted samples have fewer ticks. Corrections count forcedMove
  events, including possible teleports. Check server logs independently.
- Verify cleanup after finish, stop, death and target loss. Record any
  prolonged stall separately from pilot.recoveries, which counts only
  triggered escape attempts.
