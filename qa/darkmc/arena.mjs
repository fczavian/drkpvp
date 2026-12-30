import { arena } from "../../DarkMC/arena.mjs"
import { EventEmitter } from "node:events"
import assert from "node:assert/strict"
let now = 0,
  swings = 0,
  keys = {},
  used = [],
  blocked = false,
  hit = true
function point(x, y, z) {
  return {
    x,
    y,
    z,
    clone() {
      return point(this.x, this.y, this.z)
    },
    offset(a, b, c) {
      return point(this.x + a, this.y + b, this.z + c)
    },
    distanceTo(p) {
      return Math.hypot(this.x - p.x, this.y - p.y, this.z - p.z)
    },
  }
}
const opponent = {
  username: "opite",
  uuid: "one",
  position: point(0, 0, 40),
  isValid: true,
}
const slots = Array(36)
  .fill(null)
  .concat(
    [
      "netherite_sword",
      "netherite_axe",
      "ender_pearl",
      "golden_apple",
      "experience_bottle",
      "potion",
      "potion",
      "potion",
      "totem_of_undying",
    ].map((name) => ({ name })),
  )
const b = Object.assign(new EventEmitter(), {
  username: "PracticeQA1",
  players: { opite: { entity: opponent, uuid: "one" } },
  health: 20,
  inventory: { slots },
  entity: { position: point(0, 0, 0), yaw: 0, pitch: 0, onGround: true },
  clearControlStates() {
    keys = {}
  },
  setControlState(k, v) {
    keys[k] = v
  },
  setQuickBarSlot(i) {
    this.quickBarSlot = i
  },
  activateItem() {
    used.push(this.quickBarSlot)
  },
  deactivateItem() {},
  async look(y, p) {
    this.entity.yaw = y
    this.entity.pitch = p
  },
  blockAt(q) {
    return {
      boundingBox: q.y < 0 || (blocked && q.z > 0.9) ? "block" : "empty",
      name: "stone",
    }
  },
  entityAtCursor() {
    return hit ? opponent : {}
  },
  attack(e) {
    assert.equal(e, opponent)
    swings++
  },
})
b._client = new EventEmitter()
b.entity.id = 1
arena(b, () => now)
const msg = (s, k = "system") => b.emit("messagestr", "DARK PVP › " + s, k)
function round(kind) {
  for (const s of [
    "Team 2 • opite",
    "Team 1 • PracticeQA1",
    "Obsidian Court • Round 1 • Team 1",
  ])
    msg(s, kind)
}
function ticks(n) {
  while (n--) {
    now += 50
    b.emit("duelInput")
  }
}
round("chat")
assert.ok(!b.isFighting())
round()
ticks(99)
assert.deepEqual(used, [7, 6])
assert.equal(swings, 0)
ticks(10)
assert.ok(keys.sprint && keys.forward)
blocked = true
ticks(1)
assert.ok(keys.left || keys.right)
blocked = false
opponent.position = point(0, 0, 2.5)
ticks(20)
assert.equal(swings, 2)
hit = false
ticks(20)
assert.equal(swings, 2)
b.health = 10
ticks(1)
assert.equal(used.at(-1), 3)
msg("Victory • 2 hits")
assert.ok(!b.isFighting())
assert.deepEqual(keys, {})
round()
b.autoDuel(false)
round()
assert.ok(!b.isFighting())
b.autoDuel(true)
round()
b.emit("death")
assert.ok(!b.isFighting())
round()
b.emit("windowOpen")
assert.ok(!b.isFighting())
console.log(
  "PASS autonomous round, tracking, obstacle, swings, collision, healing, stop and cleanup",
)

