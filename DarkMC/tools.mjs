import { syncPhysics } from "./sync.mjs"
import { arena } from "./arena.mjs"
import { exclusive, stop, ready, route, spar, peer } from "./fast.mjs"
import chat from "prismarine-chat"
const Chat = chat("1.21.11")
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js"
import { z } from "zod"
import mf from "mineflayer"
import fs from "node:fs/promises"
import path from "node:path"
import { randomUUID } from "node:crypto"
import { setTimeout as sleep } from "node:timers/promises"
const host = process.env.MC_HOST || "127.0.0.1",
  port = Number(process.env.MC_PORT || 25574)
const bots = new Map(),
  id = z.enum(["PracticeQA1", "PracticeQA2"])
export function shutdown() {
  for (const b of bots.values()) b.quit()
}
export function makeServer() {
  const server = new McpServer({ name: "practice", version: "1.7.11" })
  function tool(name, inputSchema, fn) {
    server.registerTool(name, { inputSchema }, async (args) => {
      const result = await fn(args)
      return {
        content: [
          result?.type === "image"
            ? result
            : { type: "text", text: JSON.stringify(result) },
        ],
      }
    })
  }
  function state(b) {
    const w = b.currentWindow,
      p = b.entity?.position
    const items = (xs) =>
      xs.flatMap((i, n) =>
        i && i.name !== "black_stained_glass_pane"
          ? [
              [
                n,
                i.name,
                i.count,
                i.customName
                  ? Chat.fromNotch(i.customName).toString().slice(0, 128)
                  : null,
              ],
            ]
          : [],
      )
    return {
      at: p && [p.x, p.y, p.z].map((x) => +x.toFixed(1)),
      hp: b.health,
      pilot: b.pilot,
      ground: b.entity?.onGround,
      below: p && b.blockAt(p.offset(0, -0.1, 0))?.name,
      chat: b.log.slice(-5),
      bar: items(b.inventory.slots.slice(36, 45)),
      menu: w && {
        title: String(w.title),
        id: w.id,
        items: items(w.slots.slice(0, w.inventoryStart)),
      },
    }
  }
  tool("join", { bot: id }, async ({ bot }) => {
    if (bots.has(bot)) throw Error("Already connected")
    const b = mf.createBot({
      host,
      port,
      username: bot,
      auth: "offline",
      version: "1.21.11",
      hideErrors: true,
    })
    bots.set(bot, b)
    b.log = []
    arena(b)
    b.loadPlugin(syncPhysics)
    b.on("messagestr", (m) => {
      b.log.push(m.slice(0, 250))
      if (b.log.length > 10) b.log.shift()
    })
    b.on("error", (e) => console.error(e.message))
    b.once("end", () => {
      if (bots.get(bot) === b) bots.delete(bot)
    })
    await new Promise((resolve, reject) => {
      const t = setTimeout(() => {
        b.quit()
        reject(Error("Spawn timeout"))
      }, 25000)
      b.once("spawn", () => {
        clearTimeout(t)
        resolve()
      })
      b.once("end", (r) => {
        clearTimeout(t)
        reject(Error(String(r)))
      })
      b.once("kicked", (r) => reject(Error(JSON.stringify(r).slice(0, 400))))
    })
    await ready(
      () =>
        bots.get(bot) !== b ||
        (b.entity?.onGround &&
          b.inventory.slots[36] &&
          b.blockAt(b.entity.position.offset(0, -0.1, 0))),
      1600,
    )
    if (bots.get(bot) !== b) throw Error("Disconnected at spawn")
    return state(b)
  })
  tool(
    "play",
    {
      bot: id,
      action: z.enum([
        "auto",
        "move",
        "look",
        "chat",
        "dig",
        "place",
        "select",
        "drop",
        "inventory",
        "swap",
        "release",
        "route",
        "spar",
        "stop",
        "state",
        "command",
        "click",
        "close",
        "use",
        "interact",
        "attack",
        "forward",
        "quit",
      ]),
      steps: z
        .array(
          z.union([
            z.object({ hotbar: z.number().int().min(0).max(8) }).strict(),
            z
              .object({
                label: z.string().min(1).max(128),
                slot: z.number().int().min(0).max(53).optional(),
                title: z.string().max(160).optional(),
              })
              .strict(),
          ]),
        )
        .min(1)
        .max(8)
        .optional()
        .describe(
          "route: first hotbar then exact unique menu labels or item IDs in successive menus",
        ),
      duration: z
        .number()
        .int()
        .min(50)
        .max(12000)
        .optional()
        .describe("Milliseconds for forward or QA-only spar"),
      target: z
        .string()
        .regex(/^[a-zA-Z0-9_]{1,16}$/)
        .optional(),
      keys: z
        .array(
          z.enum([
            "forward",
            "back",
            "left",
            "right",
            "jump",
            "sprint",
            "sneak",
          ]),
        )
        .max(7)
        .optional(),
      yaw: z
        .number()
        .min(-360)
        .max(360)
        .optional()
        .describe("Minecraft degrees"),
      pitch: z.number().min(-90).max(90).optional(),
      destination: z.number().int().min(0).max(45).optional(),
      command: z
        .string()
        .min(1)
        .max(256)
        .regex(/^[^\r\n\x00]+$/)
        .optional(),
      slot: z.number().int().min(0).max(53).optional(),
      window: z.number().int().optional(),
      wait: z.number().int().min(0).max(12000).optional(),
    },
    async ({
      bot,
      action,
      command,
      slot,
      window,
      wait,
      steps,
      duration,
      target,
      keys,
      yaw,
      pitch,
      destination,
    }) => {
      const b = bots.get(bot)
      if (!b) throw Error("Disconnected")
      if (action === "auto") {
        b.autoDuel(true)
        return "Auto duel enabled for next round"
      }
      if (action === "inventory")
        return b.inventory.slots.flatMap((x, i) =>
          x ? [[i, x.name, x.count]] : [],
        )
      if (action === "quit" || action === "stop") {
        b.autoDuel(false)
        stop(b)
        if (action === "quit") {
          b.quit()
          return "closed"
        }
        return state(b)
      }
      if (action === "state") {
        if (wait) await sleep(wait)
        if (bots.get(bot) !== b) throw Error("Disconnected")
        return state(b)
      }
      if (action === "command" && command === "/botstop") {
        b.autoDuel(false)
        stop(b)
        return "stopped"
      }
      if (action === "command" && command === "/botauto") {
        b.autoDuel(true)
        return "armed"
      }
      if (b.isFighting() && !["chat", "command"].includes(action))
        throw Error("Auto duel active. Use stop for manual control.")
      if (b.isFighting() && command) {
        b.chat(command)
        return state(b)
      }
      return exclusive(b, async (signal) => {
        const old = b.currentWindow
        switch (action) {
          case "route":
            if (!steps) throw Error("Missing steps")
            return route(b, steps, state, signal)
          case "spar":
            return {
              ...(await spar(b, bots, duration ?? 5000, signal)),
              ...state(b),
            }
          case "chat":
          case "command": {
            if (!command) throw Error("Missing chat or command")
            const invite = command.match(/^\/nethpot (\w{1,16})$/)
            if (invite) {
              b.autoDuel(true)
              return route(
                b,
                [
                  { hotbar: 0 },
                  { label: invite[1] },
                  { label: "ɴᴇᴛʜᴘᴏᴛ" },
                  { label: "Obsidian Court" },
                  { label: "Best of 1" },
                ],
                state,
                signal,
              )
            }
            b.chat(command)
            break
          }
          case "move":
            for (const k of keys ?? ["forward"]) b.setControlState(k, true)
            await sleep(duration ?? 500, undefined, { signal })
            break
          case "look":
            if (target) {
              const e = b.players[target]?.entity
              if (!e) throw Error("Player not visible")
              await b.lookAt(e.position.offset(0, 1.35, 0), true)
            } else {
              if (yaw === undefined || pitch === undefined)
                throw Error("Supply yaw and pitch")
              await b.look(
                Math.PI - (yaw * Math.PI) / 180,
                (-pitch * Math.PI) / 180,
                true,
              )
            }
            break
          case "select":
            if (!(slot < 9)) throw Error("Hotbar slot required")
            b.setQuickBarSlot(slot)
            break
          case "release":
            b.deactivateItem()
            break
          case "drop":
            if (!b.heldItem) throw Error("Empty hand")
            await b.tossStack(b.heldItem)
            break
          case "swap":
            if (
              b.currentWindow ||
              !(slot <= 45) ||
              destination === undefined ||
              !b.inventory.slots[slot]
            )
              throw Error("Invalid source or destination")
            await b.moveSlotItem(slot, destination)
            break
          case "dig":
          case "place": {
            const block = b.blockAtCursor(4.5)
            if (!block) throw Error("No block in reach")
            if (action === "dig") {
              if (!b.canDigBlock(block)) throw Error("Cannot dig here")
              const cancel = () => b.stopDigging()
              signal.addEventListener("abort", cancel, { once: true })
              try {
                await b.dig(block)
              } finally {
                signal.removeEventListener("abort", cancel)
              }
            } else {
              const face = [
                [0, -1, 0],
                [0, 1, 0],
                [0, 0, -1],
                [0, 0, 1],
                [-1, 0, 0],
                [1, 0, 0],
              ][block.face]
              if (!face) throw Error("No block face")
              await b.placeBlock(
                block,
                block.position.scaled(0).offset(...face),
              )
            }
            break
          }
          case "click":
            if (
              !b.currentWindow ||
              b.currentWindow.id !== window ||
              !(slot < b.currentWindow.inventoryStart)
            )
              throw Error("Invalid menu or slot")
            await b.clickWindow(slot, 0, 0)
            break
          case "close":
            if (b.currentWindow) b.closeWindow(b.currentWindow)
            break
          case "use":
            if (!(slot < 9)) throw Error("Hotbar only")
            b.setQuickBarSlot(slot)
            b.activateItem()
            break
          case "forward":
            b.setControlState("forward", true)
            await sleep(duration ?? 220, undefined, { signal })
            b.clearControlStates()
            break
          case "attack":
          case "interact": {
            const get = () =>
              target ? b.players[target]?.entity : peer(b, bots, 3)
            const e = get()
            if (
              !e?.isValid ||
              e === b.entity ||
              e.position.distanceTo(b.entity.position) > 3
            )
              throw Error("Player out of reach")
            await b.lookAt(e.position.offset(0, 1, 0), true)
            signal.throwIfAborted()
            if (
              get() !== e ||
              e.position.distanceTo(b.entity.position) > 3 ||
              b.entityAtCursor(3) !== e
            )
              throw Error("Peer changed")
            if (action === "attack") b.attack(e)
            else {
              await b.activateEntityAt(e, e.position.offset(0, 1, 0))
              await b.activateEntity(e)
              b.swingArm("right")
            }
            break
          }
        }
        if (wait !== undefined) await sleep(wait, undefined, { signal })
        else if (["use", "click", "interact", "command"].includes(action)) {
          await ready(() => b.currentWindow !== old, 320, signal)
          await sleep(50, undefined, { signal })
        }
        signal.throwIfAborted()
        if (bots.get(bot) !== b) throw Error("Disconnected")
        return state(b)
      })
    },
  )
  tool("capture", {}, async () => {
    const dir = path.resolve(process.env.MC_GAME_DIR || ".", "practice-mcp"),
      key = randomUUID()
    const req = path.join(dir, key + ".req"),
      png = path.join(dir, "screenshots", key + ".png")
    await fs.writeFile(req, "", { flag: "wx" })
    try {
      for (let i = 0; i < 100; i++) {
        await sleep(150)
        const data = await fs.readFile(png).catch(() => null)
        if (data?.subarray(-8, -4).toString() === "IEND")
          return {
            type: "image",
            mimeType: "image/png",
            data: data.toString("base64"),
          }
      }
      throw Error("Check Fabric mod, server address and client connection")
    } finally {
      await fs.rm(req, { force: true })
      await fs.rm(png, { force: true })
    }
  })
  tool("status", {}, async () => ({
    bots: [...bots.keys()],
    fabric: process.env.FABRIC_ENABLED === "1",
    version: "1.21.11",
    worker: "1.7.11",
  }))
  return server
}
