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

## 1.7.2 rolling update

Keep the same 1.7 tag. Verify the worker reports 1.7.2 after refresh.
The 1.7.1 baseline was 124 server hits on 245 swings in 5780 controller
ticks. Its console contained 79 NoSlow, 48 Simulation and 20 AntiKB lines.
Normalize by round duration. A pearl landing can also emit forcedMove.
The previous digest was sha256:f9a2a6670ef91f43f1981ddd98b50e696d9de5be96e45e4041844cf526903d72.

The duel controller uses hotbar pearls on clear level approaches at 14–32
blocks with at least 16 HP. A local 15 second minimum supplements server
cooldowns. Compare pearls and pearlsSpent with actual landing positions.
The arc estimate cannot guarantee a landing when entities or terrain change.
Check chaseJumps, critJumps and fallingSwings against server damage events.
A descending swing alone does not establish a critical hit. The local
integrated test runs Mineflayer physics with a simulated target and cursor.

Check that item use ends on the player's own completion signal, retreat uses
one direction, and an incoming impulse gets one simulation step without
steering or jumping. Review Grim with normal checks enabled.

## 1.7.3 rolling update

Keep the existing 1.7 image tag. Verify status reports 1.7.3 after the
worker pulls the image. The prior manifest was
sha256:ad60f552e9153fbfa5dc003f0964213dc249f3d21632007c7460385ebf9f451a.

The 1.7.2 round recorded 42 server hits in 42 swings, two observed apples
consumed in nine attempts and 20 splash items spent over 1516 ticks.
Grim logged three NoSlow and five Simulation lines. Compare multiple
rounds with the same kit and server settings.

- Compare applesFinished, appleInterruptions and lastApple against stack
  changes. The controller finishes through ordinary damage. At four HP
  or less it may interrupt before tick 22 for an available emergency splash.
- Confirm a target closing distance triggers retreat and a recovered player
  cancels a queued throw. Compare splashCancelled, splashSpent and the last
  six splashHistory entries. The peak records observed HP over 650 ms,
  including any regeneration and incoming damage. It cannot attribute healing
  exclusively to a potion or tell how much the opponent received.
- Check sword cooldown, unscaled velocity and any forced movement during
  use. The local integrated test simulates 32 retreat ticks and a stack
  decrement. Only a live result verifies server hit count and survival.

### 1.7.4 offhand healing

At 01:39–01:41 and 02:15–02:17 in the supplied montage, the player eats
with the sword still visible in the main hand. The clips show spacing
changes during use but cannot confirm server hit counts or potion efficiency.

After countdown buffs, try one number-key swap into an empty offhand.
Keep any occupied offhand intact and fall back to hotbar food. Track the
consumed stack in the correct hand. Keeping the sword equipped avoids
an extra 640 ms re-equip delay. Eating still blocks attacks, and normal
cooldown, cursor, range and correction checks apply after completion.

### 1.7.5 reactive footwork

The Medal clip at 00:35–00:43 shows a splash, offhand eating, separation
and re-engagement. Camera angles alone do not identify exact key inputs.
Replace periodic side flips with a filtered estimate of opponent travel
across the line of sight. Follow sustained crossings and pivot once after
damage against a stationary target. Keep terrain checks and impulse coasting.
Start closing beyond 2.58 blocks and release at 2.38, with earlier pursuit
on opening range. These are controller settings, not video measurements.

### 1.7.6 spacing, motion and healing

The 1.7.5 BUDDY run had 138 forced moves and 23 scoreboard hits from
39 swings. The vxhb run had 35 forced moves and 27 hits from 33 swings.
These counts do not establish why any individual swing missed.

* Preserve small components of angled horizontal movement. Clear stale
  jumps and give consecutive corrections a neutral simulation step.
* Limit cursor distance to 2.8 blocks (2.65 during correction recovery)
  and account for opening range. S-tap briefly after confirmed close hits
  when the retreat lane is clear. Use returning knockback airtime for a
  second descending attack only after recharge. Falling swings are not
  proof of critical damage.
* Adapt the Medal splash-to-apple sequence and handcam spacing to NethPot.
  Keep occupied offhands intact. Stock a spare splash during separation.
  Under recent close pressure start splash recovery at nine HP. A faster
  second splash needs confirmed consumption and HP still at four or less
  after 700 ms. Record consumption even while coasting.

Local fixtures cover these decisions. Compare scoreboard hits, corrections,
impacts, spacingTaps, followupPots and neutralTicks in a deployed round.

### 1.7.7 correction recovery and opponent adaptation

The opite 1.7.6 round recorded 66 of 72 corrections after tick 1905.
Snapshots show correlation with impulses, not a definitive packet-level cause.

