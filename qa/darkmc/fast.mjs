import assert from "node:assert/strict"
import { EventEmitter } from "node:events"
import { route, spar, stop, exclusive } from "../../DarkMC/fast.mjs"
const b = Object.assign(new EventEmitter(), {
  username: "PracticeQA1",
  inventory: { slots: { 36: { name: "netherite_sword" } } },
  clearControlStates() {
    this.cleared = true
  },
  setQuickBarSlot(i) {
    this.quickBarSlot = i
  },
  activateItem() {
    this.currentWindow = { id: 1, inventoryStart: 54 }
  },
  async clickWindow(i) {
    assert.equal(i, 10)
    let id = this.currentWindow.id + 1
    this.currentWindow = id <= 4 ? { id, inventoryStart: 54 } : null
  },
})
const labels = ["opite", "netherite_sword", "Obsidian Court", "Best of 1"]
const state = () => ({
  menu: b.currentWindow && {
    items: [[10, "icon", 1, labels[b.currentWindow.id - 1]]],
  },
})
const result = await exclusive(b, (s) =>
  route(b, [{ hotbar: 0 }, ...labels.map((label) => ({ label }))], state, s),
)
assert.equal(result.trace.length, 5)
console.log("simulated menu ms", result.elapsedMs)
b.activateItem()
await assert.rejects(
  exclusive(b, (s) => route(b, [{ label: "wrong" }], state, s)),
  /mismatch/,
)
assert.equal(b.currentWindow.id, 1)
b.currentWindow = null
const pos = {
  x: 0,
  y: 0,
  z: 0,
  clone() {
    return this
  },
  distanceTo(p) {
    return Math.abs(this.z - p.z)
  },
  offset(x, y, z) {
    return { ...this, x, y, z: this.z + z }
  },
}
const e = { position: pos.offset(0, 0, -2.5), id: 2, uuid: "qa", isValid: true }
Object.assign(b, {
  health: 20,
  entity: { position: pos, yaw: 0 },
  players: { PracticeQA2: { entity: e } },
  look() {},
  blockAt(p) {
    return { boundingBox: p.y < 0 ? "block" : "empty" }
  },
  setControlState() {},
  entityAtCursor() {
    return e
  },
  attack(target) {
    assert.equal(target, e)
  },
})
const bots = new Map([
  [
    "PracticeQA2",
    { username: "PracticeQA2", entity: e, _client: { uuid: "qa" } },
  ],
])
const run = (ms) => exclusive(b, (s) => spar(b, bots, ms, s))
const stats = await run(1000)
console.log(stats)
assert.equal(stats.swings, 2)
b.entityAtCursor = () => ({})
assert.equal((await run(100)).swings, 0)
const active = run(5000)
await assert.rejects(run(100), /busy/)
stop(b)
await assert.rejects(active, /abort/i)
assert.ok(b.cleared)
e.uuid = "different"
await assert.rejects(run(100), /verified/)
console.log("PASS")
