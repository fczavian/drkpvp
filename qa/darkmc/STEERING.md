# DarkMC 1.5 duel steering

The 1.4 controller failed the stationary 3.4-block regression. A 650 ms
sidestep could renew every 550 ms. The new controller gives the bot 250 ms
to sidestep and 550 ms to retry before checking again. Outside melee range
it pursues directly on clear ground. Airborne pursuit skips ground probes,
leaves velocity alone and resumes terrain checks on landing.

Run `bash qa/darkmc/smoke.sh` from the repo root. The simulated opponent,
floor and velocity test decisions only. The test does not simulate a server.

For live verification, follow HANDOFF.md access and backup steps. Check
worker status for 1.5.0, then run a QA duel before a requested rematch.
Compare pilot.range, grounded, yawError (radians), recoveries and motion
with server positions and confirmed hits. Motion.side is +1 left, -1 right
or 0. Motion.front is null in air, 0 blocked, 1 open or 2 step.
Check actual knockback displacement and corrections with Grim enabled.
Record the server result separately from local swing attempts.