round()
opponent.position = point(0, 0, 3.4)
b.health = 20
hit = true
ticks(110)
let drives = 0
for (let i = 0; i < 60; i++) {
  ticks(1)
  if (keys.forward && keys.sprint) drives++
}
assert.ok(drives >= 40, "recovery must leave time for a forward retry")
assert.ok(b.pilot.recoveries > 0)
b.entity.onGround = false
b.entity.position = point(0, 1.15, -1)
b.entity.velocity = point(0, 0.1, -0.35)
ticks(1)
assert.ok(keys.forward && !keys.jump && !keys.left && !keys.right)
assert.equal(b.entity.velocity.z, -0.35)
b.entity.onGround = true
b.entity.position = point(0, 0, 0)
const floor = b.blockAt
b.blockAt = (q) => (q.z > 0.9 && q.y < 1 ? { boundingBox: "block" } : floor(q))
ticks(1)
assert.ok(keys.jump && keys.forward)
blocked = true
b.blockAt = (q) => (q.x > 0.8 ? { boundingBox: "block" } : floor(q))
ticks(2)
assert.ok(!keys.forward && keys.right && !keys.left)
blocked = false
b.blockAt = floor
opponent.position = point(1, 0, 2.6)
const beforeTurn = b.entity.yaw
ticks(1)
assert.ok(Math.abs(b.entity.yaw - beforeTurn) < 0.35)
ticks(4)
assert.equal(b.pilot.swings, 1)
opponent.isValid = false
ticks(1)
assert.deepEqual(keys, {})
b.emit("respawn")
assert.ok(!b.isFighting())
console.log(
  "PASS stalled chase, airborne pursuit, steps, side exit, moving target and loss",
)

opponent.isValid = true
opponent.position = point(0, 0, 1.6)
b.entity.velocity = point(0, 0, 0)
round()
ticks(120)
assert.ok(keys.back && !keys.forward && (keys.left || keys.right))
const firstSide = keys.left
ticks(9)
assert.equal(keys.left, firstSide)
b.emit("entityHurt", b.entity)
ticks(1)
assert.notEqual(keys.left, firstSide)
b.health = 13
ticks(10)
assert.equal(b.pilot.phase, "apple")
assert.ok(keys.back && !keys.left && !keys.right)
b.blockAt = (q) => (q.z < -0.8 ? { boundingBox: "empty" } : floor(q))
ticks(1)
assert.ok(!keys.back && (keys.left || keys.right))
b.blockAt = floor
const potion = (potionId) => ({
  name: "splash_potion",
  componentMap: new Map([
    ["potion_contents", { data: { potionId, customEffects: [] } }],
  ]),
})
slots[9] = potion(26)
slots[10] = potion(25)
slots[41] = { name: "glass_bottle" }
let swaps = []
b.clickWindow = async (src, dest, mode) => {
  swaps.push([src, dest, mode])
  ;[slots[src], slots[36 + dest]] = [slots[36 + dest], slots[src]]
}
b.health = 18
ticks(36)
await Promise.resolve()
await Promise.resolve()
assert.deepEqual(swaps, [[10, 5, 2]])
assert.equal(slots[10].name, "glass_bottle")
b.health = 7
b.entity.onGround = false
ticks(6)
assert.equal(b.pilot.splashes, 0)
b.entity.onGround = true
ticks(2)
assert.equal(b.pilot.splashes, 1)
assert.equal(used.at(-1), 5)
assert.ok(b.entity.pitch < -1.42 && keys.back)
slots[41] = null
b.health = 18
const n = swings
ticks(16)
assert.equal(swings, n)
ticks(3)
assert.equal(swings, n + 1)
b.emit("entityHurt", opponent, b.entity)
assert.equal(b.pilot.hurtEvents, 1)
assert.equal(b.pilot.attempts.at(-1).hurtTick, b.pilot.ticks)
ticks(10)
b.emit("entityHurt", opponent, {})
ticks(5)
assert.equal(swings, n + 1)
assert.equal(b.pilot.hurtEvents, 1)
ticks(5)
assert.equal(swings, n + 2)
b.emit("forcedMove")
assert.equal(b.pilot.corrections, 1)
b.entity.velocity = point(0, 0, -0.25)
opponent.position = point(0, 0, 2.25)
ticks(1)
assert.ok(keys.forward && !keys.back)
assert.equal(b.entity.velocity.z, -0.25)
ticks(25)
b.emit("entityHurt", b.entity, opponent)
b.entity.position = point(0, 0.3, -0.55)
ticks(5)
assert.deepEqual(b.pilot.impacts.at(-1), {
  tick: b.pilot.ticks - 5,
  ticks: 5,
  horizontal: 0.55,
  rise: 0.3,
})
b.entity.position = point(0, 0, 0)
b.entity.velocity = point(0, 0, 0)
slots[41] = potion(24)
b.health = 13
ticks(1)
assert.equal(b.pilot.phase, "apple")
b.health = 4
ticks(1)
assert.equal(b.pilot.phase, "splash")
b.autoDuel(false)
ticks(10)
assert.deepEqual(keys, {})
assert.equal(b.pilot.splashes, 1)
console.log(
  "PASS spacing, moving apples, unsafe retreat, refill, splash, attack gates, impulse and stop",
)

