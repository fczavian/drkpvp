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
          if (Set.of("heal", "speed", "strength").contains(name)) {
            item = new ItemStack(Material.SPLASH_POTION);
            var meta = (PotionMeta) item.getItemMeta();
            meta.setBasePotionType(
                PotionType.valueOf(
                    name.equals("heal")
                        ? "STRONG_HEALING"
                        : name.equals("speed") ? "STRONG_SWIFTNESS" : "STRONG_STRENGTH"));
            item.setItemMeta(meta);
          } else
            item =
                new ItemStack(
                    Material.valueOf(name.toUpperCase(Locale.ROOT)), t.contains(":") ? n : 1);
          if (name.equals("mace")) item.addEnchantment(Enchantment.DENSITY, 5);
          if (name.endsWith("_spear")) item.addEnchantment(Enchantment.LUNGE, 3);
          if (name.endsWith("_sword") && !Set.of("Boxing", "Axe", "UHC").contains(kit))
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
          armor.addEnchantment(Enchantment.PROTECTION, 4);
          armor.addEnchantment(Enchantment.UNBREAKING, 3);
          a[i++] = armor;
        }
        if (kit.equals("ElytraMace")) a[38] = new ItemStack(Material.ELYTRA);
      }
      base.put(kit, a);
    }
  }

  String encode(String kit, ItemStack[] items) {
    boolean[] used = new boolean[41];
    List<String> out = new ArrayList<>();
    for (ItemStack item : base.get(kit))
      if (item != null) {
        int i = 0;
        while (i < 41 && (used[i] || !item.equals(items[i]))) i++;
        if (i == 41) return null;
        used[i] = true;
        out.add("" + i);
      }
    for (int i = 0; i < 41; i++) if (items[i] != null && !used[i]) return null;
    return String.join(",", out);
  }

  ItemStack[] load(String kit, String layout) {
    ItemStack[] a = base.get(kit), out = new ItemStack[41];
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
