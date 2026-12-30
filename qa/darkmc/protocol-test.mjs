import { arena } from "./arena.mjs"
import { syncPhysics } from "./sync.mjs"
import { EventEmitter, once } from "node:events"
import assert from "node:assert/strict"
import mf from "mineflayer"
import { Vec3 } from "vec3"
import codec from "minecraft-protocol/src/datatypes/lpVec3.js"
const client = Object.assign(new EventEmitter(), {
  version: "1.21.11",
  state: "play",
  write() {},
  registerChannel() {},
})
const bot = mf.createBot({
  client,
  version: client.version,
  username: "PracticeQA1",
  loadInternalPlugins: false,
  plugins: { entities: true, physics: true },
})
bot.loadPlugin(syncPhysics)
await once(bot, "inject_allowed")
bot.entity = bot.entities[1] = {
  id: 1,
  velocity: new Vec3(0, 0, 0),
  position: new Vec3(0, 0, 0),
  yaw: 0,
  pitch: 0,
}
const wire = Buffer.alloc(32)
codec[1]({ x: 0.35, y: 0.4, z: -0.16 }, wire, 0)
const velocity = codec[0](wire, 0).value
client.emit("entity_velocity", { entityId: 1, velocity })
console.log("decoded", velocity, "applied", bot.entity.velocity)
assert.ok(Math.abs(bot.entity.velocity.y - 0.4) < 0.0001)
bot._replyOnNextTick = () => {}
const teleport = {
  x: 2,
  y: 1,
  z: 3,
  dx: 0.2,
  dy: -0.1,
  dz: 0,
  yaw: 0,
  pitch: 0,
  flags: { x: true, dy: true },
}
client.emit("position", teleport)
assert.equal(bot.entity.velocity.x, 0.2)
assert.equal(bot.entity.velocity.y, velocity.y - 0.1)
assert.equal(bot.entity.velocity.z, 0)
client.emit("entity_velocity", { entityId: 1, velocity })
assert.equal(bot.entity.velocity.z, velocity.z)
import { PlayerState } from "prismarine-physics"
bot.inventory = { slots: [] }
bot.entity.effects = {}
bot.entity.onGround = true
bot.entity.position.set(0, 64, 0)
bot.entity.velocity.set(0, 0, 0)
bot.entity.yaw = 0
const world = {
  getBlock(pos) {
    const position = pos.floored()
    return position.y < 64
      ? {
          type: 1,
          position,
          shapes: [[0, 0, 0, 1, 1, 1]],
          boundingBox: "block",
        }
      : { type: 0, position, shapes: [], boundingBox: "empty" }
  },
}
function step() {
  const state = new PlayerState(bot, bot.controlState)
  return bot.physics.simulatePlayer(state, world)
}
const moveTo = (y) =>
  client.emit("position", {
    ...teleport,
    flags: {},
    x: 0,
    y,
    z: 0,
    dx: 0,
    dy: 0,
    dz: 0,
  })
bot.jumpQueued = true
moveTo(64.35)
assert.equal(step().onGround, false)
assert.equal(bot.jumpQueued, false)
moveTo(64)
assert.equal(step().onGround, true)
moveTo(64)
client.emit("entity_velocity", { entityId: 1, velocity })
const lifted = step()
assert.equal(lifted.onGround, false)
assert.ok(Math.abs(lifted.pos.y - 64 - velocity.y) < 1e-6)
moveTo(64)
bot.entity.yaw = 0
console.log(
  "PASS corrected floor, airborne relocation and later server impulse",
)
const sent = []
client.write = (name, p) => {
  if (name === "player_input") sent.push(p.inputs)
}
client.emit("entity_velocity", {
  entityId: 1,
  velocity: new Vec3(0.002, 0.35, 0.25),
})
const angled = step()
assert.ok(Math.abs(angled.pos.x - 0.002) < 1e-8)
assert.equal(bot.physics.negligeableVelocity, 0.003)
bot.entity.velocity.set(0.001, 0, 0.001)
assert.equal(step().pos.x, 0)
bot.entity.velocity.set(0, 0, 0)
console.log("PASS angled knockback and horizontal rest threshold")
bot.setControlState("back", true)
bot.setControlState("right", true)
step()
step()
bot.clearControlStates()
step()
assert.equal(sent.length, 2)
assert.ok(sent[0].backward && sent[0].right && !sent[0].forward)
assert.ok(Object.values(sent[1]).every((v) => !v))
bot.once("duelInput", () => {
  bot.setControlState("forward", true)
})
const walk = step()
assert.ok(walk.pos.z < -0.09 && walk.pos.z > -0.11)
bot.duelConsuming = true
const slow = step()
assert.ok(Math.abs(slow.pos.z / walk.pos.z - 0.2) < 1e-6)
bot.setControlState("left", true)
const diagonal = step()
assert.ok(
  Math.abs(Math.hypot(diagonal.pos.x, diagonal.pos.z) + slow.pos.z) < 1e-6,
)
client.emit("entity_velocity", { entityId: 1, velocity })
const pushed = step()
for (const axis of ["x", "y", "z"])
  assert.ok(
    Math.abs(pushed.pos[axis] - diagonal.pos[axis] - velocity[axis]) < 1e-6,
  )