// Reproduce 1.6: all three drinks remain in the bar after countdown,
// and corrections arrive faster than the old 550 ms progress check.
b.autoDuel(true)
b.health = 20
slots[41] = { name: "potion" }
slots[10] = potion(25)
swaps = []
opponent.position = point(0, 0, 12)
round()
ticks(105)
await Promise.resolve()
await Promise.resolve()
assert.equal(swaps.length, 1)
assert.equal(slots[10].name, "potion")
const refillSlot = swaps[0][1]
assert.equal(slots[36 + refillSlot].name, "splash_potion")
assert.equal(slots[44].name, "totem_of_undying")
let sideSteps = 0,
  driving = 0
for (let i = 0; i < 60; i++) {
  if (i % 4 === 0) b.emit("forcedMove")
  ticks(1)
  if (keys.left || keys.right) sideSteps++
  if (keys.forward) driving++
}
assert.ok(sideSteps > 0 && driving >= 35 && b.pilot.recoveries > 0)
opponent.position = point(0, 0, 2.4)
b.emit("forcedMove")
ticks(1)
assert.equal(b.pilot.swings, 0)
assert.equal(b.pilot.pausedAttacks, 1)
ticks(1)
assert.equal(b.pilot.swings, 1)
b.emit("entityHurt", b.entity, opponent)
b.emit("forcedMove")
ticks(5)
assert.equal(b.pilot.impacts.at(-1).corrected, true)
assert.equal(b.pilot.impacts.at(-1).ticks, 5)
b.health = 6
ticks(8)
assert.equal(b.pilot.splashes, 1)
assert.equal(used.at(-1), refillSlot)
slots[36 + refillSlot] = null
ticks(1)
assert.equal(b.pilot.splashSpent, 1)
msg("Defeat • 1 hits")
assert.deepEqual(keys, {})
console.log(
  "PASS full bar rescue, correction storm, aim reset, impact tracking and splash use",
)

slots[39].count = 4
slots[10] = null
b.health = 20
opponent.position = point(0, 0, 2.96)
round()
ticks(125)
assert.equal(b.pilot.swings, 0)
opponent.position = point(0, 0, 2.55)
ticks(1)
assert.equal(b.pilot.swings, 1)
b.health = 12
ticks(1)
assert.equal(b.duelConsuming, true)
assert.ok(!keys.sprint && !keys.forward)
b.health = 18
slots[39].count--
ticks(1)
assert.equal(b.duelConsuming, false)
assert.equal(b.quickBarSlot, 0)
assert.equal(b.pilot.swings, 1)
ticks(13)
assert.equal(b.pilot.swings, 2)
slots[10] = potion(24)
ticks(1)
assert.equal(b.pilot.phase, "refill")
assert.deepEqual(keys, {})
ticks(1)
assert.deepEqual(keys, {})
await Promise.resolve()
await Promise.resolve()
assert.equal(b.pilot.refillAttempts, 1)
b.emit("death")
assert.equal(b.duelConsuming, false)
console.log(
  "PASS reach margin, eating slowdown lifecycle, sword reset and stationary inventory swap",
)

const openFloor = (q) =>
  q.y < 0
    ? { name: "stone", boundingBox: "block" }
    : { name: "air", boundingBox: "empty" }
b.blockAt = openFloor
slots[38].count = 16
b.health = 20
opponent.position = point(0, 0, 20)
b.entity.position = point(0, 0, 0)
b.entity.yaw = Math.PI
const cooldown = (n) =>
  b._client.emit("set_cooldown", {
    cooldownGroup: "minecraft:ender_pearl",
    cooldownTicks: n,
  })
