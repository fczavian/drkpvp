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
const sent = []
client.write = (name, p) => {
  if (name === "player_input") sent.push(p.inputs)
}
bot.setControlState("back", true)
bot.setControlState("right", true)
bot.emit("physicsTick")
bot.emit("physicsTick")
bot.clearControlStates()
bot.emit("physicsTick")
assert.equal(sent.length, 2)
assert.ok(sent[0].backward && sent[0].right && !sent[0].forward)
assert.ok(Object.values(sent[1]).every((v) => !v))
bot.emit("end")
console.log(
  "PASS real Mineflayer velocity, teleport deltas, input transitions and release",
)
