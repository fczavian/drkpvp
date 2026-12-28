package dark;

import java.io.File;
import java.util.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.*;

class Kits {
  final Map<String, ItemStack[]> base = new LinkedHashMap<>();

  Kits(File file) {

    var y = YamlConfiguration.loadConfiguration(file);
    for (String kit : y.getKeys(false)) {
      ItemStack[] a = new ItemStack[41];
      int slot = 0;
      for (String t : y.getString(kit).split(" ")) {
        if (t.isBlank()) continue;
        String[] parts = t.replace("@", "").split("[:*]");
        int n = parts.length == 2 ? Integer.parseInt(parts[1]) : 1;
        for (int j = 0; j < (t.contains("*") ? n : 1); j++) {
          String name = parts[0];
          ItemStack item;
          if (Set.of("heal", "speed", "strength", "resist").contains(name)) {
            item = new ItemStack(name.equals("heal") ? Material.SPLASH_POTION : Material.POTION);
            var meta = (PotionMeta) item.getItemMeta();
            meta.setBasePotionType(
                PotionType.valueOf(
                    name.equals("resist")
                        ? "LONG_FIRE_RESISTANCE"
                        : name.equals("heal")
                            ? "STRONG_HEALING"
                            : name.equals("speed") ? "STRONG_SWIFTNESS" : "STRONG_STRENGTH"));
            item.setItemMeta(meta);
          } else
            item =
                new ItemStack(
                    Material.valueOf(name.toUpperCase(Locale.ROOT)), t.contains(":") ? n : 1);
          if (kit.equals("UHC")) {
            switch (name) {
              case "diamond_sword" -> item.addEnchantment(Enchantment.SHARPNESS, 4);
              case "diamond_axe", "diamond_pickaxe" ->
                  item.addEnchantment(Enchantment.EFFICIENCY, 3);
              case "bow" -> item.addEnchantment(Enchantment.POWER, 3);
              case "crossbow" -> item.addEnchantment(Enchantment.PIERCING, 1);
            }
          }
          if (Set.of("DiaPot", "NethPot", "SMP").contains(kit)) {
            if (name.endsWith("_sword")) {
              item.addEnchantment(Enchantment.FIRE_ASPECT, 2);
              item.addEnchantment(Enchantment.UNBREAKING, 3);
            }
            if (name.equals("netherite_axe")) item.addEnchantment(Enchantment.SHARPNESS, 5);
          }
          if (name.equals("mace")) item.addEnchantment(Enchantment.DENSITY, 5);
          if (name.endsWith("_spear")) item.addEnchantment(Enchantment.LUNGE, 3);
          if (name.endsWith("_sword") && !Set.of("Sword", "Boxing", "Axe", "UHC").contains(kit))
            item.addEnchantment(Enchantment.SHARPNESS, 5);
          if (name.equals("bow") && kit.equals("Cart")) item.addEnchantment(Enchantment.FLAME, 1);
          a[t.startsWith("@") ? 40 : slot++] = item;
        }
      }
      if (!Set.of("Sumo", "Boxing", "Bow").contains(kit)) {
        int i = 36;
        for (String part : List.of("BOOTS", "LEGGINGS", "CHESTPLATE", "HELMET")) {
          String mat = (y.getString(kit).contains("netherite") ? "NETHERITE_" : "DIAMOND_") + part;
          ItemStack armor = new ItemStack(Material.valueOf(mat));
          if (!Set.of("Sword", "Axe").contains(kit)) {
            armor.addEnchantment(Enchantment.PROTECTION, kit.equals("UHC") ? 3 : 4);
            if (!kit.equals("UHC")) armor.addEnchantment(Enchantment.UNBREAKING, 3);
            if (kit.equals("NethPot") || kit.equals("SMP"))
              armor.addEnchantment(Enchantment.MENDING, 1);
          }
          a[i++] = armor;
        }
        if (kit.equals("ElytraMace")) a[38] = new ItemStack(Material.ELYTRA);
      }
      base.put(kit, a);
    }
  }

  String encode(String kit, ItemStack[] items) {
    if (Set.of("Crystal", "Anchor", "Mace", "Spear").contains(kit)) {
      byte[] raw = ItemStack.serializeItemsAsBytes(items);
      return raw.length <= 65536 ? "v2." + Base64.getEncoder().encodeToString(raw) : null;
    }
    boolean[] used = new boolean[41];
    List<String> out = new ArrayList<>();
    for (ItemStack item : base.get(kit))
      if (item != null) {
        int i = 0;
        while (i < 41 && (used[i] || !item.equals(items[i]))) i++;
        if (i == 41) return null;
        used[i] = true;
        out.add(item.getType().name() + "@" + i);
      }
    for (int i = 0; i < 41; i++) if (items[i] != null && !used[i]) return null;
    return String.join(",", out);
  }

  ItemStack[] load(String kit, String layout) {
    ItemStack[] a = base.get(kit), out = new ItemStack[41];
    if (layout.startsWith("v2.") && Set.of("Crystal", "Anchor", "Mace", "Spear").contains(kit)) {
      ItemStack[] saved =
          ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(layout.substring(3)));
      for (int i = 0; i < saved.length; i++)
        if (saved[i] != null && saved[i].getType().isAir()) saved[i] = null;
      return saved.length == 41 ? saved : load(kit, "");
    }
    if (layout.contains("@")) {
      boolean[] consumed = new boolean[41];
      for (String entry : layout.split(",")) {
        int cut = entry.lastIndexOf('@');
        if (cut < 0) continue;
        int slot = Integer.parseInt(entry.substring(cut + 1));
        if (slot < 0 || slot >= 41 || out[slot] != null) continue;
        for (int i = 0; i < 41; i++)
          if (!consumed[i]
              && a[i] != null
              && a[i].getType().name().equals(entry.substring(0, cut))) {
            out[slot] = a[i].clone();
            consumed[i] = true;
            break;
          }
      }
      for (int i = 0; i < 41; i++)
        if (a[i] != null && !consumed[i]) {
          int dest = i;
          if (out[dest] != null) {
            dest = 0;
            while (dest < 36 && out[dest] != null) dest++;
            if (dest == 36) return load(kit, "");
          }
          out[dest] = a[i].clone();
        }
      return out;
    }
    int[] pos =
        layout.isEmpty()
            ? new int[0]
            : Arrays.stream(layout.split(",")).mapToInt(Integer::parseInt).toArray();
    boolean ok = Rules.valid(pos, (int) Arrays.stream(a).filter(Objects::nonNull).count());
    int j = 0;
    for (int i = 0; i < 41; i++) if (a[i] != null) out[ok ? pos[j++] : i] = a[i].clone();
    return out;
  }
}