round()
cooldown(300)
ticks(140)
assert.ok(b.pilot.chaseJumps > 0)
assert.equal(b.pilot.pearls, 0)
cooldown(0)
b.blockAt = (q) =>
  q.z > 6 && q.z < 8 ? { name: "stone", boundingBox: "block" } : openFloor(q)
ticks(6)
assert.equal(b.pilot.pearls, 0)
b.blockAt = (q) =>
  q.z > 15 ? { name: "air", boundingBox: "empty" } : openFloor(q)
ticks(6)
assert.equal(b.pilot.pearls, 0)
b.blockAt = openFloor
b.health = 15
ticks(5)
assert.equal(b.pilot.pearls, 0)
assert.equal(b.pilot.phase, "apple")
b._client.emit("entity_status", { entityId: 1, entityStatus: 9 })
b.health = 20
ticks(6)
assert.equal(b.pilot.pearls, 1)
assert.equal(used.at(-1), 2)
slots[38].count--
ticks(40)
assert.equal(b.pilot.pearlsSpent, 1)
assert.equal(b.pilot.pearls, 1)
assert.equal(b.quickBarSlot, 0)
b.blockAt = floor
ticks(55)
b.blockAt = openFloor
opponent.position = point(0, 0, 2.25)
ticks(3)
assert.equal(b.pilot.swings, 1)
ticks(4)
assert.equal(b.pilot.critJumps, 1)
assert.ok(keys.jump && !keys.sprint)
b.entity.onGround = false
for (let i = 1; i <= 7; i++) {
  b.entity.position = point(0, i * 0.14, 0)
  b.entity.velocity = point(0, 0.14, 0)
  ticks(1)
}
assert.equal(b.pilot.swings, 1)
b.entity.velocity = point(0, -0.14, 0)
b.entity.position = point(0, 0.84, 0)
ticks(1)
assert.equal(b.pilot.fallingSwings, 1)
assert.equal(b.pilot.swings, 2)
b.emit("entityHurt", opponent, b.entity)
ticks(10)
b.entity.velocity = point(0, 0.4, -0.3)
b.emit("duelImpulse")
ticks(1)
assert.deepEqual(keys, {})
assert.equal(b.entity.velocity.y, 0.4)
assert.equal(b.pilot.phase, "knockback")
ticks(2)
assert.equal(b.pilot.swings, 2)
b.entity.position.y -= 0.1
b.entity.velocity.y = -0.1
ticks(1)
assert.equal(b.pilot.fallingSwings, 2)
b.entity.onGround = true
b.entity.position = point(0, 0, 0)
b.entity.velocity = point(0, 0, 0)
b.health = 12
ticks(1)
assert.ok(b.duelConsuming)
b._client.emit("entity_status", { entityId: 2, entityStatus: 9 })
assert.ok(b.duelConsuming)
b._client.emit("entity_status", { entityId: 1, entityStatus: 9 })
assert.ok(!b.duelConsuming)
b.emit("death")
console.log(
  "PASS pearl safety, server cooldown, run jumps, falling strike, impulse coast and item completion",
)

// Replay the 1.7.2 failure: dropping through ten HP while eating used
// to discard the apple progress immediately, even near completion.
b.health = 20
opponent.position = point(0, 0, 2.2)
slots[39].count = 8
slots[41] = potion(25)
round()
ticks(110)
b.health = 13
ticks(1)
const priorSwings = b.pilot.swings
b.health = 9
ticks(22)
b.health = 4
ticks(9)
assert.equal(b.pilot.phase, "apple")
assert.equal(b.pilot.swings, priorSwings)
assert.equal(b.pilot.splashes, 0)
slots[39].count--
b.health = 12
ticks(1)
b._client.emit("entity_status", { entityId: 1, entityStatus: 9 })
assert.equal(b.pilot.applesFinished, 1)
assert.equal(b.pilot.appleInterruptions, 0)
assert.equal(b.duelConsuming, false)
ticks(16)
b.health = 6
ticks(2)
assert.equal(b.pilot.phase, "splash")
b.health = 13
ticks(1)
assert.equal(b.pilot.splashCancelled, 1)
assert.equal(b.pilot.splashes, 0)
ticks(8)
b.health = 6
ticks(10)
assert.equal(b.pilot.splashes, 1)
slots[41] = null
b.health = 16
ticks(1)
assert.equal(b.pilot.splashHistory[0].peak, 16)
slots[41] = potion(25)
b.health = 6
ticks(23)
assert.equal(b.pilot.splashes, 1)
b.health = 20
ticks(50)
b.health = 13
ticks(1)
assert.ok(b.duelConsuming)
b.health = 4
ticks(1)
assert.equal(b.pilot.lastApple, "emergency")
assert.equal(b.pilot.appleInterruptions, 1)
assert.equal(b.pilot.phase, "splash")
b.emit("death")
assert.equal(b.duelConsuming, false)
console.log(
  "PASS apple commitment, emergency exit, splash cancellation, feedback and reserve pacing",
)

