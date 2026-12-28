package dark;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.generator.*;

class Terrain extends ChunkGenerator {
  static final String[] maps =
      "Obsidian Court,Crimson Crater,Void Bridge,Ashen Temple,Violet Foundry,Eclipse Garden,Shard Basin,Raven Keep,Ember Rail,Moon Dial"
          .split(",");
  static final String[] ffa =
      "Blade Square,Split Oak,Hammer Rise,Pike Road,Storm Run,Night Wings,Nether Well,Diamond Baths,Broken Village,Prism Flats,Rift Plain,Deep Quarry,Switchyard,Arrow Vale,Golden Grove,Iron Ring,Last Disc,Dune Fault"
          .split(",");
  static final Material[] accents = {
    Material.OBSIDIAN,
    Material.RED_NETHER_BRICKS,
    Material.POLISHED_BASALT,
    Material.CHISELED_DEEPSLATE,
    Material.PURPUR_BLOCK,
    Material.MOSS_BLOCK,
    Material.AMETHYST_BLOCK,
    Material.STONE_BRICKS,
    Material.COPPER_BLOCK,
    Material.QUARTZ_BLOCK
  };
  final int design, r, ceiling;
  final String kit;
  final boolean lobby, editor, publicMap;
  final byte[] columns;

  Terrain(int id, String k, boolean f) {
    design = id;
    kit = k;
    publicMap = f;
    lobby = k.equals("Lobby");
    editor = k.equals("Editor");
    r =
        editor
            ? 7
            : lobby ? 36 : k.contains("Spear") ? 64 : k.equals("Sumo") && !f ? 14 : f ? 52 : 40;
    ceiling = k.contains("Mace") ? 235 : 128;
    columns = new byte[(2 * r + 1) * (2 * r + 1) * 2];
    for (int x = -r; x <= r; x++)
      for (int z = -r; z <= r; z++) {
        int d = Math.max(Math.abs(x), Math.abs(z)), i = index(x, z);
        double a = Math.hypot(x, z), theta = Math.atan2(x, z);
        int h = 64;
        if (k.equals("Sand") || k.equals("UHC"))
          h += (int) Math.round(2 * Math.sin(x * .23 + id) * Math.cos(z * .22));
        if (k.equals("Sumo") && !f && a > 7) h = 40;
        int line =
            switch (id % 10) {
              case 0 -> d % 9;
              case 1 -> (int) a % 8;
              case 2 -> Math.abs(x) % 7;
              case 3 -> Math.abs(x + z) % 10;
              case 4 -> Math.abs(x * z) % 17;
              case 5 -> (int) (a + 4 * Math.cos(theta * 6) + 10) % 10;
              case 6 -> Math.abs(x - z) % 8;
              case 7 -> Math.min(Math.abs(x), Math.abs(z)) % 9;
              case 8 -> Math.abs(z) % 6;
              default -> (int) (Math.abs(Math.sin(theta * 8)) * a) % 12;
            };
        int tower = 0;
        if (lobby || editor) {
          if (d == r - 1)
            tower = d == Math.min(Math.abs(x), Math.abs(z)) ? 18 : Math.abs(x + z) % 5 == 0 ? 9 : 5;
          if (lobby && Math.abs(x) % 12 == 0 && Math.abs(z) % 12 == 0 && d >= 12)
            tower = 10 + d / 4;
        } else if (d >= r - 4 && d < r && Math.abs(x + z + id) % 11 < 3) tower = 3 + id % 7;
        columns[i] = (byte) h;
        columns[i + 1] = (byte) (tower > 0 ? tower : line == 0 ? -1 : 0);
      }
  }

  int index(int x, int z) {
    return ((x + r) * (2 * r + 1) + z + r) * 2;
  }

  int height(int x, int z) {
    return columns[index(x, z)];
  }

  public void generateNoise(WorldInfo world, Random random, int cx, int cz, ChunkData data) {
    for (int i = 0; i < 16; i++)
      for (int j = 0; j < 16; j++) {
        int x = cx * 16 + i, z = cz * 16 + j, d = Math.max(Math.abs(x), Math.abs(z));
        if (d > r) continue;
        int h = height(x, z), b = columns[index(x, z) + 1];
        if (d == r) {
          data.setRegion(i, 30, j, i + 1, ceiling + 1, j + 1, Material.BARRIER);
          continue;
        }
        data.setBlock(i, 30, j, Material.BEDROCK);
        data.setBlock(i, ceiling, j, Material.BARRIER);
        data.setRegion(i, 31, j, i + 1, h - 3, j + 1, Material.STONE);
        data.setRegion(
            i,
            h - 3,
            j,
            i + 1,
            h,
            j + 1,
            kit.equals("Sand")
                ? Material.SANDSTONE
                : kit.equals("UHC") ? Material.DIRT : Material.DEEPSLATE);
        Material top =
            kit.equals("Sand")
                ? Material.SAND
                : kit.equals("UHC")
                    ? Material.GRASS_BLOCK
                    : b < 0 ? accents[design % 10] : Material.POLISHED_BLACKSTONE_BRICKS;
        if (lobby || editor)
          top =
              (Math.abs(x) <= 2 || Math.abs(z) <= 2)
                  ? Material.POLISHED_DEEPSLATE
                  : b < 0 ? Material.CRYING_OBSIDIAN : Material.BLACKSTONE;
        data.setBlock(i, h, j, top);
        if (b > 0) {
          data.setRegion(i, h + 1, j, i + 1, h + b, j + 1, Material.POLISHED_BLACKSTONE_BRICKS);
          data.setBlock(i, h + b, j, Material.SEA_LANTERN);
          data.setBlock(i, h + b + 1, j, Material.PURPLE_STAINED_GLASS);
        }
        if (!editor && !lobby && d >= r - 6 && d < r - 1) {
          int u = (Math.min(Math.abs(x), Math.abs(z)) + design * 2) % 12;
          int peak = 5 + design % 5 + (int) (3 * Math.sin((u + design) * Math.PI / 6));
          if (d == r - 3 && u < 3) {
            data.setRegion(i, h + 1, j, i + 1, h + peak + 2, j + 1, accents[design % 10]);
            data.setBlock(i, h + peak + 2, j, Material.SEA_LANTERN);
          }
          if (d == r - 3 && design % 3 == 0)
            data.setRegion(i, h + 10, j, i + 1, h + 12, j + 1, accents[design % 10]);
          if (d == r - 5 && u == 1) data.setBlock(i, h, j, Material.OCHRE_FROGLIGHT);
        }
      }
  }

  public Location getFixedSpawnLocation(World w, Random rand) {
    return at(w, 0, 0);
  }

  Location at(World w, int x, int z) {
    return new Location(w, x + .5, height(x, z) + 1, z + .5, z > 0 ? 180 : 0, 0);
  }

  String key() {
    return kit + "-" + design + "-" + publicMap;
  }

  void snapshot(Path folder) throws IOException {
    Path path = folder.resolve(key() + ".bin");
    if (!Files.exists(path)) Files.write(path, columns, StandardOpenOption.CREATE_NEW);
    byte[] saved = Files.readAllBytes(path);
    if (!Arrays.equals(saved, columns)) throw new IOException("Corrupt snapshot " + path);
    System.arraycopy(saved, 0, columns, 0, saved.length);
  }
}
