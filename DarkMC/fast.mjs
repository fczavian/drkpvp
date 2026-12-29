import { setTimeout as sleep } from "node:timers/promises"

const jobs = new WeakMap()
export function stop(b) {
  const job = jobs.get(b)
  if (job) job.abort()
  b.clearControlStates()
}

export async function exclusive(b, run) {
  if (jobs.has(b)) throw Error("Bot busy. Use stop first.")
  const job = new AbortController()
  jobs.set(b, job)
  const cancel = () => job.abort()
  const events = ["end", "death", "respawn"]
  for (const event of events) b.on(event, cancel)
  try {
    return await run(job.signal)
  } finally {
    for (const event of events) b.off(event, cancel)
    jobs.delete(b)
    b.clearControlStates()
  }
}

export async function ready(test, ms, signal) {
  const end = performance.now() + ms
  do {
    signal?.throwIfAborted()
    if (test()) return true
    await sleep(20, undefined, { signal })
  } while (performance.now() < end)
  return false
}

// Select by visible item, never by guessed future window IDs.
export async function route(b, steps, state, signal) {
  const start = performance.now()
  const trace = []
  let previous = null
  for (const [n, step] of steps.entries()) {
    signal.throwIfAborted()
    if (step.hotbar !== undefined) {
      if (n || b.currentWindow || !b.inventory.slots[36 + step.hotbar])
        throw Error("Start from the hotbar with no menu open")
      b.setQuickBarSlot(step.hotbar)
      b.activateItem()
      trace.push("hotbar " + step.hotbar)
    } else {
      let slot
      const ok = await ready(
        () => {
          const w = b.currentWindow
          if (!w || w === previous) return false
          const menu = state(b).menu
          if (step.title && menu.title !== step.title) return false
          const matches = menu.items.filter(
            ([i, item, , name]) =>
              (step.slot === undefined || i === step.slot) &&
              (name === step.label || item === step.label),
          )
          if (matches.length !== 1) return false
          slot = matches[0][0]
          return true
        },
        1500,
        signal,
      )
      if (!ok)
        throw Error(
          "Menu or item mismatch at step " +
            (n + 1) +
            ". Inspect state before retrying.",
        )
      signal.throwIfAborted()
      previous = b.currentWindow
      if (!previous || slot >= previous.inventoryStart)
        throw Error("Menu closed")
      await b.clickWindow(slot, 0, 0)
      trace.push(step.label)
    }
    await sleep(100, undefined, { signal })
  }
  await ready(() => b.currentWindow !== previous, 250, signal)
  return {
    trace,
    elapsedMs: Math.round(performance.now() - start),
    ...state(b),
  }
}

export function peer(b, bots, range) {
  const other = bots.get(
    b.username === "PracticeQA1" ? "PracticeQA2" : "PracticeQA1",
  )
  const e = other && b.players[other.username]?.entity
  if (
    !e ||
    !other.entity ||
    !other._client.uuid ||
    e.uuid !== other._client.uuid ||
    e.id !== other.entity.id ||
    !e.isValid ||
    !(e.position.distanceTo(b.entity.position) <= range)
  )
    throw Error("No verified QA peer in range")
  return e
}

export async function spar(b, bots, ms, signal) {
  const start = performance.now()
  const origin = b.entity.position.clone()
  const target = peer(b, bots, 64)
  let swings = 0,
    ticks = 0,
    last = start - 700
  while (performance.now() - start < ms) {
    signal.throwIfAborted()
    if (
      b.health <= 0 ||
      b.currentWindow ||
      origin.distanceTo(b.entity.position) > 70 ||
      b.inventory.slots[37]?.name === "golden_sword" ||
      !b.inventory.slots[36]?.name.endsWith("_sword")
    )
      throw Error("Expected a sword kit in an active QA match")
    if (peer(b, bots, 64) !== target) throw Error("Peer changed")
    if (b.quickBarSlot !== 0) b.setQuickBarSlot(0)
    const distance = target.position.distanceTo(b.entity.position)
    const point = target.position.offset(0, 1.35, 0)
    const yaw = Math.atan2(
      b.entity.position.x - point.x,
      b.entity.position.z - point.z,
    )
    const turn = Math.atan2(
      Math.sin(yaw - b.entity.yaw),
      Math.cos(yaw - b.entity.yaw),
    )
    const pitch = Math.atan2(
      point.y - b.entity.position.y - 1.62,
      Math.max(distance, 0.1),
    )
    await b.look(
      b.entity.yaw + Math.max(-0.38, Math.min(0.38, turn)),
      pitch,
      true,
    )
    signal.throwIfAborted()
    const ahead = b.entity.position.offset(
      -Math.sin(yaw) * 1.2,
      0,
      -Math.cos(yaw) * 1.2,
    )
    const floor = b.blockAt(ahead.offset(0, -1, 0))
    const safe =
      floor?.boundingBox === "block" &&
      b.blockAt(ahead)?.boundingBox === "empty"
    b.setControlState(
      "forward",
      safe && distance > 2.15 && Math.abs(turn) < 0.45,
    )
    b.setControlState("sprint", safe && distance > 3.5 && Math.abs(turn) < 0.45)
    if (
      distance <= 2.95 &&
      Math.abs(turn) < 0.2 &&
      performance.now() - last >= 640 &&
      b.entityAtCursor(3) === target &&
      peer(b, bots, 3) === target
    ) {
      b.attack(target)
      last = performance.now()
      swings++
    }
    ticks++
    await sleep(50, undefined, { signal })
  }
  return { ticks, swings, elapsedMs: Math.round(performance.now() - start) }
}
