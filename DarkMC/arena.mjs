// Run on the worker, independent of the lifetime of any HTTP transport.
export function arena(b, clock = () => performance.now()) {
  let fight,
    teams = [],
    since = 0,
    enabled = true
  function end(reason) {
    if (!fight) return
    const using = fight.using
    fight = null
    b.pilot.phase = reason
    b.pilot.motion = null
    b.clearControlStates()
    if (using) b.deactivateItem()
  }
  function message(raw, kind) {
    if (kind !== "system") return
    const line = raw.replace(/§./g, "").trim()
    if (!line.startsWith("DARK PVP › ")) return
    const m = line.slice("DARK PVP › ".length)
    if (/^(Victory|Defeat|Draw|Preparing arena|Stand still)/.test(m)) {
      teams = []
      end("finished")
      return
    }
    const team = m.match(/^Team (\d+) • (\w{1,16})$/)
    const now = clock()
    if (team) {
      if (now - since > 1500) teams = []
      since = now
      teams.push([team[1], team[2]])
      teams = teams.slice(-3)
      return
    }
    const start = m.match(/ • Round \d+ • Team (\d+)$/)
    if (!start) return
    end("round changed")
    const players = teams
    teams = []
    if (
      !enabled ||
      now - since > 1500 ||
      players.length !== 2 ||
      !players.some(([t, n]) => n === b.username && t === start[1])
    )
      return
    const rival = players.find(([t, n]) => n !== b.username && t !== start[1])
    if (!rival) return
    b.pilot = {
      phase: "countdown",
      target: rival[1],
      ticks: 0,
      swings: 0,
      heals: 0,
      recoveries: 0,
    }
    fight = {
      start: now,
      hit: -Infinity,
      heal: -Infinity,
      tries: new Set(),
      side: 1,
      check: now + 5500,
      avoid: 0,
    }
  }
  function tick() {
    const f = fight
    if (!f) return
    const now = clock(),
      age = now - f.start,
      p = b.pilot,
      self = b.entity,
      slots = b.inventory.slots.slice(36, 45)
    if (
      age > 610000 ||
      !self ||
      b.health <= 0 ||
      b.currentWindow ||
      slots[1]?.name === "golden_sword"
    )
      return end("ended")
    const sword = slots.findIndex((x) => x?.name.endsWith("_sword"))
    if (sword < 0) {
      if (age > 1000) end("no sword")
      return
    }
    p.ticks++
    if (f.using) {
      if (now < f.until) return
      b.deactivateItem()
      f.using = false
    }
    function use(i) {
      p.motion = null
      b.clearControlStates()
      b.setQuickBarSlot(i)
      b.activateItem()
      f.using = true
      f.until = now + 1800
    }
    if (age < 5000) {
      const drink = slots.findLastIndex(
        (x, i) => x?.name === "potion" && !f.tries.has(i),
      )
      if (age > 200 && age < 3000 && drink >= 0) {
        f.tries.add(drink)
        use(drink)
      }
      return
    }
    const player = b.players[p.target]
    const e = player?.entity
    if (
      !e?.isValid ||
      e.username !== p.target ||
      !player.uuid ||
      player.uuid !== e.uuid ||
      e === self
    ) {
      p.motion = null
      b.clearControlStates()
      p.phase = "tracking"
      f.missing ??= now
      if (now - f.missing > 10000) end("target lost")
      return
    }
    f.missing = undefined
    if (f.uuid && f.uuid !== e.uuid) return end("target changed")
    f.uuid = e.uuid
    const pos = self.position,
      dist = pos.distanceTo(e.position)
    if (dist > 80 || !Number.isFinite(dist)) return end("out of arena")
    p.range = +dist.toFixed(2)
    const apple = slots.findIndex(
      (x) => x?.name === "golden_apple" || x?.name === "enchanted_golden_apple",
    )
    if (b.health <= 12 && apple >= 0 && now - f.heal > 5500) {
      f.heal = now
      p.phase = "healing"
      p.heals++
      use(apple)
      return
    }
    if (b.quickBarSlot !== sword) b.setQuickBarSlot(sword)
    const dx = e.position.x - pos.x,
      dz = e.position.z - pos.z
    const yaw = Math.atan2(-dx, -dz)
    const delta = Math.atan2(Math.sin(yaw - self.yaw), Math.cos(yaw - self.yaw))
    const pitch = Math.atan2(
      e.position.y + 1.25 - pos.y - 1.62,
      Math.hypot(dx, dz),
    )
    // Ease into the target, settling small residual errors in one tick.
    const clamp = (x) => Math.sign(x) * Math.min(Math.abs(x), 0.48, 0.07 + Math.abs(x) * 0.62)
    b.look(
      self.yaw + clamp(delta),
      self.pitch + clamp(pitch - self.pitch),
      true,
    ).catch(() => {
      if (f === fight) end("look failed")
    })
    const grounded = !!self.onGround
    p.grounded = grounded
    p.yawError = +delta.toFixed(3)
    // Airborne displacement isn't evidence of a blocked ground path.
    if (!grounded || dist <= 3 || Math.abs(delta) >= 0.55) {
      f.prev = undefined
      f.avoid = 0
      f.check = now + 550
    } else if (now >= f.check) {
      if (f.prev && pos.distanceTo(f.prev) < 0.42) {
        f.side *= -1
        f.avoid = now + 250
        p.recoveries++
      }
      f.prev = pos.clone()
      f.check = Math.max(now, f.avoid) + 550
    }
    function terrain(angle) {
      const v = pos.offset(-Math.sin(angle) * 1.05, 0, -Math.cos(angle) * 1.05)
      const block = (y) => b.blockAt(v.offset(0, y, 0))
      const solid = (x) => x?.boundingBox === "block"
      const open = (x) =>
        x?.boundingBox === "empty" &&
        !["lava", "fire", "soul_fire", "water"].includes(x.name)
      if (!open(block(1))) return 0
      if (solid(block(0)) && open(block(2))) return 2
      return open(block(0)) && solid(block(-1)) ? 1 : 0
    }
    const aligned = Math.abs(delta) < 0.55
    // Keep steering through knockback without touching server velocity.
    // Floor probes relative to airborne feet can miss the floor entirely.
    const front = grounded ? terrain(self.yaw) : 1
    const recovering = now < f.avoid
    let side = recovering ? f.side : Math.floor(age / 900) % 2 ? 1 : -1
    let lateral = false
    if (grounded && aligned && (!front || recovering || (dist <= 3 && front === 1))) {
      const clear = (dir) => terrain(self.yaw + dir * Math.PI / 2) === 1
      lateral = clear(side)
      if (!lateral) {
        side *= -1
        lateral = clear(side)
      }
      if (recovering) f.side = side
    }
    const forward = aligned && !!front && dist > 2.25 && !(recovering && lateral && front === 1)
    p.motion = { forward, side: lateral ? side : 0, front: grounded ? front : null }
    b.setControlState("forward", forward)
    b.setControlState("sprint", forward && dist > 3)
    b.setControlState("jump", forward && front === 2 && !!self.onGround)
    b.setControlState("left", lateral && side === 1)
    b.setControlState("right", lateral && side === -1)
    p.phase = dist <= 3 ? "melee" : "chase"
    if (
      dist <= 3 &&
      Math.abs(delta) < 0.24 &&
      now - f.hit >= 640 &&
      b.entityAtCursor(3) === e
    ) {
      b.attack(e)
      p.swings++
      f.hit = now
    }
  }
  b.on("messagestr", message)
  b.on("physicsTick", () => {
    try {
      tick()
    } catch {
      end("control error")
    }
  })
  for (const event of ["death", "end", "respawn", "windowOpen"])
    b.on(event, () => end(event))
  b.autoDuel = (on) => {
    enabled = on
    if (!on) end("stopped")
  }
  b.isFighting = () => !!fight
}
