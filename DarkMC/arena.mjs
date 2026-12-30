// Run on the worker, independent of the lifetime of any HTTP transport.
export function arena(b, clock = () => performance.now()) {
  let fight,
    teams = [],
    since = 0,
    enabled = true,
    pearlReady = 0
  b._client?.on("set_cooldown", ({ cooldownGroup, cooldownTicks }) => {
    if (["ender_pearl", "minecraft:ender_pearl"].includes(cooldownGroup))
      pearlReady = clock() + cooldownTicks * 50
  })
  // Estimate server pace from world age, ignoring stalls and dimension resets.
  // Mineflayer stores the initial duration without ticking it down.
  const applied = new WeakMap()
  b.on("entityEffect", (entity, effect) => {
    if (entity === b.entity) applied.set(effect, clock())
  })
  let tickMs = 50,
    sample
  b._client?.on("update_time", ({ age }) => {
    const t = clock(),
      n = Number(age)
    if (!Number.isFinite(n)) return
    if (sample && n > sample.n) {
      const ms = (t - sample.t) / (n - sample.n)
      if (ms >= 35 && ms <= 125)
        tickMs = Math.max(50, tickMs * 0.75 + ms * 0.25)
    }
    sample = { n, t }
  })
  function finishUse(result) {
    const f = fight
    if (!f?.using) return
    if (f.using === "apple") {
      if (result === "complete") {
        b.pilot.applesFinished++
        f.appleDone = clock()
      } else {
        b.pilot.appleInterruptions++
        // Retry once the emergency or failed use has settled.
        f.heal = clock() - 3700
      }
      b.pilot.lastApple = result
    }
    f.using = false
    b.duelConsuming = false
  }
  b._client?.on("entity_status", ({ entityId, entityStatus }) => {
    if (entityStatus === 9 && entityId === b.entity?.id && fight?.using) {
      finishUse("complete")
    }
  })
  b.on("duelImpulse", () => {
    if (fight) {
      if (b.pilot.ticks >= (fight.coastUntil ?? -4) + 2)
        fight.coastUntil = b.pilot.ticks + 1
      // Use real airtime from a return hit for a second falling strike.
      // Never manufacture a jump, cancel velocity or bypass sword recharge.
      const last = b.pilot.attempts.at(-1)
      fight.critUntil =
        last?.falling &&
        last.hurtTick &&
        clock() - fight.hit < 650 &&
        b.health > 10
          ? b.pilot.ticks + 7
          : 0
      fight.impulseTick = b.pilot.ticks
      b.pilot.impulses++
    }
  })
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
      pearls: 0,
      pearlsSpent: 0,
      impulses: 0,
      spacingTaps: 0,
      strategy: "balanced",
      defensiveTicks: 0,
      rangeHolds: 0,
      impulseHolds: 0,
      followupPots: 0,
      neutralTicks: 0,
      chaseJumps: 0,
      critJumps: 0,
      chainJumps: 0,
      critEffects: 0,
      bestCritChain: 0,
      tripleChains: 0,
      thirdLaunches: 0,
      breakAttempts: 0,
      aimHolds: 0,
      incomingCritEffects: 0,
      dodges: 0,
      fallingSwings: 0,
      heals: 0,
      recoveries: 0,
      pausedAttacks: 0,
      refillAttempts: 0,
      splashSpent: 0,
      splashes: 0,
      apples: 0,
      applesFinished: 0,
      appleInterruptions: 0,
      splashCancelled: 0,
      splashHistory: [],
      hurtEvents: 0,
      corrections: 0,
      incoming: 0,
      impacts: [],
      attempts: [],
    }
    fight = {
      start: now,
      hit: -Infinity,
      jump: -Infinity,
      pearl: -Infinity,
      critUntil: 0,
      trend: 0,
      corrections: [],
      lastStrike: -Infinity,
      cautiousUntil: 0,
      heal: -Infinity,
      appleDone: -Infinity,
      retrySplash: 0,
      lastDamage: -Infinity,
      gainedAt: -Infinity,
      regenWait: null,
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
    const cooldown = Math.max(640, 12.5 * tickMs)
    const latency = Math.min(
      2,
      Math.max(0, (b.player?.ping || 0) / (2 * tickMs)),
    )
    p.tickMs = Math.round(tickMs)
    p.cooldownMs = Math.ceil(cooldown)
    const armor = b.inventory.slots
      .slice(5, 9)
      .filter((x) => x?.maxDurability > 0 && Number.isFinite(x.durabilityUsed))
    p.armorPct = armor.length
      ? Math.round(
          100 *
            Math.min(
              ...armor.map((x) => 1 - x.durabilityUsed / x.maxDurability),
            ),
        )
      : null
    p.armorLow = p.armorPct !== null && p.armorPct < 22
    if (
      f.pearlCount &&
      (slots[f.pearlSlot]?.name !== "ender_pearl" ||
        slots[f.pearlSlot].count < f.pearlCount)
    ) {
      p.pearlsSpent++
      f.pearlCount = 0
    }
    const isApple = (x) =>
      x?.name === "golden_apple" || x?.name === "enchanted_golden_apple"
    const offhand = b.inventory.slots[45]
    const regular = slots.findIndex((x) => x?.name === "golden_apple")
    const apple = regular >= 0 ? regular : slots.findIndex(isApple)
    const vitals = readVitals(b)
    p.vitals = vitals
    const { food, absorption, regenerating, draining, fastRegen } = vitals
    if (b.health > f.lastHp) f.gainedAt = now
    f.lastHp = b.health
    if (f.using) {
      const stack = f.offhand ? offhand : slots[f.useSlot]
      const spent =
        stack?.name === f.useName
          ? stack.count < f.useCount
          : (!stack && f.useCount === 1) ||
            (f.using === "drink" && stack?.name === "glass_bottle")
      if (spent) finishUse("complete")
      else if (b.quickBarSlot !== f.useSlot || stack?.name !== f.useName)
        finishUse("switched")
      else if (now >= f.until && p.ticks - f.useTick >= 36) {
        b.deactivateItem()
        f.releaseTick = p.ticks
        finishUse("timeout")
      }
    }
    function use(i, kind = "drink") {
      b.setControlState("sprint", false)
      f.offhand = kind === "apple" && isApple(offhand)
      f.useSlot = f.offhand ? sword : i
      const item = f.offhand ? offhand : slots[i]
      if (b.quickBarSlot !== f.useSlot) {
        b.setQuickBarSlot(f.useSlot)
        if (f.offhand) f.ready = now + cooldown
      }
      f.useName = item.name
      f.useCount = item.count
      b.duelConsuming = true
      b.activateItem(f.offhand)
      f.using = kind
      f.useTick = p.ticks
      f.until = now + (kind === "apple" ? 2100 : 1800)
    }
    // A stack change can arrive before the server clears the active hand.
    // Don't chain attacks, swaps, or a second use into that transition.
    if (!f.using && vitals.handBusy) {
      b.clearControlStates()
      b.jumpQueued = false
      p.phase = "release"
      p.motion = null
      f.busySince ??= p.ticks
      if (
        p.ticks - f.busySince === 5 &&
        p.ticks - (f.releaseTick ?? -Infinity) > 8
      )
        b.deactivateItem()
      if (p.ticks - f.busySince > 40) p.phase = "waiting for hand release"
      return
    }
    f.busySince = undefined
    if (f.using === "drink") return
    if (age < 5000) {
      // Stage once after buffs. Never replace a totem or another offhand item.
      if (
        age >= 4000 &&
        age < 4700 &&
        !f.staged &&
        apple >= 0 &&
        b.inventory.slots.length === 46 &&
        !offhand &&
        !b.inventory.selectedItem
      ) {
        f.staged = true
        b.clickWindow(45, apple, 2).catch(() => {
          if (fight === f) p.stageFailed = true
        })
      }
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
      f.targetPos = undefined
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
    // A number-key swap is one transaction and leaves the cursor empty.
    // A spare regular potion can move into the vacated inventory slot.
    // Never drop items or displace equipped gear, weapons, food or totems.
    const pot = slots.findIndex(healingSplash)
    if (f.outcome) {
      const sample = f.outcome
      sample.peak = Math.max(sample.peak, +b.health.toFixed(2))
      if (now - f.splash >= 650) f.outcome = null
    }
    if (f.thrown) {
      if (!healingSplash(slots[f.thrown.slot])) {
        p.splashSpent++
        f.spentAt = f.splash
        f.thrown = null
      } else if (now - f.splash > 1000) {
        p.splashUnconfirmed = true
        f.thrown = null
      }
    }
    // Account for item and HP updates even during knockback. Never carry
    // a queued jump or an old strafe through a burst of server corrections.
    const coasting = p.ticks <= (f.coastUntil ?? -1)
    const resync = p.ticks <= (f.neutralUntil ?? -1)
    if (coasting || resync) {
      f.rises = 0
      f.dodgeUntil = -1
      b.clearControlStates()
      b.jumpQueued = false
      p.motion = null
      p.neutralTicks++
      p.phase = coasting ? "knockback" : "resync"
      return
    }
    // Stage a second heal in a free slot during separation, never in a trade.
    const stock =
      pot >= 0 &&
      dist >= 5 &&
      now - f.lastDamage >= 850 &&
      b.health > 10 &&
      self.onGround &&
      !f.throwing &&
      !f.thrown &&
      slots.filter(healingSplash).length === 1
    if (
      (pot < 0 || stock) &&
      !f.using &&
      !f.pending &&
      now >= f.refill &&
      !b.inventory.selectedItem &&
      now - f.splash > 350
    ) {
      let dest = slots.findIndex((x) => !x || x.name === "glass_bottle")
      if (dest < 0 && !stock)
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
    // Keep a golden apple in hand through normal damage. A last-second
    // switch loses all eating progress and delays both forms of healing.
    const critical = b.health <= 4
    const pressured = dist < 3.5 && now - f.lastDamage < 1000
    // Instant health restores red hearts only. Never rely on an icon
    // or predicted regeneration to survive critical damage.
    const buffer = draining ? 0 : Math.min(4, absorption)
    const effective = b.health + buffer
    const needsPot = critical || effective <= (pressured || draining ? 9 : 7)
    // Double pot only after confirmed expenditure and a full feedback
    // window. A successful first heal cancels the follow-up.
    const followup =
      critical &&
      f.spentAt === f.splash &&
      now - f.splash >= 700 &&
      now - f.splash < 1050 &&
      !f.secondPot
    const emergency =
      needsPot &&
      pot >= 0 &&
      !f.pending &&
      !f.thrown &&
      now >= f.retrySplash &&
      (followup || now - f.splash >= (critical ? 1050 : 1800)) &&
      (critical || now - f.appleDone >= 800)
    if (
      emergency &&
      critical &&
      f.using === "apple" &&
      p.ticks - f.useTick < 22 &&
      self.onGround
    ) {
      b.deactivateItem()
      finishUse("emergency")
      f.releaseTick = p.ticks
    }
    if (!f.using && emergency && !f.throwing)
      f.throwing = { slot: pot, deadline: now + 950 }
    if (
      f.throwing &&
      (pot !== f.throwing.slot || !needsPot || now > f.throwing.deadline)
    ) {
      f.throwing = null
      f.retrySplash = now + 300
      p.splashCancelled++
    }
    // Eat earlier in a quiet gap, without overwriting active regeneration.
    const room = dist >= 4 && now - f.lastDamage >= 900
    const safeMeal = room && dist >= 7 && !draining && food != null && food < 18
    const meal = isApple(offhand) ? offhand : slots[apple]
    const eatForFood = safeMeal && (food <= 6 || meal?.name === "golden_apple")
    // Give saturation one short opportunity to heal. Only extend on
    // observed HP gain, since servers can disable natural regeneration.
    const canWait =
      room && fastRegen && !draining && b.health >= 12 && b.health < 20
    if (!canWait) f.regenWait = null
    else f.regenWait ??= now
    const recoveringFood =
      canWait &&
      (now - f.regenWait < 600 ||
        (now - f.gainedAt < 600 && now - f.regenWait < 2000))
    const needsApple =
      effective <= (room ? (p.armorLow ? 18 : 16) : 14) && !recoveringFood
    p.recovery = critical
      ? "critical"
      : needsPot
        ? "urgent"
        : eatForFood
          ? "food"
          : recoveringFood
            ? "saturation"
            : regenerating
              ? "regeneration"
              : absorption > 0
                ? "absorption"
                : "normal"
    if (
      !f.using &&
      !f.throwing &&
      !f.thrown &&
      (needsApple || eatForFood) &&
      (isApple(offhand) || apple >= 0) &&
      (!regenerating || critical || (safeMeal && food <= 6)) &&
      now - f.heal >= 4700 &&
      now - f.splash >= 700 &&
      !(needsPot && pot >= 0 && now - f.splash < 1800) &&
      !(f.pending && b.health <= 10)
    ) {
      f.heal = now
      p.heals++
      p.apples++
      p.appleReason = eatForFood && !needsApple ? "food" : "health"
      p.appleHand = isApple(offhand) ? "off" : "main"
      use(apple, "apple")
    }
    // Only re-buff in a quiet gap, using vanilla 1.21.11 drinkable potions.
    if (
      !f.using &&
      !f.throwing &&
      !f.thrown &&
      !f.pending &&
      !needsApple &&
      !needsPot &&
      dist >= 12 &&
      self.onGround &&
      now - f.lastDamage >= 1500 &&
      now >= (f.buffRetry ?? 0) &&
      !b.inventory.selectedItem
    ) {
      const buff = slots.findIndex((item) => {
        if (item?.name !== "potion") return false
        const data = item.componentMap?.get("potion_contents")?.data
        if (!data || data.customEffects?.length) return false
        const name = [13, 14, 15].includes(data.potionId)
          ? "Speed"
          : [34, 35, 36].includes(data.potionId)
            ? "Strength"
            : null
        const id = name && b.registry?.effectsByName?.[name]?.id
        if (id == null) return false
        const effect = self.effects?.[id]
        if (!effect) return true
        const elapsed = (now - (applied.get(effect) ?? now)) / tickMs
        return effect.duration >= 0 && effect.duration - elapsed <= 80
      })
      if (buff >= 0) {
        f.buffRetry = now + 3000
        b.clearControlStates()
        p.phase = "buff"
        use(buff)
        return
      }
    }
    const healing = !!(f.using || f.throwing || now - f.splash < 250)
    if (!healing && b.quickBarSlot !== sword) {
      b.setQuickBarSlot(sword)
      f.ready = now + cooldown
    }
    const dx = e.position.x - pos.x,
      dz = e.position.z - pos.z
    // Track lateral motion by at most one tick. The attack gate below
    // still uses the current target and the actual cursor intersection.
    const horizontalSpeed = f.targetPos
      ? Math.hypot(e.position.x - f.targetPos.x, e.position.z - f.targetPos.z)
      : 0
    const lead =
      !healing &&
      dist < 4 &&
      horizontalSpeed > 0 &&
      horizontalSpeed < 0.45 &&
      !f.throwing
        ? Math.min(0.65 + latency, 0.16 / horizontalSpeed)
        : 0
    const aimX = lead ? dx + lead * (e.position.x - f.targetPos.x) : dx
    const aimZ = lead ? dz + lead * (e.position.z - f.targetPos.z) : dz
    // Project target travel onto our left axis. Ignore teleports and
    // smooth single-packet changes before committing to a new lane.
    const cross =
      f.targetPos && horizontalSpeed < 0.45 && dist > 0
        ? ((e.position.x - f.targetPos.x) * dz -
            (e.position.z - f.targetPos.z) * dx) /
          dist
        : 0
    f.cross =
      !f.targetPos || horizontalSpeed >= 0.45 || healing || dist > 4
        ? 0
        : (f.cross ?? 0) * 0.65 + cross * 0.35
    // Learn from the opponent's own displacement, not our knockback.
    // Discount old evidence quickly when they switch directions.
    const radial =
      f.targetPos && horizontalSpeed < 0.45 && dist > 0 && dist < 6
        ? ((e.position.x - f.targetPos.x) * dx +
            (e.position.z - f.targetPos.z) * dz) /
          dist
        : 0
    f.trend = f.trend * 0.75 + radial * 0.25
    const rush = f.trend < -0.075
    const kite = f.trend > 0.075
    const untilStrike = f.lastStrike + (f.cadence ?? 0) - p.ticks
    const anticipate = f.intervals >= 2 && untilStrike >= 0 && untilStrike <= 4
    const exposed =
      (draining || vitals.weak || now - f.lastDamage < 650) &&
      effective <= (vitals.resistant ? 10 : 13)
    const unstable = p.ticks <= (f.unstableUntil ?? -1)
    const previous = p.attempts.at(-1)
    // Keep a confirmed double through landing. Only reserve enough time
    // for a real descent within the original 20-tick chain definition.
    const third =
      previous?.chain >= 2 &&
      p.ticks - previous.tick <= 20 &&
      previous.tick > (f.lastCorrection ?? -1) &&
      !unstable &&
      !healing &&
      !kite &&
      b.health > 10 &&
      !impaired(b)
    const repeated = p.ticks - (f.incomingCrit ?? -Infinity) <= 24
    const underCombo = p.ticks <= (f.breakUntil ?? -1)
    // React before descent. Ignore steps, single packet spikes and our
    // own launch of the target immediately after a hit.
    const dy = f.targetPos ? e.position.y - f.targetPos.y : 0
    const height = e.position.y - pos.y
    const track =
      f.targetPos &&
      horizontalSpeed < 0.65 &&
      Math.abs(dy) < 0.65 &&
      self.onGround &&
      !unstable &&
      !healing &&
      !kite &&
      dist < 3.6 &&
      now - f.hurt >= 300
    if (!track || height < 0.15) {
      f.rises = 0
      f.dodgeUntil = -1
    } else if (dy > 0.055) f.rises = (f.rises ?? 0) + 1
    const threat =
      ((repeated || anticipate) &&
        dy >= (repeated ? 0.16 : 0.22) &&
        height >= 0.28) ||
      (f.rises >= 2 && height >= 0.58 && dy > 0) ||
      (dy < -0.04 && height > 0.32 && (anticipate || repeated))
    if (
      track &&
      threat &&
      p.ticks - f.lastStrike >= 6 &&
      p.ticks > (f.dodgeReady ?? 0)
    ) {
      f.dodgeUntil = p.ticks + 5
      f.dodgeReady = p.ticks + 9
      f.dodgeSide = Math.abs(f.cross) > 0.04 ? -Math.sign(f.cross) : -f.side
    }
    // Two rapid attributed hits: leave the attack line on landing even
    // if the next jump has not started. Never steer against an impulse.
    const breaking =
      underCombo &&
      !healing &&
      !unstable &&
      self.onGround &&
      !kite &&
      dist < 3.25 &&
      p.ticks > (f.resyncUntil ?? -1)
    const evade = breaking || (!!track && p.ticks <= f.dodgeUntil)
    const defend =
      evade ||
      (!healing &&
        dist < 3 &&
        !kite &&
        (rush || (anticipate && !third) || exposed))
    p.strategy = breaking
      ? "break"
      : evade
        ? "dodge"
        : defend
          ? "space"
          : kite
            ? "pursue"
            : "balanced"
    if (defend) p.defensiveTicks++
    f.targetPos = e.position.clone()
    const yaw = Math.atan2(-aimX, -aimZ)
    const delta = Math.atan2(Math.sin(yaw - self.yaw), Math.cos(yaw - self.yaw))
    const horizontal = Math.hypot(dx, dz)
    const pearl = slots.findIndex(
      (x) => x?.name === "ender_pearl" && x.count > 0,
    )
    const canPearl =
      !healing &&
      !f.pending &&
      pearl >= 0 &&
      b.health >= 16 &&
      age >= 6500 &&
      now >= pearlReady &&
      now - f.pearl >= 15000 &&
      self.onGround &&
      !self.isInWater &&
      p.ticks > (f.walkUntil ?? 0) &&
      horizontal >= 14 &&
      horizontal <= 32 &&
      Math.abs(e.position.y - pos.y) < 0.5 &&
      Math.abs(delta) < 0.15
    const arc = canPearl
      ? pearlPitch(b, pos, yaw, horizontal - 3, self.velocity)
      : null
    const pitch =
      arc ??
      (f.throwing
        ? -1.52
        : Math.atan2(e.position.y + 1.25 - pos.y - 1.62, horizontal))
    // Ease into the target, settling small residual errors in one tick.
    const clamp = (x) =>
      Math.sign(x) *
      Math.min(Math.abs(x), f.using ? 0.16 : 0.48, 0.07 + Math.abs(x) * 0.62)
    // Before simulation, the current pose is the last published one. Require the existing
    // rotation to intersect the target before sending an attack.
    // A correction invalidates the previous viewpoint. Let the normal
    // movement update publish the new pose before acting on that ray.
    const settling = p.ticks <= (f.resyncUntil ?? -1)
    const opening = Math.max(0, dist - (f.lastRange ?? dist))
    f.lastRange = dist
    // Allow for opening distance over the next two ticks. Never expand
    // the existing cursor limit, especially after a corrected position.
    // A stale unconfirmed swing temporarily favors a closer retry.
    if (previous && !previous.checked && p.ticks - previous.tick >= 12) {
      previous.checked = true
      if (!previous.hurtTick) f.cautiousUntil = p.ticks + 24
    }
    const cautious = unstable || p.ticks <= f.cautiousUntil
    const reach = cautious ? 2.55 : p.ticks <= (f.walkUntil ?? 0) ? 2.65 : 2.8
    const separating = Math.max(opening, radial, 0)
    const safeRange = dist + Math.min(0.55, separating * (1 + latency)) <= reach
    if (!safeRange && dist <= 2.8 && !healing) p.rangeHolds++
    const rayReady =
      !healing &&
      now - f.hit >= (unstable ? cooldown - 60 : cooldown) &&
      safeRange &&
      Math.abs(delta) < 0.2 &&
      b.entityAtCursor(reach) === e
    // After repeated relocations require two consecutive views of the
    // same reachable target, not just one transient cursor intersection.
    const steady = f.rayTick === p.ticks - 1
    const charged =
      rayReady &&
      now >= f.ready &&
      now - f.hit >= cooldown &&
      now - f.hurt >= 10 * tickMs
    const inSight = charged && (!unstable || steady)
    if (rayReady) f.rayTick = p.ticks
    if (charged && !inSight) p.aimHolds++
    if (charged && settling) p.pausedAttacks++
    const pearlAligned =
      arc !== null &&
      Math.abs(self.pitch - arc) < 0.025 &&
      Math.abs(delta) < 0.035
    const aimedDown = self.pitch < -1.42
    b.look(
      self.yaw + clamp(delta),
      self.pitch + clamp(pitch - self.pitch),
      true,
    ).catch(() => {
      if (f === fight) end("look failed")
    })
    const grounded = !!self.onGround
    if (pearlAligned) {
      b.setQuickBarSlot(pearl)
      f.pearlCount = slots[pearl].count
      f.pearlSlot = pearl
      b.activateItem()
      f.pearl = now
      p.pearls++
    }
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
    // S-tap on confirmed contact only, then release before the next jump.
    const tap =
      !healing &&
      !settling &&
      !recovering &&
      dist < 2.42 &&
      opening < 0.06 &&
      p.ticks <= (f.tapUntil ?? -1)
    const retreat =
      healing || evade || tap || (dist < (defend ? 2.35 : 1.95) && away < 0.1)
    // Avoid reversing direction against an incoming impulse at close range.
    const displaced = away > 0.1 && dist <= 2.58
    const back =
      grounded &&
      aligned &&
      retreat &&
      !(f.using && self.isCollidedHorizontally) &&
      away < 0.1 &&
      terrain(self.yaw + Math.PI) === 1
    if (
      grounded &&
      aligned &&
      !healing &&
      !recovering &&
      !displaced &&
      !settling &&
      dist <= 3 &&
      now >= (f.turn ?? 0)
    ) {
      // Follow a crossing opponent. Pivot after taking a hit if the
      // opponent is holding their lane. Keep the same side between cues.
      const lane = Math.abs(f.cross) > 0.07 ? Math.sign(f.cross) : 0
      const pivot = now - f.lastDamage < 350 && f.pivot !== f.lastDamage
      if (lane || pivot) {
        if (pivot) f.pivot = f.lastDamage
        const next = lane || -f.side
        if (next !== f.side) {
          f.side = next
          f.turn = now + (rush ? 200 : kite ? 350 : 300)
        }
      }
    }
    let side = breaking ? f.breakSide : evade ? f.dodgeSide : f.side
    let lateral = false
    if (
      grounded &&
      aligned &&
      !displaced &&
      !(unstable && front && !recovering && !healing) &&
      (evade || healing || !front || recovering || (dist <= 3 && front === 1))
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
    // Separate start/stop distances so small range changes don't tap
    // forward on alternating ticks. Close sooner on a retreating target.
    f.closing =
      !healing &&
      aligned &&
      (dist > (f.closing ? 2.38 : cautious || kite ? 2.48 : 2.58) ||
        (dist > (kite ? 2.32 : 2.45) && opening > 0.08 && opening < 0.45))
    const closeGap = f.closing || (grounded && away > 0.1 && dist > 2)
    // During repeated corrections let an outward airborne impulse
    // settle before driving forward. Always keep server velocity intact.
    const drift =
      (unstable || now - f.lastDamage < 250) &&
      !grounded &&
      away > 0.1 &&
      p.ticks - (f.impulseTick ?? -Infinity) <= 3
    if (drift && closeGap) p.impulseHolds++
    const forward =
      !evade &&
      !drift &&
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
    // Keep a single retreat direction during use. Prefer backing away
    // unless the floor behind us is unsafe, then take the clear side.
    if (tap && back && f.tapCounted !== f.tapUntil) {
      f.tapCounted = f.tapUntil
      p.spacingTaps++
    }
    if ((f.using || (tap && !evade)) && back) lateral = false
    if (breaking && (back || lateral) && f.breakCounted !== f.breakUntil) {
      f.breakCounted = f.breakUntil
      p.breakAttempts++
    }
    if (
      evade &&
      !breaking &&
      (back || lateral) &&
      f.dodgeCounted !== f.dodgeUntil
    ) {
      p.dodges++
      f.dodgeCounted = f.dodgeUntil
    }
    // Stop pressing movement into a collision while eating.
    if (f.using && self.isCollidedHorizontally) lateral = false
    const sprint =
      forward &&
      dist > 3.25 &&
      p.ticks > f.critUntil &&
      p.ticks > (f.walkUntil ?? 0) &&
      !recovering &&
      (food == null || food > 6) &&
      !vitals.blind &&
      !self.isCollidedHorizontally
    const clearAbove = (point) =>
      [2, 3].every(
        (y) => b.blockAt(point.offset(0, y, 0))?.boundingBox === "empty",
      )
    // Once a descending strike lands, re-launch on the first safe
    // landing during recharge. Never delay a ready grounded attack.
    const chain =
      previous?.falling &&
      previous.hurtTick &&
      previous.tick > (f.lastCorrection ?? -1) &&
      now - f.hit < cooldown &&
      (opening < 0.09 || (radial <= 0.03 && horizontal <= 2.35)) &&
      !kite
    const jumpReady =
      grounded &&
      air(b.blockAt(pos)) &&
      !healing &&
      !settling &&
      (self.velocity?.y ?? 0) <= 0 &&
      now - f.jump >= 11 * 50 &&
      !unstable &&
      !evade &&
      !exposed &&
      !(anticipate && threat) &&
      !self.isInWater &&
      !self.isInLava &&
      !self.isInWeb &&
      !b.vehicle &&
      !self.isCollidedHorizontally &&
      now - f.pearl > 1400 &&
      arc === null &&
      p.ticks > (f.walkUntil ?? 0) &&
      clearAbove(pos)
    const runJump =
      jumpReady &&
      sprint &&
      dist > 7 &&
      front === 1 &&
      Math.abs(delta) < 0.18 &&
      [1, 2, 3, 4].every((n) => {
        const v = pos.offset(
          -Math.sin(self.yaw) * n,
          0,
          -Math.cos(self.yaw) * n,
        )
        return safeFloor(b, v) && clearAbove(v)
      })
    // Start the jump during sword recharge. Only wait for descent while
    // the opponent remains close. A missed launch cannot lock out swings.
    // Aim for full charge on descent. Retry on landing after knockback
    // while there is still time to jump. Never postpone a ready ground hit.
    const remaining = (f.hit + cooldown - now) / 50
    const forecast = horizontal + Math.max(0, f.trend + away) * (3 + latency)
    const critJump =
      jumpReady &&
      !sprint &&
      !recovering &&
      !back &&
      front === 1 &&
      Math.abs(delta) < 0.18 &&
      horizontal >= 1.85 &&
      forecast <= (chain ? 2.85 : 2.78) &&
      Math.abs(e.position.y - pos.y) < 0.9 &&
      remaining > 0 &&
      remaining <= (chain ? 8 : 7) &&
      now >= f.ready &&
      b.health > 10 &&
      !impaired(b) &&
      Math.abs(away) < 0.1 &&
      (!lateral ||
        clearAbove(
          pos.offset(
            -Math.sin(self.yaw + (side * Math.PI) / 2),
            0,
            -Math.cos(self.yaw + (side * Math.PI) / 2),
          ),
        ))
    const jump =
      runJump ||
      critJump ||
      (forward && front === 2 && grounded && !settling && !evade)
    if (jump) f.jump = now
    if (runJump) p.chaseJumps++
    if (critJump) {
      f.critUntil = p.ticks + 10
      p.critJumps++
      if (chain) p.chainJumps++
      if (chain && third) p.thirdLaunches++
    }
    const falling =
      !grounded &&
      air(b.blockAt(pos)) &&
      velocity?.y < 0 &&
      pos.y < f.lastY &&
      !sprint &&
      !self.isInWater &&
      !self.isInWeb &&
      !b.vehicle &&
      !impaired(b)
    f.lastY = pos.y
    const waitForFall =
      (f.critUntil >= p.ticks ||
        (third && velocity?.y > 0 && p.ticks - previous.tick <= 17)) &&
      !grounded &&
      !falling &&
      b.health > 10 &&
      horizontal < 2.8 &&
      opening < 0.14
    b.setControlState("back", back)
    p.motion = {
      jump,
      sprint,
      forward,
      back,
      side: lateral ? side : 0,
      front: grounded ? front : null,
    }
    b.setControlState("forward", forward)
    b.setControlState("sprint", sprint)
    b.setControlState("jump", jump)
    b.setControlState("left", lateral && side === 1)
    b.setControlState("right", lateral && side === -1)
    if (healing) {
      p.phase = f.throwing ? "splash" : f.using ? "apple" : "retreat"
      // Allow a short retreat to reduce shared healing. Never delay a
      // critical throw for separation, or throw over a missing floor.
      if (
        f.throwing &&
        f.releaseTick !== p.ticks &&
        aimedDown &&
        (critical ||
          Math.hypot(velocity?.x ?? 0, velocity?.z ?? 0) < 0.3 ||
          f.throwing.deadline - now < 400) &&
        grounded &&
        !settling &&
        pot >= 0 &&
        (critical || dist >= 2.35 || f.throwing.deadline - now <= 600) &&
        b.blockAt(pos.offset(0, -0.1, 0))?.boundingBox === "block" &&
        !self.isInWater &&
        !self.isInLava
      ) {
        f.outcome = {
          tick: p.ticks,
          hp: +b.health.toFixed(2),
          peak: +b.health.toFixed(2),
          range: p.range,
        }
        p.splashHistory.push(f.outcome)
        if (p.splashHistory.length > 6) p.splashHistory.shift()
        f.thrown = { slot: pot }
        b.setQuickBarSlot(pot)
        b.activateItem()
        f.throwing = null
        f.secondPot = followup
        if (followup) p.followupPots++
        f.splash = now
        p.heals++
        p.splashes++
      }
      return
    }
    p.phase = pearlAligned ? "pearl" : dist <= 3 ? "melee" : "chase"
    if (inSight && !settling && !waitForFall && !sprint) {
      if (falling) p.fallingSwings++
      f.critUntil = 0
      b.attack(e)
      p.swings++
      f.hit = now
      p.attempts.push({
        tick: p.ticks,
        range: p.range,
        yaw: p.yawError,
        falling,
        grounded,
      })
      if (p.attempts.length > 12) p.attempts.shift()
    }
  }
  b.on("forcedMove", () => {
    if (fight && clock() - fight.start > 5000) {
      b.pilot.corrections++
      fight.critUntil = 0
      fight.rayTick = undefined
      fight.breakUntil = -1
      fight.dodgeUntil = -1
      fight.lastY = undefined
      fight.targetPos = undefined
      fight.closing = false
      fight.lastRange = undefined
      fight.tapUntil = -1
      b.jumpQueued = false
      const tick = b.pilot.ticks
      if (tick - (fight.lastCorrection ?? -Infinity) <= 3)
        fight.neutralUntil = tick + 1
      fight.trend = 0
      fight.corrections = fight.corrections.filter((t) => tick - t < 40)
      fight.corrections.push(tick)
      if (fight.corrections.length >= 3) {
        fight.unstableUntil = tick + 20
        fight.turn = clock() + 250
      }
      fight.lastCorrection = tick
      fight.resyncUntil = b.pilot.ticks + 1
      fight.walkUntil = b.pilot.ticks + 8
      if (fight.impact) fight.impact.record.corrected = true
      // Keep the progress baseline across small corrections. Clearing
      // it on each forcedMove used to suppress every stuck check.
    }
  })
  // Pair the victim animation and attributed damage in either order.
  // A descending swing alone is not evidence of a critical hit.
  function countCrit(p, last) {
    if (!last?.hurtTick || !last.effectTick || last.crit) return
    last.crit = true
    p.critEffects++
    const prior = p.attempts.at(-2)
    last.chain =
      prior?.crit && last.tick - prior.tick <= 20 ? prior.chain + 1 : 1
    if (last.chain === 3) p.tripleChains++
    p.bestCritChain = Math.max(p.bestCritChain, last.chain)
  }
  b.on("entityCriticalEffect", (target) => {
    if (!fight?.uuid || !target) return
    const p = b.pilot
    if (target === b.entity) {
      fight.incomingCrit = p.ticks
      p.incomingCritEffects++
    } else if (target.uuid === fight.uuid) {
      const last = p.attempts.at(-1)
      if (last && p.ticks - last.tick <= 9) {
        last.effectTick = p.ticks
        countCrit(p, last)
      }
    }
  })
  b.on("entityHurt", (target, source) => {
    if (!fight || !target || !fight.uuid) return
    const p = b.pilot
    if (target === b.entity) {
      p.incoming++
      fight.lastDamage = clock()
      if (source?.uuid === fight.uuid) {
        const interval = p.ticks - fight.lastStrike
        if (
          interval >= 9 &&
          interval <= 17 &&
          fight.lastStrike > (fight.lastCorrection ?? -1) &&
          !p.attempts.some((a) => a.hurtTick > fight.lastStrike)
        ) {
          fight.breakUntil = p.ticks + 9
          fight.breakSide =
            Math.abs(fight.cross) > 0.04 ? -Math.sign(fight.cross) : -fight.side
        }
        if (interval >= 9 && interval <= 24) {
          fight.cadence = (fight.cadence ?? interval) * 0.5 + interval * 0.5
          fight.intervals++
          p.strikeInterval = Math.round(fight.cadence)
        } else if (interval > 24) {
          fight.intervals = 0
          fight.cadence = undefined
          p.strikeInterval = null
        }
        if (interval >= 9) fight.lastStrike = p.ticks
      }
      const record = { tick: p.ticks, ticks: 0, rise: 0, horizontal: 0 }
      p.impacts.push(record)
      if (p.impacts.length > 6) p.impacts.shift()
      fight.impact = { record, start: target.position.clone() }
    }
    if (target.uuid !== fight.uuid) return
    fight.hurt = clock()
    if (source !== b.entity) return
    p.hurtEvents++
    fight.breakUntil = -1
    const last = p.attempts.at(-1)
    if (last && !last.hurtTick && fight.hurt - fight.hit < 500) {
      last.hurtTick = p.ticks
      countCrit(p, last)
      if (p.ticks - last.tick <= 4) fight.tapUntil = p.ticks + 2
    }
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

function readVitals(b) {
  const entity = b.entity
  const active = (name) => {
    const id = b.registry?.effectsByName?.[name]?.id
    const effect = id == null ? null : entity.effects?.[id]
    return !!effect && effect.duration !== 0
  }
  const keys = b.registry?.entitiesByName?.player?.metadataKeys
  const index = keys?.indexOf("player_absorption")
  const flags = keys?.indexOf("living_entity_flags")
  const handBusy = flags >= 0 && !!(entity.metadata?.[flags] & 1)
  const shield = index >= 0 ? entity.metadata?.[index] : null
  const absorption = Number.isFinite(shield) && shield > 0 ? shield : 0
  const food =
    Number.isFinite(b.food) && b.food >= 0 && b.food <= 20 ? b.food : null
  const saturation = Number.isFinite(b.foodSaturation)
    ? Math.max(0, Math.min(food ?? 20, b.foodSaturation))
    : null
  const fireproof = active("FireResistance")
  return {
    food,
    saturation,
    absorption,
    handBusy,
    fastRegen: food === 20 && saturation > 0,
    regenerating: active("Regeneration"),
    resistant: active("Resistance"),
    fireproof,
    blind: active("Blindness"),
    weak: active("Weakness"),
    draining:
      active("Poison") ||
      active("Wither") ||
      (!fireproof && !!(entity.metadata?.[0] & 1)),
  }
}

function impaired(b) {
  return ["Blindness", "SlowFalling", "Levitation"].some((name) => {
    const effect = b.registry?.effectsByName?.[name]
    return effect && b.entity.effects?.[effect.id]
  })
}

function air(block) {
  return block && ["air", "void_air", "cave_air"].includes(block.name)
}

function safeFloor(b, v) {
  const floor = b.blockAt(v.offset(0, -0.1, 0))
  return (
    floor?.boundingBox === "block" &&
    ![
      "magma_block",
      "cactus",
      "campfire",
      "soul_campfire",
      "powder_snow",
    ].includes(floor.name) &&
    air(b.blockAt(v)) &&
    air(b.blockAt(v.offset(0, 1, 0)))
  )
}

// Estimate a low throw on level ground with drag, gravity and inherited
// horizontal movement. Reject unknown terrain and narrow landing zones.
export function pearlPitch(b, pos, yaw, distance, velocity) {
  const sx = -Math.sin(yaw),
    sz = -Math.cos(yaw)
  const vx = velocity?.x ?? 0,
    vz = velocity?.z ?? 0
  if (Math.abs(vx * sz - vz * sx) > 0.08) return null
  const speed = 1.5 + vx * sx + vz * sz
  if (speed < 1.2) return null
  const ticks = Math.log(1 - (0.01 * distance) / speed) / Math.log(0.99)
  const travel = (1 - 0.99 ** ticks) / 0.01
  const pitch = Math.asin((3 * (ticks - travel) - 1.52) / (1.5 * travel))
  if (!Number.isFinite(pitch) || Math.abs(pitch) > 0.32) return null
  for (let t = 0; t < ticks; t += 0.25) {
    const k = (1 - 0.99 ** t) / 0.01
    const y = 1.52 + 1.5 * Math.sin(pitch) * k - 3 * (t - k)
    const d = 1.5 * Math.cos(pitch) * k
    if (!air(b.blockAt(pos.offset(sx * d + vx * k, y, sz * d + vz * k))))
      return null
  }
  for (let i = -2; i <= 2; i++)
    for (let j = -1; j <= 1; j++) {
      if (
        !safeFloor(
          b,
          pos.offset(
            sx * (distance + i) + sz * j,
            0,
            sz * (distance + i) - sx * j,
          ),
        )
      )
        return null
    }
  return pitch
}