bot.entity.velocity.set(0, 0, 0)
bot.duelConsuming = false
bot.setControlState("left", false)
const attribute = {
  value: 0.1,
  modifiers: [
    { uuid: "minecraft:sprinting", operation: 2, amount: 0.3 },
    { uuid: "minecraft:effect.speed", operation: 2, amount: 0.4 },
  ],
}
bot.entity.attributes = { "generic.movement_speed": attribute }
bot.setControlState("sprint", true)
assert.ok(Math.abs(step().pos.z / walk.pos.z - 1.4 * 1.3) < 1e-5)
assert.equal(attribute.modifiers.length, 2)
console.log(
  "PASS simulated 20% use input, diagonal speed, independent knockback and speed effects",
)
// Exercise the controller on actual integrated gravity and jump velocity.
bot.clearControlStates()
bot.entity.attributes = {}
bot.entity.velocity.set(0, -0.0784, 0)
bot.entity.position.set(0, 64, 0)
bot.entity.yaw = 0
bot.username = "PracticeQA1"
bot.health = 20
bot.quickBarSlot = 0
bot.inventory.slots[36] = { name: "netherite_sword" }
bot.blockAt = (pos) => {
  const block = world.getBlock(pos)
  return { ...block, name: block.type === 0 ? "air" : "stone" }
}
const target = {
  username: "opite",
  uuid: "opite-id",
  isValid: true,
  position: new Vec3(0, 64, -2.2),
}
bot.players.opite = { entity: target, uuid: target.uuid }
bot.entityAtCursor = () => target
const strikes = []
bot.attack = () => strikes.push([bot.entity.position.y, bot.entity.velocity.y])
let time = 0
arena(bot, () => time)
for (const line of [
  "Team 2 • opite",
  "Team 1 • PracticeQA1",
  "Obsidian Court • Round 1 • Team 1",
])
  bot.emit("messagestr", "DARK PVP › " + line, "system")
function integrate() {
  time += 50
  target.position.x = bot.entity.position.x
  step().apply(bot)
}
for (let i = 0; i < 118; i++) integrate()
assert.equal(bot.pilot.critJumps, 1)
assert.ok(strikes[1]?.[0] > 64 && strikes[1][1] < 0)
assert.equal(bot.pilot.fallingSwings, 1)
bot.emit("entityCriticalEffect", target)
bot.emit("entityHurt", target, bot.entity)
for (let i = 0; i < 18 && strikes.length < 3; i++) integrate()
assert.equal(bot.pilot.chainJumps, 1)
assert.ok(strikes[2]?.[1] < 0)
bot.emit("entityHurt", target, bot.entity)
assert.equal(bot.pilot.critEffects, 1)
bot.emit("entityCriticalEffect", target)
bot.emit("entityCriticalEffect", target)
assert.equal(bot.pilot.bestCritChain, 2)
assert.equal(bot.pilot.critEffects, 2)
console.log(
  "PASS second descent after landing, paired critical events and duplicate filtering",
)
for (let i = 0; i < 20 && strikes.length < 4; i++) integrate()
assert.equal(bot.pilot.thirdLaunches, 1)
assert.ok(strikes[3]?.[1] < 0)
assert.equal(bot.pilot.tripleChains, 0)
bot.emit("entityHurt", target, bot.entity)
bot.emit("entityCriticalEffect", target)
assert.equal(bot.pilot.bestCritChain, 3)
assert.equal(bot.pilot.tripleChains, 1)
console.log(
  "PASS third descending strike with simulated damage and crit confirmations",
)
const before = bot.entity.position.clone()
client.emit("entity_velocity", { entityId: 1, velocity })
integrate()
const delta = bot.entity.position.minus(before)
for (const axis of ["x", "y", "z"])
  assert.ok(Math.abs(delta[axis] - velocity[axis]) < 1e-6)
assert.equal(bot.pilot.impulses, 1)
console.log(
  "PASS integrated jump, descending sword attempt, and unscaled server impulse",
)
bot.entity.onGround = true
bot.entity.velocity.set(0, -0.0784, 0)
bot.entity.position.set(0, 64, 0)
bot.entity.yaw = 0
bot.inventory.slots[39] = { name: "golden_apple", count: 5 }
bot.setQuickBarSlot = (i) => {
  bot.quickBarSlot = i
}
bot.activateItem = () => {}
bot.deactivateItem = () => {}
bot.health = 13
bot.setControlState("sprint", true)
bot.setControlState("jump", true)
const n = strikes.length
for (let i = 0; i < 32; i++) {
  if (i === 12) bot.health = 9
  integrate()
  assert.equal(bot.duelConsuming, true)
  assert.ok(!bot.controlState.sprint && !bot.controlState.jump)
  assert.equal(bot.entity.position.y, 64)
}
assert.ok(bot.entity.position.z > 0.8 && bot.entity.position.z < 1.5)
assert.equal(strikes.length, n)
bot.inventory.slots[39].count--
bot.health = 17
integrate()
assert.equal(bot.pilot.applesFinished, 1)
assert.equal(bot.quickBarSlot, 0)
assert.ok(!bot.duelConsuming)
console.log(
  "PASS 32 integrated retreat ticks, no stale sprint/jump and one completed apple",
)
bot.emit("end")
console.log(
  "PASS real Mineflayer velocity, teleport deltas, input transitions and release",
)