b.health = 20
slots[45] = null
slots[41] = potion(25)
const hands = []
b.activateItem = (off) => hands.push(off)
round()
ticks(110)
assert.deepEqual(swaps.at(-1), [45, 3, 2])
assert.equal(slots[45].name, "golden_apple")
b.health = 13
ticks(32)
assert.equal(hands.at(-1), true)
assert.equal(b.quickBarSlot, 0)
assert.ok(b.duelConsuming)
const heldSwings = swings
slots[45].count--
b.health = 19
ticks(1)
assert.equal(b.pilot.applesFinished, 1)
assert.equal(swings, heldSwings + 1)
b.emit("death")
slots[39] = slots[45]
slots[45] = { name: "totem_of_undying" }
const beforeStage = swaps.length
round()
ticks(110)
b.health = 13
ticks(1)
assert.equal(swaps.length, beforeStage)
assert.equal(hands.at(-1), false)
assert.equal(b.quickBarSlot, 3)
assert.equal(slots[45].name, "totem_of_undying")
b.emit("death")
console.log(
  "PASS offhand apple, immediate eligible counterattack and protected totem",
)

b.health = 20
opponent.position = point(0, 0, 2.4)
round()
ticks(120)
for (const x of [-0.14, -0.28, -0.42]) {
  opponent.position.x = x
  ticks(1)
}
assert.ok(keys.right && !keys.left)
opponent.position.x = -0.23
ticks(1)
assert.ok(keys.right)
for (let i = 0; i < 6; i++) {
  opponent.position.x += 0.13
  ticks(1)
}
assert.ok(keys.left && !keys.right)
for (const [z, drive] of [
  [2.7, true],
  [2.56, true],
  [2.59, true],
  [2.35, false],
  [2.39, false],
]) {
  opponent.position = point(0, 0, z)
  ticks(1)
  assert.equal(keys.forward, drive)
}
b.emit("death")
console.log(
  "PASS crossing pursuit, reversal damping and stable closing distance",
)

opponent.position = point(0, 0, 2.86)
b.health = 20
round()
ticks(120)
assert.equal(b.pilot.swings, 0)
opponent.position.z = 2.25
ticks(1)
assert.equal(b.pilot.swings, 1)
b.emit("entityHurt", opponent, b.entity)
ticks(1)
assert.ok(keys.back && !keys.forward)
ticks(2)
assert.ok(!keys.back)
assert.equal(b.pilot.spacingTaps, 1)
b.emit("forcedMove")
ticks(1)
b.jumpQueued = true
b.emit("forcedMove")
ticks(1)
assert.equal(b.pilot.phase, "resync")
assert.equal(b.jumpQueued, false)
assert.deepEqual(keys, {})
ticks(2)
assert.equal(b.pilot.phase, "melee")
b.emit("death")
console.log("PASS reach margin, confirmed S-tap and correction burst recovery")

slots[41] = potion(25)
slots[42] = null
slots[9] = potion(25)
opponent.position.z = 7
round()
ticks(110)
await Promise.resolve()
await Promise.resolve()
assert.equal(
  slots.slice(36, 45).filter((x) => x?.name === "splash_potion").length,
  2,
)
opponent.position.z = 2.6
b.health = 3
for (let i = 0; i < 12 && !b.pilot.splashes; i++) ticks(1)
assert.equal(b.pilot.splashes, 1)
slots[41] = null
b.emit("duelImpulse")
ticks(1)
assert.equal(b.pilot.splashSpent, 1)
ticks(12)
assert.equal(b.pilot.splashes, 1)
ticks(7)
assert.equal(b.pilot.splashes, 2)
assert.equal(b.pilot.followupPots, 1)
b.emit("death")
console.log("PASS reserve staging, impulse feedback and emergency double pot")