* Recheck collision shapes after relocation before selecting ground or air
  acceleration. Preserve subsequent velocity packets and clear queued jumps.
* Three corrections within 40 ticks trigger conservative movement for 20
  ticks. Allow outward airborne knockback to settle before resuming pursuit.
* Track signed opponent travel each tick and estimate attack intervals from
  attributed damage. Two intervals support a short defensive spacing window.
  Round-local estimates reset on each new duel. No model files are written.
* Check separation and the existing cursor ray. An unconfirmed attempt
  temporarily tightens range. Inspect strategy, strikeInterval, defensiveTicks,
  impulseHolds and rangeHolds alongside scoreboard hits and forced moves.

Fixtures exercise controller decisions and Mineflayer physics. Check Grim
and scoreboard results separately in a deployed duel.

### 1.7.8 food, absorption and active hands

The [Java 1.21.11 item components](https://github.com/misode/mcmeta/blob/1.21.11-summary/item_components/data.json)
give both apples 4 nutrition and 9.6 saturation, capped by the resulting food level.
The packaged food table instead lists 76.8 saturation. Use the server's
update_health values and player_absorption metadata for decisions.

| Vanilla effect | Regular golden apple | Enchanted golden apple |
| --- | --- | --- |
| Regeneration II | 5 s | 20 s |
| Absorption | I, 4 HP for up to 120 s | IV, 16 HP for up to 120 s |
| Resistance I and Fire Resistance | None | 300 s each |

[Regeneration II](https://minecraft.wiki/w/Regeneration) heals one HP per 25 ticks.
[Absorption](https://minecraft.wiki/w/Absorption) is consumed first and does not refill
from red-heart healing. At 18+ [food](https://minecraft.wiki/w/Hunger), normal healing
can occur every 80 ticks. Full hunger with saturation permits faster recovery
every 10 ticks. Server rules and plugins can change these outcomes.

* Check actual HP gain in a safe gap. Wait at most 600 ms without progress
  and two seconds total. Do not wait under pressure or ongoing damage.
* Count at most four remaining absorption HP for combat decisions. Ignore
  that allowance while burning without protection, poisoned or withered.
  At four red HP or less keep emergency splash priority.
* Prefer regular hotbar apples, preserve occupied offhands, avoid sprinting
  while blind or at six food or less. Avoid spending enchanted apples solely
  on hunger unless sprint is unavailable due to food.
* A server-reported active hand after local completion pauses new actions.
  Attempt release once if needed. A persistent mismatch remains visible
  as waiting for hand release until cleared. Monitor pilot.vitals, recovery
  and appleReason. No Grim settings or server checks are modified.

Offline tests cover controlled inputs. Live packet timing and alert rates need
a deployed round. The earlier snapshots did not record food or absorption.

### 1.7.9 descending follow-ups and evasive steps

In the opite 1.7.8 trace, attempts 207, 224, 238 and 254 all received
damage feedback during a sequence of descending attacks. The old trace
cannot establish which attacks did critical damage.

After a confirmed falling hit, allow a safe landing to start another jump
250–550 ms into recharge. Retain cooldown, cursor, reach, headroom, health
and correction checks. Track chainJumps separately from critEffects.
Pair the target's critical animation with attributed damage for the same
attempt. bestCritChain counts adjacent paired strikes within 20 ticks of
each other. Servers can suppress animations.

Look for repeated upward movement or descent near the predicted attack
time or after an incoming critical animation. Stop pursuit briefly and
back off diagonally if terrain allows. A landing, correction, healing or
loss of tracking cancels the maneuver. dodges counts movement attempts,
not guaranteed misses. A height change alone cannot establish intent.

Offline tests use simulated events and real Mineflayer physics. Verify
critEffects, incomingCritEffects, chainJumps and dodges in deployed duels.

### 1.7.10 third strike and combo exits

The opite 1.7.9 trace had doubles at ticks 265/278 and 1340/1360.
The next attacks were 53 ticks later (apple sampled in between) and
18 ticks later (grounded). Snapshot spacing cannot resolve every decision.

A paired double now gets a third-strike opportunity during recharge
through 600 ms. Distinguish our own retreat from opponent travel at close
range. Anticipated timing alone no longer cancels the third setup.
Keep real threats, terrain, healing, corrections and cooldown authoritative.
Use early rise cues after recent critical effects or learned timing.
Two unanswered attributed hits 9–17 ticks apart open a short lateral
exit on landing. During repeated corrections require consecutive cursor
intersections before attacking.

Track thirdLaunches, tripleChains, breakAttempts and aimHolds. The
Mineflayer fixture uses simulated hit events. Measure live outcomes
separately and retain the 20-tick adjacent paired crit definition.
