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
  })

  // Position-relative and velocity-relative flags are independent.
  // Capture pre-teleport state before the built-in position listener.
  const prior = new WeakMap()
  client.prependListener("position", (packet) => {
    if (!bot.entity) return
    const { velocity, yaw, pitch } = bot.entity
    prior.set(packet, { velocity: velocity.clone(), yaw, pitch })
  })
  client.on("position", (packet) => {
    const old = prior.get(packet)
    if (!old) return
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
  bot.on("physicsTick", () => {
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
  })
}