b.health = 20
opponent.position = point(0, 0, 3.05)
round()
ticks(110)
for (let i = 0; i < 5; i++) {
  opponent.position.z -= 0.16
  ticks(1)
}
assert.equal(b.pilot.strategy, "space")
assert.ok(keys.back && !keys.forward)
for (let i = 0; i < 5; i++) {
  opponent.position.z += 0.16
  ticks(1)
}
assert.equal(b.pilot.strategy, "pursue")
assert.ok(keys.forward && !keys.back)
assert.ok(b.pilot.rangeHolds > 0)
opponent.position.z = 2.22
ticks(12)
for (let i = 0; i < 3; i++) {
  b.emit("entityHurt", b.entity, opponent)
  ticks(10)
  if (i < 2) ticks(3)
}
assert.equal(b.pilot.strikeInterval, 13)
assert.equal(b.pilot.strategy, "space")
assert.ok(keys.back)
ticks(8)
assert.equal(b.pilot.strategy, "balanced")
b.emit("death")
round()
ticks(110)
assert.equal(b.pilot.strikeInterval, undefined)
assert.equal(b.pilot.defensiveTicks, 0)
for (let i = 0; i < 3; i++) {
  b.emit("forcedMove")
  ticks(5)
}
assert.ok(!keys.left && !keys.right && !keys.jump)
opponent.position.z = 3.1
b.entity.onGround = false
b.entity.velocity = point(0, 0.22, -0.26)
b.emit("duelImpulse")
ticks(3)
assert.equal(b.pilot.impulseHolds, 2)
assert.ok(!keys.forward)
assert.equal(b.entity.velocity.z, -0.26)
ticks(1)
assert.ok(keys.forward)
opponent.position.z = 2.22
b.entity.onGround = true
b.entity.velocity = point(0, 0, 0)
ticks(20)
assert.ok(keys.left || keys.right)
b.emit("death")
console.log(
  "PASS rush reversal, learned strike spacing, round reset and correction recovery",
)

const metadataKeys = []
metadataKeys[8] = "living_entity_flags"
metadataKeys[17] = "player_absorption"
b.registry = {
  entitiesByName: { player: { metadataKeys } },
  effectsByName: {
    Regeneration: { id: 9 },
    Blindness: { id: 14 },
    FireResistance: { id: 11 },
    Wither: { id: 19 },
    Absorption: { id: 21 },
  },
}
b.entity.metadata = {}
b.entity.effects = {}
b.food = 20
b.foodSaturation = 5
slots[41] = potion(25)
slots[39] = { name: "golden_apple", count: 8 }
opponent.position = point(0, 0, 5)
b.health = 20
round()
ticks(110)
b.health = 15
ticks(10)
assert.equal(b.pilot.recovery, "saturation")
assert.equal(b.pilot.apples, 0)
b.health = 16
ticks(8)
assert.equal(b.pilot.apples, 0)
ticks(6)
assert.equal(b.pilot.apples, 1)
b.entity.metadata[8] = 1
slots[39].count--
ticks(2)
assert.equal(b.pilot.phase, "release")
assert.deepEqual(keys, {})
b.entity.metadata[8] = 0
ticks(1)
assert.equal(b.pilot.phase, "chase")
b.emit("death")

b.health = 20
b.food = 6
opponent.position.z = 5
round()
ticks(110)
assert.ok(!keys.sprint && !keys.jump)
opponent.position.z = 9
ticks(1)
assert.equal(b.pilot.appleReason, "food")
assert.ok(b.duelConsuming)
b.emit("death")
b.food = 20
b.foodSaturation = 0
b.entity.effects[14] = { duration: 80 }
round()
ticks(110)
assert.ok(!keys.sprint && !keys.jump)
delete b.entity.effects[14]
ticks(1)
assert.ok(keys.sprint)
b.emit("death")

