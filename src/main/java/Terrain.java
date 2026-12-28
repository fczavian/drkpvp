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
      "King’s Meadow,Timberfall,Skyreach,High Plains,Storm Citadel,Cloudbreak,Greenvale,Azure Gardens,Oakridge,Fractured Basin,Netherfall,Frontier Valley,Ironworks,Autumn Fields,Golden Orchard,Night District,Lotus Ring,Sunken Oasis"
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

  record Run(int x, int z, int y, int n, Material m) {}

  final Map<Integer, List<Run>> scene = new HashMap<>();

  static int cell(int x, int z) {
    return x * 100 + z;
  }

  Terrain(int id, String k, boolean f) {
    design = id;
    kit = k;
    publicMap = f;
    lobby = k.equals("Lobby");
    editor = k.equals("Editor");
    if (!editor && !lobby) {
      try (var raw = Terrain.class.getResourceAsStream("/scenes/" + key() + ".bin");
          var stream =
              new DataInputStream(
                  new java.util.zip.GZIPInputStream(
                      Terrain.class.getResourceAsStream("/scenes/" + key() + ".gz")))) {
        columns = raw.readAllBytes();
        r = (int) Math.sqrt(columns.length / 2) / 2;
        ceiling = k.contains("Mace") ? 235 : 128;
        Material[] names =
            Arrays.stream(stream.readLine().toUpperCase(Locale.ROOT).split(" "))
                .map(Material::valueOf)
                .toArray(Material[]::new);
        int v;
        while ((v = stream.read()) != -1) {
          int x = (byte) v, z = stream.readByte();
          scene
              .computeIfAbsent(cell(x >> 4, z >> 4), i -> new ArrayList<>())
              .add(
                  new Run(
                      x & 15,
                      z & 15,
                      stream.readUnsignedByte(),
                      stream.readUnsignedByte(),
                      names[stream.readUnsignedByte()]));
        }
        return;
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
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
      }
    for (Run run : scene.getOrDefault(cell(cx, cz), List.of())) {
      var block = run.m.createBlockData();
      if (block instanceof org.bukkit.block.data.type.Leaves leaves) leaves.setPersistent(true);
      data.setRegion(run.x, run.y, run.z, run.x + 1, run.y + run.n, run.z + 1, block);
    }
  }

  List<Run> diff(ChunkSnapshot snapshot, int cx, int cz) {
    Material[] expected = new Material[256 * (ceiling + 1)];
    for (int i = 0; i < 16; i++)
      for (int j = 0; j < 16; j++) {
        int x = cx * 16 + i, z = cz * 16 + j, d = Math.max(Math.abs(x), Math.abs(z));
        if (d > r) continue;
        int h = height(x, z), off = (i * 16 + j) * (ceiling + 1);
        Arrays.fill(expected, off + 30, off + ceiling + 1, Material.BARRIER);
        if (d == r) continue;
        expected[off + 30] = Material.BEDROCK;
        Arrays.fill(expected, off + 31, off + h - 3, Material.STONE);
        Arrays.fill(
            expected,
            off + h - 3,
            off + h,
            kit.equals("Sand")
                ? Material.SANDSTONE
                : kit.equals("UHC") ? Material.DIRT : Material.DEEPSLATE);
        Arrays.fill(expected, off + h, off + ceiling, Material.AIR);
      }
    for (Run run : scene.getOrDefault(cell(cx, cz), List.of())) {
      int from = (run.x * 16 + run.z) * (ceiling + 1) + run.y;
      Arrays.fill(expected, from, from + run.n, run.m);
    }
    List<Run> out = new ArrayList<>();
    for (int i = 0; i < 16; i++)
      for (int j = 0; j < 16; j++)
        for (int y = 30; y <= ceiling; y++) {
          Material m = expected[(i * 16 + j) * (ceiling + 1) + y];
          if (m != null && snapshot.getBlockType(i, y, j) != m) out.add(new Run(i, j, y, 1, m));
          if (out.size() > 4096) return out;
        }
    return out;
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
    if (!Arrays.equals(saved, columns)) {
      try (var old = Terrain.class.getResourceAsStream("/scenes/" + key() + ".old")) {
        if (old == null
            || !new String(old.readAllBytes())
                .equals(
                    HexFormat.of()
                        .formatHex(
                            java.security.MessageDigest.getInstance("SHA-256").digest(saved))))
          throw new IOException("Unknown snapshot " + path);
        Path bak = path.resolveSibling(key() + ".pre-rc");
        if (!Files.exists(bak)) Files.copy(path, bak);
        Path tmp = Files.createTempFile(folder, "map", ".tmp");
        Files.write(tmp, columns);
        Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (java.security.NoSuchAlgorithmException e) {
        throw new IOException(e);
      }
    }
  }
}
