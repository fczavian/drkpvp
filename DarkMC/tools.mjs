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
  const server = new McpServer({ name: "practice", version: "1.3.0" })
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
      command: z.string().optional(),
      slot: z.number().int().min(0).max(53).optional(),
      window: z.number().int().optional(),
      wait: z.number().int().min(0).max(12000).optional(),
    },
    async ({ bot, action, command, slot, window, wait, steps, duration }) => {
      const b = bots.get(bot)
      if (!b) throw Error("Disconnected")
      if (action === "quit" || action === "stop") {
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
          case "command":
            if (
              !/^\/(queue|ffa|spawn|leave|party( (leave|invite PracticeQA[12]|join PracticeQA[12]))?|duel( PracticeQA[12])?|accept|deny|stats|leaderboard|settings|kiteditor|pa)$/.test(
                command || "",
              )
            )
              throw Error("Unsupported command")
            b.chat(command)
            break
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
            const e = peer(b, bots, 3)
            await b.lookAt(e.position.offset(0, 1, 0), true)
            signal.throwIfAborted()
            if (peer(b, bots, 3) !== e) throw Error("Peer changed")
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
  }))
  return server
}
