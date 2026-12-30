// Run on the worker, independent of the lifetime of any HTTP transport.
export function arena(b, clock = () => performance.now()) {
  let fight,
    teams = [],
    since = 0,
    enabled = true
  function end(reason) {
    if (!fight) return
    b.duelConsuming = false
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
      pausedAttacks: 0,
      refillAttempts: 0,
      splashSpent: 0,
      splashes: 0,
      apples: 0,
      hurtEvents: 0,
      corrections: 0,
      incoming: 0,
      impacts: [],
      attempts: [],
    }
    fight = {
      start: now,
      hit: -Infinity,
      heal: -Infinity,
      splash: -Infinity,
      hurt: -Infinity,
      refill: 0,
      ready: 0,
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
    if (
      f.using &&
      (now >= f.until ||
        b.quickBarSlot !== f.useSlot ||
        slots[f.useSlot]?.name !== f.useName ||
        slots[f.useSlot]?.count < f.useCount)
    ) {
      b.deactivateItem()
      f.using = false
      b.duelConsuming = false
    }
    function use(i, kind = "drink") {
      b.setControlState("sprint", false)
      b.setQuickBarSlot(i)
      f.useSlot = i
      f.useName = slots[i].name
      f.useCount = slots[i].count
      b.duelConsuming = true
      b.activateItem()
      f.using = kind
      f.until = now + 1800
    }
    if (f.using === "drink") return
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
      f.impact = null
      f.throwing = null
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
    // Net motion over the next five physics ticks includes player input.
    // Flag samples spanning a correction. A new hit starts a new window.
    if (f.impact) {
      const { record, start } = f.impact
      record.ticks = p.ticks - record.tick
      record.horizontal = +Math.hypot(pos.x - start.x, pos.z - start.z).toFixed(
        3,
      )
      record.rise = Math.max(record.rise, +(pos.y - start.y).toFixed(3))
      if (record.ticks >= 5) f.impact = null
    }
    const apple = slots.findIndex(
      (x) => x?.name === "golden_apple" || x?.name === "enchanted_golden_apple",
    )
    // A number-key swap is one transaction and leaves the cursor empty.
    // A spare regular potion can move into the vacated inventory slot.
    // Never drop items or displace equipped gear, weapons, food or totems.
    const pot = slots.findIndex(healingSplash)
    if (f.thrown) {
      if (!healingSplash(slots[f.thrown.slot])) {
        p.splashSpent++
        f.thrown = null
      } else if (now - f.splash > 1000) {
        p.splashUnconfirmed = true
        f.thrown = null
      }
    }
    if (
      pot < 0 &&
      !f.using &&
      !f.pending &&
      now >= f.refill &&
      !b.inventory.selectedItem &&
      now - f.splash > 350
    ) {
      let dest = slots.findIndex((x) => !x || x.name === "glass_bottle")
      if (dest < 0)
        dest = slots.findLastIndex(
          (x, i) => x?.name === "potion" && i !== b.quickBarSlot,
        )
      const src = b.inventory.slots.findIndex(
        (x, i) => i >= 9 && i < 36 && healingSplash(x),
      )
      p.refillState =
        src < 0 ? "no healing reserve" : dest < 0 ? "no safe slot" : "swapping"
      if (dest >= 0 && src >= 0) {
        // Do inventory work with released controls. Allow one simulation
        // step to apply the release before shifting an item.
        if (!f.refillStopped) {
          b.clearControlStates()
          p.motion = null
          p.phase = "refill"
          f.refillStopped = true
          return
        }
        f.refillStopped = false
        p.refillAttempts++
        f.pending = true
        f.refill = now + 1000
        b.clickWindow(src, dest, 2)
          .catch(() => {
            if (fight === f) p.refillFailed = true
          })
          .finally(() => {
            f.pending = false
          })
        return
      }
    }
    f.refillStopped = false
    if (f.pending && now < f.refill) return
    if (pot >= 0) p.refillState = "ready"
    const emergency =
      b.health <= 10 && pot >= 0 && !f.pending && now - f.splash >= 1100
    if (emergency && f.using === "apple" && f.until - now > 600) {
      b.deactivateItem()
      f.using = false
      b.duelConsuming = false
    }
    if (!f.using && emergency && !f.throwing) {
      f.throwing = { slot: pot, deadline: now + 850 }
    }
    if (
      f.throwing &&
      (pot !== f.throwing.slot || b.health > 12 || now > f.throwing.deadline)
    ) {
      f.throwing = null
      f.splash = now
    }
    if (
      !f.using &&
      !f.throwing &&
      b.health <= 14 &&
      apple >= 0 &&
      now - f.heal >= 4700 &&
      now - f.splash >= 700 &&
      !(f.pending && b.health <= 10)
    ) {
      f.heal = now
      p.heals++
      p.apples++
      use(apple, "apple")
    }
    const healing = !!(f.using || f.throwing || now - f.splash < 250)
    if (!healing && b.quickBarSlot !== sword) {
      b.setQuickBarSlot(sword)
      f.ready = now + 640
    }
    const dx = e.position.x - pos.x,
      dz = e.position.z - pos.z
    const yaw = Math.atan2(-dx, -dz)
    const delta = Math.atan2(Math.sin(yaw - self.yaw), Math.cos(yaw - self.yaw))
    const pitch = f.throwing
      ? -1.52
      : Math.atan2(e.position.y + 1.25 - pos.y - 1.62, Math.hypot(dx, dz))
    // Ease into the target, settling small residual errors in one tick.
    const clamp = (x) =>
      Math.sign(x) * Math.min(Math.abs(x), 0.48, 0.07 + Math.abs(x) * 0.62)
    // Before simulation, the current pose is the last published one. Require the existing
    // rotation to intersect the target before sending an attack.
    // A correction invalidates the previous viewpoint. Let the normal
    // movement update publish the new pose before acting on that ray.
    const settling = p.ticks <= (f.resyncUntil ?? -1)
    const opening = Math.max(0, dist - (f.lastRange ?? dist))
    f.lastRange = dist
    const inSight =
      !healing &&
      now >= f.ready &&
      now - f.hit >= 640 &&
      now - f.hurt >= 500 &&
      dist + Math.min(0.25, opening) <= 2.9 &&
      Math.abs(delta) < 0.2 &&
      b.entityAtCursor(2.9) === e
    if (inSight && settling) p.pausedAttacks++
    const aimedDown = self.pitch < -1.42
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
    if (healing || dist <= 3 || Math.abs(delta) >= 0.55) {
      f.prev = undefined
      f.avoid = 0
      f.check = now + 550
    } else if (grounded && now >= f.check) {
      if (f.prev && Math.hypot(pos.x - f.prev.x, pos.z - f.prev.z) < 0.42) {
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
    const velocity = self.velocity
    const away =
      velocity && dist > 0 ? -(velocity.x * dx + velocity.z * dz) / dist : 0
    p.awaySpeed = +away.toFixed(3)
    const retreat = healing || (dist < 1.95 && away < 0.1)
    // Avoid reversing direction against an incoming impulse at close range.
    const displaced = away > 0.1 && dist <= 2.58
    const back =
      grounded &&
      aligned &&
      retreat &&
      away < 0.1 &&
      terrain(self.yaw + Math.PI) === 1
    if (!recovering && now >= (f.turn ?? 0)) {
      f.side *= -1
      f.turn = now + (dist < 2 ? 450 : 750)
    }
    let side = f.side
    let lateral = false
    if (
      grounded &&
      aligned &&
      !displaced &&
      (healing || !front || recovering || (dist <= 3 && front === 1))
    ) {
      const clear = (dir) => terrain(self.yaw + (dir * Math.PI) / 2) === 1
      lateral = clear(side)
      if (!lateral) {
        side *= -1
        lateral = clear(side)
      }
      f.side = side
    }
    // Counter outward momentum early. Do not backpedal into a knockback.
    const closeGap = dist > 2.58 || (grounded && away > 0.1 && dist > 2)
    const forward =
      !healing &&
      !back &&
      aligned &&
      !!front &&
      closeGap &&
      !(recovering && lateral && front === 1)
    if (
      lateral &&
      (forward || back) &&
      terrain(self.yaw + side * Math.PI * (back ? 0.75 : 0.25)) !== 1
    )
      lateral = false
    b.setControlState("back", back)
    p.motion = {
      forward,
      back,
      side: lateral ? side : 0,
      front: grounded ? front : null,
    }
    b.setControlState("forward", forward)
    b.setControlState(
      "sprint",
      forward && dist > 3 && p.ticks > (f.walkUntil ?? 0) && !recovering,
    )
    b.setControlState("jump", forward && front === 2 && !!self.onGround)
    b.setControlState("left", lateral && side === 1)
    b.setControlState("right", lateral && side === -1)
    if (healing) {
      p.phase = f.throwing ? "splash" : f.using ? "apple" : "retreat"
      if (f.throwing && aimedDown && grounded && !settling && pot >= 0) {
        f.thrown = { slot: pot }
        b.setQuickBarSlot(pot)
        b.activateItem()
        f.throwing = null
        f.splash = now
        p.heals++
        p.splashes++
      }
      return
    }
    p.phase = dist <= 3 ? "melee" : "chase"
    if (inSight && !settling) {
      b.attack(e)
      p.swings++
      f.hit = now
      p.attempts.push({
        tick: p.ticks,
        range: p.range,
        yaw: p.yawError,
        grounded,
      })
      if (p.attempts.length > 12) p.attempts.shift()
    }
  }
  b.on("forcedMove", () => {
    if (fight && clock() - fight.start > 5000) {
      b.pilot.corrections++
      fight.resyncUntil = b.pilot.ticks + 1
      fight.walkUntil = b.pilot.ticks + 8
      if (fight.impact) fight.impact.record.corrected = true
      // Keep the progress baseline across small corrections. Clearing
      // it on each forcedMove used to suppress every stuck check.
    }
  })
  b.on("entityHurt", (target, source) => {
    if (!fight || !target || !fight.uuid) return
    const p = b.pilot
    if (target === b.entity) {
      p.incoming++
      const record = { tick: p.ticks, ticks: 0, rise: 0, horizontal: 0 }
      p.impacts.push(record)
      if (p.impacts.length > 6) p.impacts.shift()
      fight.impact = { record, start: target.position.clone() }
    }
    if (target.uuid !== fight.uuid) return
    fight.hurt = clock()
    if (source !== b.entity) return
    p.hurtEvents++
    const last = p.attempts.at(-1)
    if (last && fight.hurt - fight.hit < 500) last.hurtTick = p.ticks
  })
  b.on("messagestr", message)
  b.on("duelInput", () => {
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

// Vanilla 1.21.11 reports/registries.json, minecraft:potion.
// Unknown and custom-effect stacks are not safe to throw at our feet.
export function healingSplash(item) {
  if (item?.name !== "splash_potion") return false
  const data = item.componentMap?.get("potion_contents")?.data
  return [24, 25].includes(data?.potionId) && !data.customEffects?.length
}
