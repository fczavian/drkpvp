// Compatibility for the pinned Mineflayer 4.39.1 and Java 1.21.11 only.
// Register after built-in plugins. Keep server positions, acknowledgements
// and teleport ordering under Mineflayer's control.
export function syncPhysics(bot) {
  if (bot.version !== "1.21.11") return
  const client = bot._client
  // lpVec3 already decodes to blocks/tick. The legacy short conversion
  // in Mineflayer divides this value by 8000 a second time.
  client.on("entity_velocity", ({ entityId, velocity }) => {
    bot.entities[entityId]?.velocity.update(velocity)
    if (
      entityId === bot.entity?.id &&
      Math.hypot(velocity.x, velocity.y, velocity.z) > 0.08
    )
      bot.emit("duelImpulse")
  })

  // Position-relative and velocity-relative flags are independent.
  // Capture pre-teleport state before the built-in position listener.
  let relocated = false
  const prior = new WeakMap()
  client.prependListener("position", (packet) => {
    if (!bot.entity) return
    const { velocity, yaw, pitch } = bot.entity
    prior.set(packet, { velocity: velocity.clone(), yaw, pitch })
  })
  client.on("position", (packet) => {
    const old = prior.get(packet)
    if (!old) return
    relocated = true
    const { flags, dx, dy, dz } = packet
    let { x, y, z } = old.velocity
    if (flags.yawDelta) {
      const pitch = bot.entity.pitch - old.pitch
      const yaw = bot.entity.yaw - old.yaw
      const a = y * Math.cos(pitch) + z * Math.sin(pitch)
      z = z * Math.cos(pitch) - y * Math.sin(pitch)
      y = a
      const b = x * Math.cos(yaw) + z * Math.sin(yaw)
      z = z * Math.cos(yaw) - x * Math.sin(yaw)
      x = b
    }
    bot.entity.velocity.set(
      dx + (flags.dx ? x : 0),
      dy + (flags.dy ? y : 0),
      dz + (flags.dz ? z : 0),
    )
  })
  // Report the actual keys used by the simulation when they change.
  // Mineflayer's walking controls only report shift on this version.
  let last = 0
  function reportKeys() {
    if (bot.vehicle || client.state !== "play") {
      last = 0
      return
    }
    const { forward, back, left, right, jump, sneak, sprint } = bot.controlState
    const inputs = {
      forward,
      backward: back,
      left,
      right,
      jump,
      shift: sneak,
      sprint,
    }
    const mask = Object.values(inputs).reduce(
      (v, key, i) => v | (Number(key) << i),
      0,
    )
    if (mask !== last) client.write("player_input", { inputs })
    last = mask
  }

  // Mineflayer's physicsTick fires AFTER simulation. Choose controls and
  // yaw before integration so movement and the reported pose agree.
  const physics = bot.physics
  const simulate = physics.simulatePlayer
  physics.simulatePlayer = (state, world) => {
    // A teleport carries no collision state. Check the new footprint
    // before choosing ground acceleration or allowing a jump.
    const moved = relocated
    relocated = false
    if (moved) {
      bot.jumpQueued = false
      state.onGround = bot.entity.onGround = supported(state.pos, world)
    }
    bot.emit("duelInput")
    // A held use must not inherit sprint or a queued jump from pursuit.
    if (bot.duelConsuming) {
      bot.setControlState("sprint", false)
      bot.setControlState("jump", false)
      bot.jumpQueued = false
    }
    reportKeys()
    state.yaw = bot.entity.yaw
    state.pitch = bot.entity.pitch
    state.jumpQueued = bot.jumpQueued
    // The protocol mapper names attribute 22 generic.movement_speed.
    // Keep all server effects, but let physics apply sprint exactly once.
    const key = physics.movementSpeedAttribute
    const speed =
      state.attributes?.["generic.movement_speed"] ?? state.attributes?.[key]
    if (speed) {
      const modifiers = speed.modifiers.filter(
        (m) => !["minecraft:sprinting", "sprinting"].includes(m.uuid),
      )
      state.attributes = { ...state.attributes, [key]: { ...speed, modifiers } }
    }
    const c = state.control
    const length = Math.hypot(c.forward - c.back, c.left - c.right)
    // Scale acceleration input only. Never scale incoming velocity or drag.
    const slowing = bot.duelConsuming === true
    if (slowing || length > 1) {
      const scale = (slowing ? 0.2 : 1) / Math.max(1, length)
      state.control = {
        ...c,
        forward: c.forward * scale,
        back: c.back * scale,
        left: c.left * scale,
        right: c.right * scale,
        sprint: !slowing && c.sprint,
      }
    }
    // Modern player motion uses the horizontal vector for the resting
    // threshold. Per-axis clipping loses the small component of angled KB.
    const threshold = physics.negligeableVelocity
    const vectorMotion = !state.isInWater && !state.isInLava && !bot.vehicle
    if (vectorMotion) {
      if (Math.hypot(state.vel.x, state.vel.z) < threshold)
        state.vel.x = state.vel.z = 0
      if (Math.abs(state.vel.y) < threshold) state.vel.y = 0
      physics.negligeableVelocity = 0
    }
    try {
      const resting = moved && state.onGround && state.vel.y === 0
      const next = simulate(state, world)
      // A zero vertical step has no downward collision to detect.
      if (
        resting &&
        next.pos.y === bot.entity.position.y &&
        !next.isInWater &&
        !next.isInLava &&
        !bot.vehicle
      )
        next.onGround = supported(next.pos, world)
      return next
    } finally {
      physics.negligeableVelocity = threshold
      state.control = c
    }
  }
}

// Test the player's 0.6 block footprint against actual collision boxes,
// including partial blocks and shapes extending above their own cell.
function supported(pos, world) {
  const epsilon = 1e-7
  for (let x = Math.floor(pos.x - 0.3); x <= Math.floor(pos.x + 0.3); x++)
    for (let z = Math.floor(pos.z - 0.3); z <= Math.floor(pos.z + 0.3); z++)
      for (let y = Math.floor(pos.y); y >= Math.floor(pos.y) - 2; y--) {
        const block = world.getBlock(
          pos.offset(x - pos.x, y - pos.y, z - pos.z),
        )
        for (const [x0, , z0, x1, top, z1] of block?.shapes ?? [])
          if (
            Math.abs(pos.y - y - top) < epsilon &&
            pos.x + 0.3 > x + x0 + epsilon &&
            pos.x - 0.3 < x + x1 - epsilon &&
            pos.z + 0.3 > z + z0 + epsilon &&
            pos.z - 0.3 < z + z1 - epsilon
          )
            return true
      }
  return false
}
