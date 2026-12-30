// Copy next to tools.mjs in a temporary test directory.
import { Client } from "@modelcontextprotocol/sdk/client/index.js"
import { InMemoryTransport } from "@modelcontextprotocol/sdk/inMemory.js"
import { EventEmitter } from "node:events"
import mf from "mineflayer"
import assert from "node:assert/strict"
import { makeServer } from "./tools.mjs"
const labels = ["player_head", "netherite_sword", "obsidian", "paper"]
const clicks = []
mf.createBot = ({ username }) => {
  const slots = Array(46).fill(null)
  slots[36] = { name: "iron_sword", count: 1 }
  const b = Object.assign(new EventEmitter(), {
    username,
    version: "1.21.11",
    _client: new EventEmitter(),
    physics: {simulatePlayer() {}},
    loadPlugin(plugin) {
      plugin(this)
      assert.equal(this._client.listenerCount("entity_velocity"), 1)
    },
    inventory: { slots },
    health: 20,
    entity: {
      onGround: true,
      position: {
        x: 0,
        y: 65,
        z: 0,
        offset() {
          return this
        },
      },
    },
    blockAt() {
      return { name: "stone" }
    },
    chat(value) {
      assert.equal(value, "/stats")
    },
    clearControlStates() {},
    setQuickBarSlot() {},
    activateItem() {
      open(0)
    },
    async clickWindow(slot) {
      clicks.push(slot)
      open(b.currentWindow.id)
    },
    quit() {
      b.emit("end")
    },
  })
  function open(index) {
    b.currentWindow = null
    if (index === labels.length) return
    setTimeout(() => {
      const items = Array(54).fill(null)
      items[index + 10] = { name: labels[index], count: 1 }
      b.currentWindow = {
        id: index + 1,
        inventoryStart: 54,
        title: "Menu",
        slots: items,
      }
    }, 120)
  }
  queueMicrotask(() => b.emit("spawn"))
  return b
}
const [a, b] = InMemoryTransport.createLinkedPair()
const server = makeServer(),
  client = new Client({ name: "test", version: "1" })
await server.connect(a)
await client.connect(b)
try {
  const bot = "PracticeQA1"
  const call = (name, args) =>
    client.callTool({ name, arguments: { bot, ...args } })
  assert.ok(!(await call("join", {})).isError)
  const result = await call("play", {
    action: "route",
    steps: [{ hotbar: 0 }, ...labels.map((label) => ({ label }))],
  })
  assert.ok(!result.isError, result.content[0].text)
  assert.deepEqual(clicks, [10, 11, 12, 13])
  console.log(
    "SDK simulated route ms",
    JSON.parse(result.content[0].text).elapsedMs,
  )
  assert.ok(
    (await call("play", { action: "route", steps: [{ hotbar: 9 }] })).isError,
  )
  assert.ok(
    (await call("play", { action: "command", command: "/stats\n/leave" }))
      .isError,
  )
  assert.ok(
    !(await call("play", { action: "command", command: "/stats", wait: 0 }))
      .isError,
  )
  await call("play", { action: "quit" })
} finally {
  await client.close()
  await server.close()
}