opponent.position.z = 2.5
b.entity.effects = { 9: { duration: 100 }, 21: { duration: 2400 } }
b.entity.metadata[17] = 4
round()
ticks(110)
b.health = 7
ticks(6)
assert.equal(b.pilot.splashes, 0)
assert.equal(b.pilot.apples, 0)
b.entity.metadata[17] = 0
ticks(10)
assert.equal(b.pilot.splashes, 1)
b.emit("death")
b.entity.metadata[17] = 16
b.entity.metadata[0] = 1
b.entity.effects[11] = { duration: 100 }
b.health = 20
round()
ticks(110)
assert.equal(b.pilot.vitals.draining, false)
b.entity.effects[19] = { duration: 80 }
ticks(1)
assert.equal(b.pilot.vitals.draining, true)
delete b.entity.effects[19]
b.health = 4
ticks(10)
assert.equal(b.pilot.splashes, 1)
b.emit("death")
console.log(
  "PASS saturation timeout, hand release, hunger, blindness, absorption depletion, fire resistance, wither and emergency override",
)

b.health = 20
b.entity.effects = {}
b.entity.metadata = {}
opponent.position = point(0, 0, 2.75)
round()
ticks(110)
opponent.position.y = 0.4
ticks(1)
assert.equal(b.pilot.dodges, 0)
opponent.position.y = 0.75
ticks(1)
assert.equal(b.pilot.strategy, "dodge")
assert.ok(keys.back && (keys.left || keys.right) && !keys.forward && !keys.jump)
ticks(2)
assert.equal(b.pilot.dodges, 1)
opponent.position.y = 0
ticks(1)
assert.notEqual(b.pilot.strategy, "dodge")
ticks(10)
b.emit("entityCriticalEffect", b.entity)
opponent.position.y = 1
ticks(1)
assert.equal(b.pilot.dodges, 1)
b.blockAt = (q) =>
  q.z < -0.8 ? { boundingBox: "empty", name: "air" } : openFloor(q)
opponent.position.y = 0.8
ticks(1)
assert.equal(b.pilot.dodges, 2)
assert.ok(!keys.back && (keys.left || keys.right))
b.emit("forcedMove")
ticks(1)
assert.notEqual(b.pilot.strategy, "dodge")
b.blockAt = openFloor
b.emit("death")
console.log(
  "PASS airborne threat, landing reset, incoming crit, ledge-safe sidestep and correction",
)

opponent.position = point(0, 0, 2.35)
round()
ticks(110)
b.emit("entityCriticalEffect", b.entity)
opponent.position.y = 0.38
ticks(1)
assert.equal(b.pilot.dodges, 1)
assert.ok(!keys.forward && !keys.jump)
opponent.position.y = 0
ticks(10)
b.emit("entityHurt", b.entity, opponent)
ticks(12)
b.emit("entityHurt", b.entity, opponent)
b.emit("duelImpulse")
ticks(1)
assert.deepEqual(keys, {})
ticks(1)
assert.equal(b.pilot.strategy, "break")
assert.equal(b.pilot.breakAttempts, 1)
assert.ok(keys.back && !keys.forward && !keys.jump)
b.emit("entityHurt", opponent, b.entity)
ticks(1)
assert.notEqual(b.pilot.strategy, "break")
b.emit("death")
console.log(
  "PASS early jump read, two-hit combo exit, impulse priority and counter reset",
)

b.health = 20
b.entity.effects = {}
b.registry.effectsByName.Speed = { id: 1 }
opponent.position = point(0, 0, 16)
slots[5] = { maxDurability: 400, durabilityUsed: 340 }
slots[41] = potion(25)
round()
ticks(101)
assert.equal(b.pilot.armorPct, 15)
assert.equal(b.pilot.armorLow, true)
const speed = { id: 1, duration: 110 }
b.entity.effects[1] = speed
b.emit("entityEffect", b.entity, speed)
slots[42] = { ...potion(13), name: "potion", count: 1 }
ticks(29)
assert.notEqual(b.pilot.phase, "buff")
ticks(1)
assert.equal(b.pilot.phase, "buff")
assert.equal(b.quickBarSlot, 6)
b.emit("death")
b._client.emit("update_time", { age: 100n })
now += 2000
b._client.emit("update_time", { age: 120n })
round()
ticks(1)
assert.equal(b.pilot.cooldownMs, 782)
b.emit("death")
console.log(
  "PASS armor warning, pre-expiry speed refresh and slow server cooldown",
)
