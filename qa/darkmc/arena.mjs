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
      return point(x, y, z)
    },
    offset(a, b, c) {
      return point(x + a, y + b, z + c)
    },
    distanceTo(p) {
      return Math.hypot(x - p.x, y - p.y, z - p.z)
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
    b.emit("physicsTick")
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
