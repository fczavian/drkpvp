import assert from "node:assert/strict"
import { createRequire } from "node:module"
import { healingSplash } from "./arena.mjs"
const load = createRequire(import.meta.url)
const data = load("minecraft-data")("1.21.11")
const Item = load("prismarine-item")("1.21.11")
const windows = load("prismarine-windows")("1.21.11")
const stack = (potionId, customEffects = []) =>
  Item.fromNotch({
    itemId: data.itemsByName.splash_potion.id,
    itemCount: 1,
    components: [
      { type: "potion_contents", data: { potionId, customEffects } },
    ],
    removeComponents: [],
  })
for (const id of [24, 25]) assert.equal(healingSplash(stack(id)), true)
for (const id of [null, 26, 27, 0])
  assert.equal(healingSplash(stack(id)), false)
assert.equal(healingSplash(stack(25, [{}])), false)
const inv = windows.createWindow(0, "minecraft:inventory", "Inventory")
inv.updateSlot(12, stack(25))
inv.updateSlot(41, new Item(data.itemsByName.glass_bottle.id, 1))
inv.acceptClick({ slot: 12, mouseButton: 5, mode: 2, item: inv.slots[12] })
assert.equal(healingSplash(inv.slots[41]), true)
assert.equal(inv.slots[12].name, "glass_bottle")
assert.ok(!inv.selectedItem)
console.log("PASS 1.21.11 potion components and Prismarine inventory swap")
inv.updateSlot(39, new Item(data.itemsByName.golden_apple.id, 8))
inv.acceptClick({ slot: 45, mouseButton: 3, mode: 2, item: inv.slots[45] })
assert.equal(inv.slots[45].name, "golden_apple")
assert.equal(inv.slots[45].count, 8)
assert.ok(!inv.slots[39] && !inv.selectedItem)
console.log("PASS 1.21.11 golden apple offhand swap")
