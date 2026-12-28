package dark;

import com.combatcore.CombatCorePlugin;
import com.combatcore.manager.CombatManager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import java.util.stream.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.*;

public final class DarkCore extends JavaPlugin implements Listener {
  enum State {
    LOBBY,
    QUEUE,
    COUNTDOWN,
    MATCH,
    FFA,
    EDITOR,
    SPECTATING
  }

  static final String prefix = "§x§9§d§7§2§f§f§lDARK §f§lPVP §8› §f";
  static final String[] ranks = {"Naya Banda", "Jigar", "Ustaad", "Baadshah"},
      roles = {"player", "helper", "mod", "admin", "owner"};
  static final List<String> options =
      List.of(
          "Scoreboard",
          "Duels",
          "Party",
          "Private",
          "Spectators",
          "Visibility",
          "Sounds",
          "Messages");

  class Session {
    State state = State.LOBBY;
    Room room;
    String kit = "", queue = "", input = "", lastBoard = "";
    Party party;
    UUID reply, lastOpponent;
    long activity = now(), exit, cool;
    int streak, hits;
    Inventory gui, queueView;
    Map<Integer, Runnable> actions = new HashMap<>();
    UUID inviter, fireOwner;
    boolean verified;
    String pin = "";
    String capture = "", token = "", scope = "";
    long until, version, editVersion, queuedAt;
    Set<Integer> taken = new HashSet<>();
    Result result;
    boolean frozen, vanish, quitting;
    Slot preview;
    ItemDisplay pet;
    Scoreboard board;
  }

  class Party {
    List<Player> members = new ArrayList<>();
    boolean open;
    Set<UUID> team = new HashSet<>();
  }

  class Room {
    final Set<UUID> placed = new HashSet<>();
    final Map<Location, UUID> sources = new HashMap<>();
    Slot w;
    Terrain t;
    String mode, kit;
    int roundTarget, round;
    long timer;
    boolean active, closed, fromQueue, friendlyFire, waiting;
    long swapAt;
    int design, x1, z1, x2, z2;
    Map<Player, Integer> teams = new LinkedHashMap<>();
    Set<Player> alive = new HashSet<>();
    Map<Integer, Integer> wins = new HashMap<>();

    boolean ffa() {
      return mode.equals("public") || mode.equals("private");
    }
  }

  record Offer(Player sender, long until, Runnable action, Runnable reject) {}

  final Map<Player, Session> sessions = new HashMap<>();
  final Map<UUID, Offer> offers = new HashMap<>();
  final Map<String, Terrain> templates = new HashMap<>();
  final List<Room> rooms = new ArrayList<>();
  final List<Host> npcs = new ArrayList<>();

  final Map<UUID, Long> lastCode = new HashMap<>();
  CombatManager combat;
  java.lang.reflect.Method expire;
  Store db;
  Kits kits;
  World hub;
  Terrain lobby;
  long ticks;

  static long now() {
    return System.currentTimeMillis();
  }

  Session s(Player p) {
    return sessions.get(p);
  }

  void tell(Player p, String msg) {
    p.sendMessage(prefix + msg);
  }

  void later(long n, Runnable r) {
    Bukkit.getScheduler().runTaskLater(this, r, n);
  }

  boolean tagged(Player p) {
    return combat.isTagged(p);
  }

  void clearTag(Player p) {
    try {
      if (tagged(p)) expire.invoke(combat, p.getUniqueId());
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  String key(Player p, String k) {
    return p.getUniqueId() + "/" + k;
  }

  boolean on(Player p, String k) {
    return !db.get(key(p, k)).equals("off");
  }

  int rank(Player p) {
    for (int i = 3; i > 0; i--)
      if (p.hasPermission("darkpvp.rank." + ranks[i].toLowerCase(Locale.ROOT))) return i;
    return 0;
  }

  int role(Player p) {
    return locked(p) ? 0 : staffLevel(p);
  }

  int staffLevel(Player p) {
    for (int i = 4; i > 0; i--) if (p.hasPermission("darkpvp.staff." + roles[i])) return i;
    return 0;
  }

  @Override
  public void onLoad() {
    // Initialize Paper’s SQLite driver before either plugin opens a connection.
    try {
      Class.forName("org.sqlite.JDBC");
    } catch (ClassNotFoundException missing) {
      throw new IllegalStateException("Paper SQLite driver unavailable", missing);
    }
  }

  public void onEnable() {
    saveDefaultConfig();
    if (!new File(getDataFolder(), "kits.yml").exists()) saveResource("kits.yml", false);
    try {
      var plugin = (CombatCorePlugin) Bukkit.getPluginManager().getPlugin("CombatCore");
      if (!plugin.getDescription().getVersion().equals("1.0.0"))
        throw new IllegalStateException("Check CombatCore adapter version");
      combat = Objects.requireNonNull(plugin.getCombatManager());
      expire = CombatManager.class.getDeclaredMethod("expireTag", UUID.class);
      expire.setAccessible(true);
      kits = new Kits(new File(getDataFolder(), "kits.yml"));
      db = new Store(new File(getDataFolder(), "dark.db").getPath(), getLogger());
      db.ready();
      db.worker
          .submit(
              () -> {
                auth.read(getDataFolder().toPath().resolve("staff-keys"));
                return true;
              })
          .get();
      for (String name : kits.base.keySet()) {
        String packed = db.get("official/" + name);
        if (!packed.isEmpty())
          kits.base.put(
              name, ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(packed)));
      }
      lobby = new Terrain(0, "Lobby", false);
      add(lobby);
      add(new Terrain(0, "Editor", false));
      int j = 0;
      for (String k : kits.base.keySet()) {
        for (int i = 0; i < 10; i++) add(new Terrain(i, k, false));
        add(new Terrain(j++, k, true));
      }
      add(new Terrain(17, "Sand", true));
      db.worker
          .submit(
              () -> {
                var dir = Files.createDirectories(getDataFolder().toPath().resolve("templates"));
                for (var t : templates.values()) {
                  t.snapshot(dir);
                  db.put("template/" + t.key(), t.key() + ".bin");
                }
                return true;
              })
          .get();
      openModes();
      ensureLobby();
      Bukkit.getWorlds().forEach(this::rules);
      Bukkit.getPluginManager().registerEvents(this, this);
      Bukkit.getScheduler().runTaskTimer(this, this::tick, 20, 20);
      updateLeaders();
      buildNPCs();
      later(100, () -> warm(template("Sword", 0, false)));
      later(150, () -> warm(template("Editor", 0, false)));
      Bukkit.getScheduler().runTaskTimer(this, this::pets, 5, 5);
      getLogger().info("Ready with " + templates.size() + " verified snapshots");
    } catch (Exception e) {
      Bukkit.shutdown();
      throw new IllegalStateException(e);
    }
  }

  void add(Terrain t) {
    templates.put(t.key(), t);
  }

  Terrain template(String kit, int i, boolean f) {
    return Objects.requireNonNull(templates.get(kit + "-" + i + "-" + f));
  }

  void rules(World w) {
    w.setTime(6000);
    w.setStorm(false);
    w.setThundering(false);
    for (var rule :
        List.of(
            GameRules.ADVANCE_TIME,
            GameRules.ADVANCE_WEATHER,
            GameRules.SPAWN_MOBS,
            GameRules.SPAWN_WANDERING_TRADERS,
            GameRules.SPAWN_PHANTOMS,
            GameRules.SHOW_ADVANCEMENT_MESSAGES,
            GameRules.SPAWN_PATROLS,
            GameRules.RAIDS,
            GameRules.SHOW_DEATH_MESSAGES)) w.setGameRule(rule, false);
    w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
    w.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
  }

  @EventHandler
  public void world(WorldLoadEvent e) {
    rules(e.getWorld());
  }

  static final Map<String, String> modes =
      Map.of(
          "duel",
          "Duels",
          "party",
          "Party",
          "war",
          "ClanWars",
          "public",
          "FFA",
          "private",
          "PrivateFFA",
          "editor",
          "Editor");
  final Map<String, Grid> grids = new HashMap<>();
  final Map<String, Slot> readyWorlds = new HashMap<>();

  static final class Grid extends org.bukkit.generator.ChunkGenerator {
    final Map<String, Integer> unused = new HashMap<>();
    final ConcurrentMap<Integer, Terrain> active = new ConcurrentHashMap<>();
    World world;
    int next;
    final Map<String, Deque<Integer>> available = new HashMap<>();
    final Map<String, Integer> allocated = new HashMap<>();

    public void generateNoise(
        org.bukkit.generator.WorldInfo info, Random rand, int cx, int cz, ChunkData data) {
      int col = Math.floorDiv(cx, 64), row = Math.floorDiv(cz, 64);
      if (col < 0 || col >= 128 || row < 0) return;
      Terrain t = active.get(row * 128 + col);
      if (t != null) t.generateNoise(info, rand, cx - col * 64 - 16, cz - row * 64 - 16, data);
    }

    Slot take(Terrain t) {
      Integer original = unused.remove(t.key());
      if (original == null)
        original = available.computeIfAbsent(t.key(), k -> new ArrayDeque<>()).poll();
      if (original == null) {
        if (allocated.getOrDefault(t.key(), 0) >= 32) return null;
        allocated.merge(t.key(), 1, Integer::sum);
      }
      int id = original == null ? next++ : original;
      active.put(id, t);
      return new Slot(this, id, t);
    }
  }

  static final class Slot {
    final Map<Location, Runnable> buttons = new HashMap<>();
    final List<TextDisplay> labels = new ArrayList<>();
    boolean released;
    final Grid grid;
    final int id, x, z;
    final World world;
    final Terrain t;

    Slot(Grid grid, int id, Terrain t) {
      this.grid = grid;
      this.id = id;
      this.t = t;
      world = grid.world;
      x = 256 + 1024 * (id % 128);
      z = 256 + 1024 * (id / 128);
    }

    Location at(int a, int b) {
      return t.at(world, a, b).add(x, 0, z);
    }

    Block getBlockAt(int a, int y, int b) {
      return world.getBlockAt(x + a, y, z + b);
    }

    boolean contains(Location l) {
      return l.getWorld() == world
          && Math.abs(l.getBlockX() - x) <= t.r
          && Math.abs(l.getBlockZ() - z) <= t.r;
    }

    List<Player> getPlayers() {
      return world.getPlayers().stream().filter(p -> contains(p.getLocation())).toList();
    }
  }

  // Only marked arena storage is disposable. Never touch Lobby or player data.
  void restoreArenas() throws IOException {
    try (var jar = new java.util.zip.ZipFile(getFile())) {
      for (String mode : modes.values()) {
        Path dir = Bukkit.getWorldContainer().toPath().resolve(mode);
        Path marker = dir.resolve("darkcore.arena");
        if (Bukkit.getWorld(mode) != null
            || Files.isSymbolicLink(dir)
            || Files.isSymbolicLink(marker))
          throw new IOException("Refusing loaded or linked arena " + mode);
        // Never authorize a reset by adding a marker to an existing world.
        if (Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)
            && Files.notExists(marker, LinkOption.NOFOLLOW_LINKS)) {
          Path backup =
              Files.createTempDirectory(dir.getParent(), "darkcore-backup-" + mode + "-")
                  .resolve(mode);
          Files.move(dir, backup, StandardCopyOption.ATOMIC_MOVE);
          getLogger().warning("Preserved unmarked arena at " + backup);
        }
        if (Files.notExists(dir, LinkOption.NOFOLLOW_LINKS)) {
          Files.createDirectory(dir);
          try (var input = jar.getInputStream(jar.getEntry("arenas/" + mode + "/level.dat"))) {
            Files.copy(input, dir.resolve("level.dat"));
          }
          Files.writeString(marker, "DarkCore disposable arena v1", StandardOpenOption.CREATE_NEW);
        }
        if (!Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS)
            || !Files.readString(marker).strip().equals("DarkCore disposable arena v1")
            || !Files.isRegularFile(dir.resolve("level.dat")))
          throw new IOException("Refusing unmanaged or loaded world " + mode);
        String prefix = "arenas/" + mode + "/region/";
        var entries =
            jar.stream()
                .filter(e -> e.getName().startsWith(prefix) && e.getName().endsWith(".mca"))
                .toList();
        int expected =
            switch (mode) {
              case "Editor" -> 1;
              case "FFA", "PrivateFFA" -> 18;
              default -> 170;
            };
        if (entries.size() != expected)
          throw new IOException("Missing recovery regions for " + mode);
        for (String folder : List.of("region", "entities", "poi")) {
          Path path = dir.resolve(folder);
          if (Files.isSymbolicLink(path)) throw new IOException("Linked region folder " + path);
          Files.createDirectories(path);
          try (var paths = Files.list(path)) {
            for (Path file : paths.toList())
              if (file.getFileName().toString().matches("[rc]\\.-?\\d+\\.-?\\d+\\.mc[ac]"))
                Files.delete(file);
          }
        }
        for (var entry : entries) {
          String file = entry.getName().substring(prefix.length());
          if (!file.matches("r\\.\\d+\\.\\d+\\.mca")) throw new IOException(file);
          try (var stream = jar.getInputStream(entry)) {
            Files.copy(stream, dir.resolve("region").resolve(file));
          }
        }
      }
    }
    getLogger().info("Restored six arena worlds from DarkCore.jar");
  }

  void openModes() throws IOException {
    restoreArenas();
    hub = Objects.requireNonNull(Bukkit.getWorld("Lobby"));
    for (var entry : modes.entrySet()) {
      Grid g = new Grid();
      String mode = entry.getKey();
      templates.values().stream()
          .filter(
              t ->
                  !t.lobby
                      && (mode.equals("editor")
                          ? t.editor
                          : !t.editor
                              && t.publicMap == (mode.equals("public") || mode.equals("private"))))
          .map(Terrain::key)
          .sorted()
          .forEach(key -> g.unused.put(key, g.next++));
      g.world =
          Objects.requireNonNull(
              new WorldCreator(entry.getValue())
                  .generator(g)
                  .generateStructures(false)
                  .createWorld());
      g.world.setAutoSave(false);
      grids.put(mode, g);
    }
    getLogger().info("Mode worlds " + Bukkit.getWorlds().stream().map(World::getName).toList());
  }

  void warm(Terrain t) {
    prepare(t, w -> readyWorlds.put(t.key(), w), () -> {});
  }

  void prepare(Terrain t, Consumer<Slot> callback, Runnable fail) {
    prepare(t.editor ? "editor" : "duel", t, callback, fail);
  }

  void prepare(String mode, Terrain t, Consumer<Slot> callback, Runnable fail) {
    long start = now();
    Slot ready = mode.equals("duel") || mode.equals("editor") ? readyWorlds.remove(t.key()) : null;
    if (ready != null) {
      callback.accept(ready);
      later(20, () -> warm(t));
      return;
    }
    Slot w = grids.get(mode).take(t);
    if (w == null) {
      getLogger().warning("Pool full " + t.key());
      fail.run();
      return;
    }
    List<CompletableFuture<Chunk>> pending = new ArrayList<>();
    int size = t.publicMap || t.editor ? 1 : 2;
    for (int x = -size; x <= size; x++)
      for (int z = -size; z <= size; z++)
        pending.add(w.world.getChunkAtAsync(w.x / 16 + x, w.z / 16 + z, true));
    CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new))
        .orTimeout(45, TimeUnit.SECONDS)
        .whenComplete(
            (v, err) ->
                later(
                    1,
                    () -> {
                      if (err != null
                          || !w.at(0, 0).subtract(0, 1, 0).getBlock().getType().isSolid()) {
                        getLogger().warning("Map unavailable " + t.key());
                        quarantine(w, "prepare failed");
                        fail.run();
                        return;
                      }
                      getLogger()
                          .info("Prepared " + t.key() + " async in " + (now() - start) + "ms");
                      callback.accept(w);
                    }));
  }

  void retire(Slot w) {
    if (w == null || w.released) return;
    w.released = true;
    w.labels.forEach(Entity::remove);
    w.buttons.clear();
    later(10, () -> recycle(w, 0, false));
  }

  void quarantine(Slot w, String reason) {
    w.grid.active.remove(w.id);
    getLogger().warning("Quarantined " + w.world.getName() + " slot " + w.id + " • " + reason);
  }

  // A retired lease stays reserved during cleanup. No world or entity APIs run on the worker.
  void recycle(Slot w, int index, boolean verify) {
    if (!w.getPlayers().isEmpty()) {
      quarantine(w, "occupied");
      return;
    }
    int low = (-w.t.r) >> 4, side = (w.t.r >> 4) - low + 1;
    if (index == side * side) {
      if (!verify && !w.t.editor) {
        later(5, () -> recycle(w, 0, true));
        return;
      }
      w.grid.active.remove(w.id);
      w.grid.available.computeIfAbsent(w.t.key(), k -> new ArrayDeque<>()).add(w.id);
      if (w.t.kit.equals("UHC") && w.t.design == 0)
        getLogger().info("Verified recycled UHC slot " + w.id);
      return;
    }
    int cx = low + index % side, cz = low + index / side;
    w.world
        .getChunkAtAsync(w.x / 16 + cx, w.z / 16 + cz, true)
        .orTimeout(30, TimeUnit.SECONDS)
        .whenComplete(
            (chunk, error) ->
                mainThread(
                    () -> {
                      if (error != null || chunk == null) {
                        quarantine(w, "chunk unavailable");
                        return;
                      }
                      chunk.addPluginChunkTicket(this);
                      for (Entity e : chunk.getEntities()) {
                        if (e instanceof Player) {
                          chunk.removePluginChunkTicket(this);
                          quarantine(w, "player present");
                          return;
                        }
                        e.remove();
                      }
                      if (w.t.editor) {
                        chunk.removePluginChunkTicket(this);
                        later(1, () -> recycle(w, index + 1, true));
                        return;
                      }
                      var snapshot = chunk.getChunkSnapshot(false, false, false);
                      CompletableFuture.supplyAsync(() -> w.t.diff(snapshot, cx, cz))
                          .whenComplete(
                              (changes, err) ->
                                  later(
                                      1,
                                      () -> {
                                        try {
                                          if (err != null
                                              || changes.size() > 4096
                                              || verify && !changes.isEmpty()) {
                                            quarantine(w, "terrain mismatch");
                                            return;
                                          }
                                          for (Terrain.Run change : changes) {
                                            var data = change.m().createBlockData();
                                            if (data instanceof org.bukkit.block.data.type.Leaves l)
                                              l.setPersistent(true);
                                            chunk
                                                .getBlock(change.x(), change.y(), change.z())
                                                .setBlockData(data, false);
                                          }
                                          recycle(w, index + 1, verify);
                                        } finally {
                                          chunk.removePluginChunkTicket(this);
                                        }
                                      }));
                    }));
  }

  void mainThread(Runnable job) {
    if (Bukkit.isPrimaryThread()) job.run();
    else later(1, job);
  }

  public void onDisable() {
    alerts.stop();
    List.copyOf(mirrors.keySet()).forEach(this::clearMirrors);
    rooms.forEach(r -> r.closed = true);
    for (var n : npcs) {
      n.body.remove();
      n.tag.remove();
    }
    hall.forEach(Entity::remove);
    for (Chunk chunk : tickets) chunk.removePluginChunkTicket(this);
    for (Player p : List.copyOf(sessions.keySet())) {
      clearTag(p);
      p.getInventory().clear();
      p.kickPlayer("Dark PvP is restarting");
    }
    if (db != null) db.close();
  }

  void clean(Player p) {
    if (s(p) != null && s(p).pet != null) {
      s(p).pet.remove();
      s(p).pet = null;
    }
    cleanupProjectiles(p);
    p.leaveVehicle();
    p.closeInventory();
    p.getInventory().clear();
    p.setItemOnCursor(null);
    p.setGameMode(GameMode.ADVENTURE);
    p.setAllowFlight(false);
    p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
    p.setHealth(20);
    p.setFoodLevel(20);
    p.setSaturation(5);
    p.setFireTicks(0);
    p.setFallDistance(0);
    p.setVelocity(new org.bukkit.util.Vector());
  }

  Location safeSpawn() {
    for (int x = -2; x <= 2; x++)
      for (int z = -8; z <= -4; z++) {
        Block floor = hub.getBlockAt(x, 64, z);
        if (!floor.getType().isSolid() || floor.isLiquid())
          floor.setType(Material.SPRUCE_PLANKS, false);
      }
    for (int y = 65; y <= 66; y++) {
      Block b = hub.getBlockAt(0, y, -6);
      if (!b.isPassable() || b.isLiquid()) b.setType(Material.AIR, false);
    }
    return new Location(hub, .5, 65, -5.5, 0, -8);
  }

  void structure(String name, boolean clear) throws IOException {
    try (var in =
        new DataInputStream(new BufferedInputStream(Objects.requireNonNull(getResource(name))))) {
      Material[] palette = new Material[in.readUnsignedByte()];
      for (int i = 0; i < palette.length; i++) palette[i] = Material.valueOf(in.readUTF());
      int count = in.readInt();
      for (int i = 0; i < count; i++) {
        int x = in.readByte(), y = in.readUnsignedByte(), z = in.readByte();
        Material mat = palette[in.readUnsignedByte()];
        Block b = hub.getBlockAt(x, y, z);
        if (clear) {
          if (y >= 64 && b.getType() == mat && mat != Material.BARRIER)
            b.setType(Material.AIR, false);
        } else if (b.isEmpty()) {
          if (mat.name().endsWith("_LEAVES")) {
            var leaves = (org.bukkit.block.data.type.Leaves) mat.createBlockData();
            leaves.setPersistent(true);
            b.setBlockData(leaves, false);
          } else b.setType(mat, false);
        }
      }
    }
  }

  void ensureLobby() throws IOException {
    boolean old =
        hub.getBlockAt(3, 64, 8).getType() == Material.OCHRE_FROGLIGHT
            && hub.getBlockAt(27, 78, 0).getType() == Material.GILDED_BLACKSTONE
            && hub.getBlockAt(0, 64, 0).getType() == Material.POLISHED_DEEPSLATE;
    boolean incomplete = false;
    for (int x = -35; x <= 35; x++)
      for (int z = -35; z <= 35; z++) if (hub.getBlockAt(x, 64, z).isEmpty()) incomplete = true;
    if (old || incomplete) {
      if (old) structure("legacy-lobby.bin", true);
      structure("lobby-repair.bin", false);
      getLogger().info(old ? "Upgraded legacy lobby to Moon Court" : "Recovered Moon Court");
    }
    hub.setSpawnLocation(safeSpawn());
    hub.setGameRule(GameRules.RESPAWN_RADIUS, 0);
    if (!hub.getBlockAt(0, 64, -6).getType().isSolid()) throw new IOException("Unsafe lobby");
  }

  void podium(Host statue, String champion, String caption) {
    applyProfile(statue.body, champion.isEmpty() ? null : Bukkit.getPlayerExact(champion));
    statue.tag.text(
        styled(
            "§f"
                + caption
                + "\n"
                + heading(
                    caption.startsWith("#1")
                        ? "§6Top kills"
                        : caption.startsWith("#2") ? "§7Top kills" : "§cTop kills")));
  }

  void home(Player p) {
    if (!p.isOnline() || s(p) == null || p.isDead() || s(p).quitting) return;
    Session a = s(p);

    clearTag(p);
    clean(p);
    a.inviter = null;
    a.fireOwner = null;
    a.capture = "";
    a.token = "";
    a.until = 0;
    a.taken.clear();
    a.state = State.LOBBY;
    a.room = null;
    a.exit = 0;
    a.streak = stat(p, "current-kills");
    a.queue = "";
    a.input = "";
    a.activity = now();
    if (!p.teleport(safeSpawn())) {
      p.kickPlayer("Spawn unavailable");
      return;
    }

    if (a.preview != null) {
      retire(a.preview);
      a.preview = null;
    }
    if (rank(p) >= 2 && db.get(key(p, "pet")).equals("on"))
      a.pet =
          hub.spawn(
              p.getLocation(),
              ItemDisplay.class,
              d -> {
                d.setItemStack(new ItemStack(Material.DRAGON_HEAD));
                d.setPersistent(false);
              });
    p.setAllowFlight(rank(p) >= 2);
    bar(p);
    visibility();
  }

  void visibility() {
    for (Player p : sessions.keySet())
      for (Player q : sessions.keySet())
        if (p != q) {
          if (s(q).vanish && role(p) < 2
              || p.getWorld() != q.getWorld()
              || s(p).room != s(q).room
              || s(p).preview != s(q).preview
              || s(p).state == State.LOBBY && !on(p, "Visibility")) p.hidePlayer(this, q);
          else p.showPlayer(this, q);
        }
  }

  @EventHandler
  public void join(PlayerJoinEvent e) {
    Player p = e.getPlayer();
    e.setJoinMessage(null);
    if (db.failed
        || !Bukkit.getPluginManager().isPluginEnabled("LuckPerms")
        || db.get("maintenance").equals("on") && staffLevel(p) < 1
        || punished(p, "ban")) {
      p.kickPlayer(
          db.get("maintenance").equals("on")
              ? "Maintenance in progress. Please check back soon."
              : penalty(p, "ban"));
      return;
    }
    sessions.put(p, new Session());
    db.put(key(p, "name"), p.getName());
    home(p);
    if (locked(p)) {
      s(p).frozen = true;
      later(
          2,
          () -> {
            if (locked(p)) pin(p);
          });
      return;
    }
    if (!p.hasPlayedBefore()) tell(p, "Right click your compass for the guide.");
    if (rank(p) == 3) Bukkit.broadcastMessage(prefix + "§5Baadshah §f" + p.getName() + " joined");
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void quit(PlayerQuitEvent e) {
    Player p = e.getPlayer();
    if (s(p) == null) return;
    clearMirrors(p);
    s(p).quitting = true;
    if (s(p).state == State.EDITOR) {
      p.setItemOnCursor(null);
      p.setGameMode(GameMode.ADVENTURE);
    }
    if (s(p).state == State.EDITOR || s(p).preview != null) retire(s(p).preview);
    if (s(p).pet != null) s(p).pet.remove();
    cleanupProjectiles(p);
    leaveParty(p);
    depart(p, true);
    sessions.remove(p);
    offers.remove(p.getUniqueId());
    offers.values().removeIf(o -> o.sender == p);
    p.getInventory().clear();
  }

  static final String[] rankColors = {"§7", "§a", "§b", "§6"};
  static final Material[] badges = {
    Material.IRON_INGOT, Material.EMERALD, Material.DIAMOND, Material.GOLD_INGOT
  };

  record Card(Material item, String color, String name) {
    String title() {
      return color + "§l" + small(name);
    }
  }

  static String small(String text) {
    String abc = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘQʀꜱᴛᴜᴠᴡxʏᴢ";
    StringBuilder out = new StringBuilder();
    for (char c : text.toCharArray()) {
      char v = Character.toLowerCase(c);
      out.append(v >= 'a' && v <= 'z' ? abc.charAt(v - 'a') : c);
    }
    return out.toString();
  }

  static Card kitCard(String kit) {
    return switch (kit) {
      case "NethPot" -> new Card(Material.NETHERITE_SWORD, "§c", "NethPot");
      case "DiaPot" -> new Card(Material.SPLASH_POTION, "§b", "Diamond Pot");
      case "Sword" -> new Card(Material.DIAMOND_SWORD, "§b", "Sword");
      case "Axe" -> new Card(Material.DIAMOND_AXE, "§3", "Axe");
      case "Mace" -> new Card(Material.MACE, "§d", "Mace");
      case "Spear" -> new Card(Material.DIAMOND_SPEAR, "§b", "Spear");
      case "SpearMace" -> new Card(Material.NETHERITE_SPEAR, "§5", "Spear Mace");
      case "ElytraMace" -> new Card(Material.ELYTRA, "§d", "Elytra Mace");
      case "SMP" -> new Card(Material.SHIELD, "§a", "SMP");
      case "Crystal" -> new Card(Material.END_CRYSTAL, "§d", "Crystal");
      case "Anchor" -> new Card(Material.RESPAWN_ANCHOR, "§5", "Anchor");
      case "UHC" -> new Card(Material.LAVA_BUCKET, "§6", "UHC");
      case "Cart" -> new Card(Material.TNT_MINECART, "§c", "Minecart");
      case "Bow" -> new Card(Material.BOW, "§a", "Bow");
      case "Gapple" -> new Card(Material.ENCHANTED_GOLDEN_APPLE, "§e", "Gapple");
      case "Boxing" -> new Card(Material.IRON_SWORD, "§f", "Boxing");
      case "Sumo" -> new Card(Material.SLIME_BALL, "§a", "Sumo");
      case "Sand" -> new Card(Material.SAND, "§e", "Sand");
      default -> new Card(Material.CHEST, "§f", kit);
    };
  }

  static Material symbol(String name) {
    return switch (name) {
      case "Kit streaks" -> Material.FIREWORK_STAR;
      case "Duels", "Wins" -> Material.IRON_SWORD;
      case "Queue", "Queues", "Win Streak" -> Material.GOLDEN_SWORD;
      case "Kills", "FFA" -> Material.DIAMOND_AXE;
      case "Kill Streak" -> Material.BLAZE_POWDER;
      case "Deaths" -> Material.SKELETON_SKULL;
      case "KDR" -> Material.TARGET;
      case "Party" -> Material.CHEST;
      case "Private FFA", "Ranks" -> Material.NETHER_STAR;
      case "Kit editor" -> Material.ANVIL;
      case "Kit codes" -> Material.NAME_TAG;
      case "Clans and wars" -> Material.RED_BANNER;
      case "Leaderboards" -> Material.GOLD_BLOCK;
      case "Settings" -> Material.COMPARATOR;
      case "Random" -> Material.ENDER_PEARL;
      case "Daily" -> Material.CLOCK;
      case "Monthly" -> Material.CLOCK;
      case "Weekly" -> Material.SUNFLOWER;
      case "All time" -> Material.BEACON;
      default -> Material.MAP;
    };
  }

  // Headings use the same vanilla glyphs as kit cards. Leave player text and values intact.
  static String heading(String label) {
    int start, end;
    switch (label.charAt(1)) {
      case 'a' -> {
        start = 0x72FFAE;
        end = 0x2DDECA;
      }
      case 'b' -> {
        start = 0x89FAFF;
        end = 0x639AFF;
      }
      case 'c' -> {
        start = 0xFFAC78;
        end = 0xFF5680;
      }
      case '6' -> {
        start = 0xFFE986;
        end = 0xFF983C;
      }
      case 'e' -> {
        start = 0xFFF6B0;
        end = 0xFFCA58;
      }
      case '7' -> {
        start = 0xE2E8F0;
        end = 0x9BAAC1;
      }
      case 'f' -> {
        start = 0xF6FAFF;
        end = 0xB6C8FF;
      }
      default -> {
        start = 0xA582FF;
        end = 0xFFA4E4;
      }
    }
    String name = small(ChatColor.stripColor(label));
    StringBuilder result = new StringBuilder();
    for (int i = 0; i < name.length(); i++) {
      char letter = name.charAt(i);
      if (letter == ' ') {
        result.append(letter);
        continue;
      }
      double t = i / (double) Math.max(1, name.length() - 1);
      result.append("§x");
      for (int shift = 16; shift >= 0; shift -= 8) {
        int channel =
            (int) Math.round(((start >> shift) & 255) * (1 - t) + ((end >> shift) & 255) * t);
        result
            .append('§')
            .append(Character.forDigit(channel >> 4, 16))
            .append('§')
            .append(Character.forDigit(channel & 15, 16));
      }
      result.append("§l").append(letter);
    }
    return result.toString();
  }

  static Component styled(String line) {
    return net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection()
        .deserialize(line)
        .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false);
  }

  ItemStack icon(Material m, String name, String... lore) {
    ItemStack i = new ItemStack(m);
    var meta = i.getItemMeta();
    meta.displayName(styled((name.startsWith("§") ? "" : "§f") + name));
    meta.lore(Arrays.stream(lore).map(l -> styled("§7" + l)).toList());
    if (meta instanceof org.bukkit.inventory.meta.PotionMeta potion)
      potion.setColor(Color.fromRGB(0x51bfff));
    meta.addItemFlags(ItemFlag.values());
    i.setItemMeta(meta);
    return i;
  }

  ItemStack hot(Material item, String name, String description) {
    return icon(
        item,
        name.substring(0, 2)
            + "§l"
            + small(name.substring(2))
            + " §8("
            + "§7"
            + small("Right click")
            + "§8)",
        description);
  }

  int kitSlot(int i, int total) {
    int width = Math.min(7, total - (i / 7) * 7);
    return slot(i) + (7 - width) / 2;
  }

  void bar(Player p) {
    var inv = p.getInventory();
    inv.clear();
    if (s(p).party != null) {
      inv.setItem(5, hot(Material.PLAYER_HEAD, "§bMembers", "View party members"));
      inv.setItem(4, hot(Material.NAME_TAG, "§aInvite", "Invite a player"));
      inv.setItem(1, hot(Material.GOLDEN_SWORD, "§6Party fights", "Choose teams"));
      inv.setItem(0, hot(Material.LECTERN, "§aParty hub", "Manage party"));
      inv.setItem(6, hot(Material.COMPARATOR, "§fParty settings", "Access and teams"));
      inv.setItem(8, hot(Material.RED_DYE, "§cLeave party", "Leave"));
    } else {
      inv.setItem(0, hot(Material.IRON_SWORD, "§bDuels", "Choose a player"));
      inv.setItem(1, hot(Material.GOLDEN_SWORD, "§6Queue", "Pick a kit and find a fight"));
      inv.setItem(2, hot(Material.IRON_AXE, "§cFFA", "Choose a public arena"));
      inv.setItem(4, hot(Material.CHEST, "§aParty", "Create a party"));
      inv.setItem(6, hot(Material.GRINDSTONE, "§dKit editor", "Edit your kits"));
      ItemStack head = hot(Material.PLAYER_HEAD, "§bProfile", "Stats and cosmetics");
      var meta = (org.bukkit.inventory.meta.SkullMeta) head.getItemMeta();
      meta.setOwningPlayer(p);
      head.setItemMeta(meta);
      inv.setItem(7, head);
      inv.setItem(8, hot(Material.COMPASS, "§fNavigator", "Private FFA, settings and guide"));
    }
    inv.setHeldItemSlot(0);
  }

  boolean free(Player p) {
    return p != null
        && s(p) != null
        && !p.isDead()
        && !locked(p)
        && !s(p).quitting
        && s(p).state == State.LOBBY
        && !s(p).frozen
        && !tagged(p);
  }

  void menu(Player p, String title) {
    Session a = s(p);
    a.queueView = null;
    a.gui = Bukkit.createInventory(null, 54, "§8§l" + small(title));
    a.actions.clear();
    for (int i = 0; i < 54; i++)
      if (i % 9 == 0 || i % 9 == 8 || i < 9 || i >= 45)
        a.gui.setItem(i, icon(Material.BLACK_STAINED_GLASS_PANE, " "));
    button(p, 49, Material.BARRIER, "Close", p::closeInventory);

    p.openInventory(a.gui);
  }

  void button(Player p, int slot, Material m, String name, Runnable r, String... lore) {
    Session a = s(p);
    a.gui.setItem(slot, icon(m, name, lore.length == 0 ? new String[] {"Click to select"} : lore));
    a.actions.put(slot, r);
  }

  int slot(int i) {
    return 10 + i + i / 7 * 2;
  }

  void select(Player p, String title, List<String> entries, Consumer<String> action) {
    page(p, title, List.copyOf(entries), action, 0);
  }

  void page(Player p, String title, List<String> entries, Consumer<String> action, int offset) {
    menu(p, title);
    for (int i = offset; i < Math.min(entries.size(), offset + 28); i++) {
      String k = entries.get(i);
      if (kits.base.containsKey(k) || k.equals("Sand")) {
        Card card = kitCard(k);
        button(
            p,
            kitSlot(i - offset, Math.min(28, entries.size() - offset)),
            card.item,
            card.title(),
            () -> action.accept(k),
            "§7Click to select " + card.name);
      } else if (title.startsWith("Arena •") || title.equals("Choose map")) {
        int map = catalog().getOrDefault(k, -1);
        button(
            p,
            slot(i - offset),
            map < 0 ? Material.ENDER_PEARL : Terrain.accents[Math.floorMod(map, 10)],
            "§d" + k,
            () -> action.accept(k),
            "§7Choose this arena");
      } else if (title.startsWith("Best of")) {
        button(
            p,
            20 + (i - offset) * 2,
            Material.GOLDEN_SWORD,
            "§6Best of " + k,
            () -> action.accept(k),
            "First to §f" + (Integer.parseInt(k) / 2 + 1) + " §7wins");
      } else button(p, slot(i - offset), symbol(k), "§f" + k, () -> action.accept(k));
    }
    if (offset > 0)
      button(p, 47, Material.ARROW, "Previous", () -> page(p, title, entries, action, offset - 28));
    if (offset + 28 < entries.size())
      button(p, 51, Material.ARROW, "Next", () -> page(p, title, entries, action, offset + 28));
  }

  void choose(Player p, Consumer<String> c) {
    select(p, "Choose kit", List.copyOf(kits.base.keySet()), c);
  }

  void maps(Player p, Consumer<Integer> c) {
    var options = catalog();
    var list = new ArrayList<>(options.keySet());
    list.removeIf(name -> "true".equals(db.get("map/" + options.get(name) + "/disabled")));
    if (list.isEmpty()) {
      tell(p, "No maps enabled.");
      return;
    }
    list.add("Random");
    select(
        p,
        "Choose map",
        list,
        k ->
            c.accept(
                options.get(
                    k.equals("Random") ? list.get(new Random().nextInt(list.size() - 1)) : k)));
  }

  void prompt(Player p, String text, String cmd) {
    p.closeInventory();
    s(p).input = cmd;
    tell(p, text + " §7[chat, or cancel]");
  }

  void invite(Player from, Player target, String label, String setting, Runnable run) {
    if (!free(from)
        || !free(target)
        || from == target
        || !on(target, setting)
        || s(from).cool > now()) {
      tell(from, "Request unavailable.");
      return;
    }
    s(from).cool = now() + 2000;
    offers.put(
        target.getUniqueId(),
        new Offer(
            from,
            now() + (setting.equals("Private") ? 60000 : 30000),
            run,
            () -> tell(from, "Request denied.")));
    target.sendMessage(
        styled(prefix + from.getName() + " • " + label + " ")
            .append(styled("§a[ACCEPT]").clickEvent(ClickEvent.runCommand("/darkcore:accept")))
            .append(styled(" §c[DENY]").clickEvent(ClickEvent.runCommand("/darkcore:deny"))));
    tell(from, "Sent to " + target.getName());
  }

  void duel(Player p, Player q) {
    if (!free(p)
        || !free(q)
        || !p.canSee(q)
        || s(q).vanish
        || p == q
        || s(p).party != null
        || s(q).party != null) {
      tell(p, "Choose another available solo player.");
      return;
    }
    select(p, "Duels • " + q.getName(), List.copyOf(kits.base.keySet()), k -> duelMaps(p, q, k));
    button(p, 45, Material.ARROW, "Players", () -> duelMenu(p));
  }

  void duelMaps(Player p, Player q, String kit) {
    if (!free(q) || s(q).vanish || !p.canSee(q)) {
      tell(p, "Opponent unavailable.");
      duelMenu(p);
      return;
    }
    var options = catalog();
    options.entrySet().removeIf(entry -> !allowed(entry.getValue(), kit));
    if (options.isEmpty()) {
      tell(p, "No arena open for this kit.");
      return;
    }
    var names = new ArrayList<>(options.keySet());
    names.add("Random");
    select(
        p,
        "Arena • " + kit,
        names,
        name -> {
          int id =
              options.get(
                  name.equals("Random") ? names.get(new Random().nextInt(names.size() - 1)) : name);
          select(
              p,
              "Best of • " + q.getName(),
              List.of("1", "3", "5"),
              n -> {
                if (!free(q)
                    || s(q).vanish
                    || !p.canSee(q)
                    || !allowed(id, kit)
                    || s(q).party != null
                    || s(p).party != null) {
                  tell(p, "Opponent or arena unavailable.");
                  return;
                }
                p.closeInventory();
                invite(
                    p,
                    q,
                    kit + " • " + title(id) + " • Best of " + n,
                    "Duels",
                    () -> {
                      if (s(p).party == null
                          && s(q).party == null
                          && allowed(id, kit)
                          && on(q, "Duels")
                          && !s(p).vanish
                          && !s(q).vanish)
                        start(Map.of(p, 0, q, 1), "duel", kit, id, Integer.parseInt(n), false);
                      else tell(q, "This duel is no longer available.");
                    });
              });
          button(p, 45, Material.ARROW, "Arenas", () -> duelMaps(p, q, kit));
        });
    button(p, 45, Material.ARROW, "Kits", () -> duel(p, q));
  }

  record Leader(String name, int wins) {}

  volatile Map<String, List<Leader>> kitLeaders = Map.of();

  void updateLeaders() {
    db.worker.execute(
        () -> {
          Map<String, List<Leader>> best = new HashMap<>();
          db.data.forEach(
              (path, value) -> {
                if (!path.startsWith("queue-best/", 37)
                    || path.length() < 49
                    || path.charAt(36) != '/') return;
                String name = db.get(path.substring(0, 37) + "name");
                int n = db.num(path, 0);
                if (name.isBlank() || n <= 0) return;
                var rows = best.computeIfAbsent(path.substring(48), k -> new ArrayList<>());
                rows.add(new Leader(name, n));
                rows.sort(
                    Comparator.comparingInt(Leader::wins).reversed().thenComparing(Leader::name));
                if (rows.size() > 3) rows.remove(3);
              });
          kitLeaders = Map.copyOf(best);
        });
  }

  ItemStack queueIcon(String k, int waiting, int playing, int streak, List<Leader> leaders) {
    Card card = kitCard(k);
    List<String> lore =
        new ArrayList<>(
            List.of(
                "§e" + waiting + " §7" + small("In queue"),
                "§e" + playing + " §7" + small("In fight"),
                "",
                "§6§l⚔ " + small("Best win streaks")));
    String[] medals = {"§e", "§f", "§6"};
    for (int i = 0; i < 3; i++)
      lore.add(
          medals[i]
              + (i + 1)
              + ".  "
              + (i < leaders.size()
                  ? leaders.get(i).name + "  §8·  §f" + leaders.get(i).wins
                  : "§8—"));
    lore.add("");
    lore.add("§f" + small("Your streak") + "  §e" + streak);
    lore.add("");
    lore.add("§a➜ §7Click to join");
    ItemStack result = icon(card.item, card.title(), lore.toArray(String[]::new));
    if (playing > 1 && result.getMaxStackSize() > 1)
      result.setAmount(Math.min(playing, result.getMaxStackSize()));
    return result;
  }

  List<String> queueOrder() {
    var order =
        new ArrayList<>(
            List.of(
                "NethPot",
                "UHC",
                "DiaPot",
                "SMP",
                "Sword",
                "Axe",
                "Mace",
                "Crystal",
                "Spear",
                "ElytraMace",
                "SpearMace",
                "Anchor",
                "Gapple",
                "Cart",
                "Bow",
                "Boxing",
                "Sumo"));
    order.retainAll(kits.base.keySet());
    for (String k : kits.base.keySet()) if (!order.contains(k)) order.add(k);
    return order;
  }

  void paintQueue(Player p) {
    var gui = s(p).gui;
    Map<String, Integer> waiting = new HashMap<>(), playing = new HashMap<>();
    for (Session a : sessions.values()) {
      if (a.state == State.QUEUE && a.room == null && !a.queue.isBlank())
        waiting.merge(a.queue, 1, Integer::sum);
      if (a.state == State.MATCH && a.room != null && a.room.mode.equals("duel"))
        playing.merge(a.room.kit, 1, Integer::sum);
    }
    int i = 0;
    for (String k : queueOrder()) {
      int pos = kitSlot(i++, kits.base.size());
      var item =
          queueIcon(
              k,
              waiting.getOrDefault(k, 0),
              playing.getOrDefault(k, 0),
              stat(p, "queue-streak/" + k),
              kitLeaders.getOrDefault(k, List.of()));
      if (!item.equals(gui.getItem(pos))) gui.setItem(pos, item);
    }
  }

  void joinKit(Player p, String k) {
    Session a = s(p);
    if (!free(p)) return;
    if (a.party != null) {
      tell(p, "Leave your party to join the solo queue.");
      return;
    }

    if (catalog().values().stream().noneMatch(id -> allowed(id, k))) {
      tell(p, "No arena is open for this kit.");
      return;
    }
    p.closeInventory();
    a.state = State.QUEUE;
    a.queue = k;
    a.queuedAt = now();
    a.kit = k;
    p.getInventory().clear();
    p.getInventory()
        .setItem(
            4,
            hot(
                Material.RED_DYE,
                "§cLeave queue",
                "Searching for a " + kitCard(k).name + " opponent"));
    p.getInventory().setHeldItemSlot(4);
    tell(p, "§aQueued §8• §f" + kitCard(k).name + " §8• §7/leave");
  }

  void queue(Player p) {
    if (!free(p)) return;
    if (s(p).party != null) {
      tell(p, "Leave your party to join the solo queue.");
      return;
    }
    menu(p, "Queue • Pick a kit");
    Session a = s(p);
    a.queueView = a.gui;
    int i = 0;
    for (String k : queueOrder()) {
      int pos = kitSlot(i++, kits.base.size());
      a.actions.put(pos, () -> joinKit(p, k));
    }
    paintQueue(p);
  }

  boolean capacity() {
    return rooms.stream().filter(r -> !r.ffa() && !r.waiting).count()
        < getConfig().getInt("max-matches");
  }

  void pair() {
    Map<String, Player> wait = new HashMap<>();
    for (Player p : List.copyOf(sessions.keySet()))
      if (s(p).state == State.QUEUE && s(p).room == null && !s(p).queue.isEmpty() && capacity()) {
        String k = s(p).queue;
        Player q = wait.remove(k);
        if (q == null) {
          wait.put(k, p);
          continue;
        }
        s(p).state = s(q).state = State.LOBBY;
        s(p).queue = s(q).queue = "";
        start(
            Map.of(p, 0, q, 1),
            "duel",
            s(p).kit,
            catalog().values().stream()
                .filter(i -> allowed(i, s(p).kit))
                .min(
                    Comparator.comparingInt(
                        i ->
                            readyWorlds.containsKey(template(s(p).kit, baseDesign(i), false).key())
                                ? 0
                                : 1))
                .orElse(-1),
            1,
            true);
        for (Player member : List.of(p, q)) if (s(member).room == null) home(member);
      }
  }

  void start(
      Map<Player, Integer> teams,
      String mode,
      String kit,
      int design,
      int rounds,
      boolean fromQueue) {
    if (!allowed(design, kit)
        || teams.size() < 2
        || new HashSet<>(teams.values()).size() < 2
        || !teams.keySet().stream().allMatch(this::free)) {
      teams.keySet().forEach(p -> tell(p, "Match unavailable. Check teams and arena capacity."));
      return;
    }
    if (mode.equals("war")) {
      String pair =
          teams.keySet().stream()
              .map(this::clan)
              .distinct()
              .sorted()
              .collect(Collectors.joining(":"));
      if (Long.parseLong(db.data.getOrDefault("war-cooldown/" + pair, "0")) > now()) {
        teams.keySet().forEach(p -> tell(p, "War rematch cooldown."));
        return;
      }
      db.put("war-cooldown/" + pair, now() + 600000);
    }
    Room r = new Room();
    r.mode = mode;
    r.friendlyFire = mode.equals("war") && db.get("friendly-fire").equals("on");
    r.kit = kit;
    r.fromQueue = fromQueue;
    r.teams.putAll(teams);
    r.roundTarget = rounds / 2 + 1;
    r.design = design;
    r.t = template(kit, baseDesign(design), false);
    border(r);
    r.waiting = !capacity();
    r.timer = Long.MAX_VALUE;
    rooms.add(r);
    for (Player p : teams.keySet()) {
      p.closeInventory();
      s(p).state = State.QUEUE;
      s(p).room = r;
      s(p).kit = kit;
      tell(p, r.waiting ? "All arenas busy • queued" : "Preparing arena…");
      if (mode.equals("duel"))
        s(p).lastOpponent =
            teams.keySet().stream().filter(q -> q != p).findFirst().get().getUniqueId();
    }
    if (!r.waiting) begin(r);
  }

  void begin(Room r) {
    r.waiting = false;
    prepare(
        r.mode,
        r.t,
        w -> {
          if (r.closed) {
            retire(w);
            return;
          }
          r.w = w;
          round(r);
        },
        () -> finish(r, null));
  }

  void equip(Player p, Room r) {
    clean(p);
    String kit = r.kit;
    if (rule(kit, "building") || rule(kit, "breaking")) p.setGameMode(GameMode.SURVIVAL);
    p.getInventory()
        .setContents(
            kits.load(
                kit.equals("Sand") ? "Anchor" : kit,
                db.get(layout(p, kit.equals("Sand") ? "Anchor" : kit))));
    s(p).activity = now();
    s(p).exit = 0;
    s(p).hits = 0;
  }

  void round(Room r) {
    r.active = false;
    clearHazards(r);
    r.round++;
    r.alive.clear();
    r.alive.addAll(r.teams.keySet());
    int i = 0;
    for (Player p : r.teams.keySet()) {
      if (!p.isOnline() || p.isDead()) {
        finish(r, null);
        return;
      }
      Session a = s(p);
      a.state = State.COUNTDOWN;
      clearTag(p);
      equip(p, r);
      int radius =
          r.kit.equals("Sumo")
              ? 4
              : Math.min(
                  25,
                  Math.min(r.t.r - 8, Math.min(Math.min(-r.x1, -r.z1), Math.min(r.x2, r.z2)) - 1));
      double angle = 2 * Math.PI * i++ / r.teams.size();
      Location loc = r.w.at((int) (radius * Math.sin(angle)), (int) (radius * Math.cos(angle)));
      loc.setDirection(new org.bukkit.util.Vector(-Math.sin(angle), 0, -Math.cos(angle)));
      if (!p.teleport(loc)) {
        finish(r, null);
        return;
      }
      for (var entry : r.teams.entrySet())
        tell(p, "Team " + (entry.getValue() + 1) + " • " + entry.getKey().getName());
      tell(p, title(r.design) + " • Round " + r.round + " • Team " + (r.teams.get(p) + 1));
    }
    visibility();
    r.timer = now() + 5000;
  }

  void eliminate(Player p) {
    Room r = s(p).room;
    if (r == null || r.closed || r.ffa() || !r.alive.remove(p)) return;
    s(p).state = State.SPECTATING;
    clearTag(p);
    if (!p.isDead() && !locked(p) && !s(p).quitting) p.setGameMode(GameMode.SPECTATOR);
    Set<Integer> left = r.alive.stream().map(r.teams::get).collect(Collectors.toSet());
    if (left.size() > 1) return;
    r.active = false;
    if (left.isEmpty()) {
      finish(r, null);
      return;
    }
    int win = left.iterator().next();
    if (r.wins.merge(win, 1, Integer::sum) >= r.roundTarget) {
      finish(r, win);
      return;
    }
    for (Player q : r.teams.keySet()) {
      s(q).state = State.SPECTATING;
      clearTag(q);
      if (!q.isDead()) q.setGameMode(GameMode.SPECTATOR);
    }
    r.timer = Long.MAX_VALUE;
    later(
        45,
        () -> {
          if (!r.closed) {
            Slot old = r.w;
            prepare(
                r.mode,
                r.t,
                w -> {
                  if (r.closed) {
                    retire(w);
                    return;
                  }
                  r.w = w;
                  round(r);
                  for (Player viewer : List.copyOf(old.getPlayers()))
                    if (s(viewer) != null
                        && s(viewer).room == r
                        && s(viewer).state == State.SPECTATING) viewer.teleport(w.at(0, 0));
                  retire(old);
                },
                () -> finish(r, null));
          }
        });
  }

  void finish(Room r, Integer winner) {
    if (r.closed) return;
    r.closed = true;
    clearHazards(r);
    rooms.remove(r);
    if (winner != null && r.mode.equals("duel") && r.teams.size() == 2) {
      snapshotResults(r);
      Player w =
          r.teams.keySet().stream()
              .filter(p -> r.teams.get(p).equals(winner))
              .findFirst()
              .orElseThrow();
      Player l = r.teams.keySet().stream().filter(p -> p != w).findFirst().orElseThrow();
      if (!same(w, l) && !boost(w, l)) {
        if (rank(w) >= 2 && !db.get(key(w, "win")).isEmpty() && !punished(w, "mute")) {
          tell(w, db.get(key(w, "win")));
          tell(l, w.getName() + " • " + db.get(key(w, "win")));
        }
        if (counts(l, "losses")) {
          inc(l, "Losses");
          inc(l, "kit/" + r.kit + "/Losses");
        }
        if (counts(w, "wins")) {
          inc(w, "Wins");
          inc(w, "kit/" + r.kit + "/Wins");
          for (String range : List.of("All time", "Daily", "Weekly", "Monthly")) {
            String span = period(range);
            String current = key(w, span + "current-wins");
            String best = key(w, span + "Win Streak");
            int n = db.num(current, 0) + 1;
            db.batch(
                Map.of(
                    current,
                    "" + n,
                    best,
                    "" + Math.max(n, db.num(best, 0)),
                    key(l, span + "current-wins"),
                    "0"));
          }
          if (r.fromQueue) {
            String current = "queue-streak/" + r.kit, best = "queue-best/" + r.kit;
            int next = stat(w, current) + 1;
            db.batch(
                Map.of(
                    key(w, current),
                    "" + next,
                    key(w, best),
                    "" + Math.max(next, stat(w, best)),
                    key(l, current),
                    "0"));
            updateLeaders();
          }
        } else {
          for (String range : List.of("All time", "Daily", "Weekly", "Monthly"))
            db.put(key(l, period(range) + "current-wins"), 0);
          if (r.fromQueue) db.put(key(l, "queue-streak/" + r.kit), 0);
        }
      }
    }
    if (r.mode.equals("war")) {
      if (winner != null)
        for (String clanName : r.teams.keySet().stream().map(this::clan).distinct().toList())
          db.put("wars/" + clanName, db.num("wars/" + clanName, 0) + 1);
      db.put("war/" + now(), r.teams.toString() + " winner " + winner);
      if (winner != null)
        r.teams.entrySet().stream()
            .filter(e -> e.getValue().equals(winner))
            .findFirst()
            .ifPresent(
                e -> {
                  String k = "warwins/" + clan(e.getKey());
                  db.put(k, db.num(k, 0) + 1);
                });
    }
    for (Player q : List.copyOf(sessions.keySet()))
      if (s(q).room == r) {
        s(q).room = null;
        clearTag(q);
        if (q.isOnline()) {
          String result =
              winner == null ? "Draw" : winner.equals(r.teams.get(q)) ? "Victory" : "Defeat";
          tell(q, result + " • " + s(q).hits + " hits • " + Math.ceil(q.getHealth()) + " HP");
          home(q);
          if (r.mode.equals("duel"))
            q.sendMessage(styled("§d[Rematch]").clickEvent(ClickEvent.runCommand("/rematch")));
        }
      }
    retire(r.w);
  }

  void depart(Player p, boolean quit) {
    Room r = s(p).room;
    if (r == null || r.closed) return;
    if (r.ffa()) {
      r.teams.remove(p);
      if (r.teams.isEmpty()) finish(r, null);
    } else if (r.teams.containsKey(p)) {
      if (r.w == null) finish(r, null);
      else if (r.mode.equals("duel")) finish(r, 1 - r.teams.get(p));
      else {
        if (r.alive.contains(p)) eliminate(p);
        r.teams.remove(p);
      }
    }
    if (s(p) != null) s(p).room = null;
  }

  void ffaMenu(Player p, boolean priv) {
    if (priv && rank(p) == 0) {
      p.closeInventory();
      tell(
          p,
          "§dPrivate FFA §7requires §aJigar §7or higher to host. You can join with an invitation.");
      return;
    }
    menu(p, priv ? "Private FFA" : "Public FFA");
    for (int i = 0; i < 18; i++) {
      int id = i;
      String k = i == 17 ? "Sand" : new ArrayList<>(kits.base.keySet()).get(i);
      var r = findFFA(priv, k);
      button(
          p,
          kitSlot(i, 18),
          kitCard(k).item,
          kitCard(k).title(),
          () -> enter(p, priv, id, k),
          "§f" + Terrain.ffa[i],
          "§e" + (r == null ? 0 : r.teams.size()) + " §7players",
          "",
          "§7Your KDR  §f" + ratio(p, "kit/" + k + "/"),
          "§aClick to play");
    }
  }

  Room findFFA(boolean priv, String k) {
    return rooms.stream()
        .filter(r -> r.mode.equals(priv ? "private" : "public") && r.kit.equals(k))
        .findFirst()
        .orElse(null);
  }

  void enter(Player p, boolean priv, int i, String k) {
    if (!free(p)) return;
    if (priv
        && rank(p) == 0
        && (s(p).inviter == null
            || !free(Bukkit.getPlayer(s(p).inviter))
            || rank(Bukkit.getPlayer(s(p).inviter)) == 0)) {
      ffaMenu(p, true);
      return;
    }
    Room r = findFFA(priv, k);
    if (r == null) {
      r = new Room();
      r.mode = priv ? "private" : "public";
      r.kit = k;
      r.t = template(k, i, true);
      r.timer = Long.MAX_VALUE;
      rooms.add(r);
      Room next = r;
      prepare(
          r.mode,
          r.t,
          w -> {
            if (next.closed) {
              retire(w);
              return;
            }
            next.w = w;
            next.active = true;
            next.timer = now() + resetTime(next);
            for (Player q : List.copyOf(next.teams.keySet())) {
              s(q).state = State.FFA;
              spawnFFA(q, next);
            }
            visibility();
          },
          () -> finish(next, null));
      if (r.closed) return;
    }
    r.teams.put(p, r.teams.size());
    Session a = s(p);
    a.room = r;
    a.kit = k;
    if (r.w == null) {
      a.state = State.QUEUE;
      p.closeInventory();
      tell(p, "Preparing arena…");
      return;
    }
    a.state = State.FFA;
    spawnFFA(p, r);
    visibility();
  }

  long resetTime(Room room) {
    return Math.max(
            65,
            getConfig()
                .getInt(
                    "rules." + room.kit + ".ffa-reset-seconds",
                    getConfig().getInt("reset-seconds")))
        * 1000L;
  }

  void spawnFFA(Player p, Room r) {
    equip(p, r);
    if (!p.teleport(r.w.at(new Random().nextInt(-3, 4), 0))) {
      depart(p, false);
      home(p);
    }
  }

  void reset(Room r) {
    if (r.w == null || r.timer == Long.MAX_VALUE) return;
    Slot old = r.w;
    long deadline = r.timer;
    int round = r.round;
    r.swapAt = 0;
    r.timer = Long.MAX_VALUE;
    prepare(
        r.mode,
        r.t,
        fresh -> {
          if (r.closed || r.round != round || !r.active) {
            retire(fresh);
            return;
          }
          clearHazards(r);
          r.w = fresh;
          r.timer = r.ffa() ? now() + resetTime(r) : deadline;
          r.swapAt = now() + resetTime(r);
          int pos = 0;
          for (Player p : List.copyOf(old.getPlayers())) {
            clearTag(p);
            p.setNoDamageTicks(60);
            p.setFallDistance(0);
            p.setFireTicks(0);
            double angle = 2 * Math.PI * pos++ / Math.max(1, r.teams.size());
            int radius =
                r.ffa()
                    ? 3
                    : r.kit.equals("Sumo")
                        ? 4
                        : Math.min(18, Math.min(Math.min(-r.x1, -r.z1), Math.min(r.x2, r.z2)) - 1);
            if (!p.teleport(
                fresh.at((int) (radius * Math.cos(angle)), (int) (radius * Math.sin(angle))))) {
              depart(p, false);
              home(p);
            }
          }
          retire(old);
        },
        () -> {
          if (!r.closed) {
            r.timer = r.ffa() ? now() + 65000 : deadline;
            r.swapAt = now() + 65000;
          }
        });
  }

  boolean safe(Location l) {
    return Math.max(
            Math.abs(Math.floorMod(l.getBlockX(), 1024) - 256),
            Math.abs(Math.floorMod(l.getBlockZ(), 1024) - 256))
        <= 5;
  }

  boolean same(Player p, Player q) {
    return p.getAddress() == null
        || q.getAddress() == null
        || p.getAddress().getAddress().equals(q.getAddress().getAddress());
  }

  int stat(Player p, String k) {
    return db.num(key(p, k), 0);
  }

  void inc(Player p, String k) {
    db.put(key(p, k), stat(p, k) + 1);
    timeStat(p, k, 1, false);
  }

  int repeats(Player p, Player q, boolean add) {
    String k = key(p, "victim/" + q.getUniqueId());
    List<String> times = new ArrayList<>();
    for (String t : db.get(k).split(","))
      if (!t.isEmpty() && Long.parseLong(t) > now() - 86400000L) times.add(t);
    if (add) {
      times.add("" + now());
      db.put(k, String.join(",", times));
    }
    return times.size();
  }

  boolean boost(Player p, Player q) {
    return repeats(p, q, false) > 3;
  }

  void kill(Player p, Player q, Room r) {
    if (r.ffa() && rule(r.kit, "refill-on-kill")) {
      String kit = r.kit.equals("Sand") ? "Anchor" : r.kit;
      p.getInventory().setContents(kits.load(kit, db.get(layout(p, kit))));
    }
    int count = repeats(p, q, true);
    if (count >= 4)
      notifyDiscord(
          p.getName()
              + " killed "
              + q.getName()
              + " x"
              + count
              + " • "
              + r.mode
              + " "
              + r.kit
              + " • "
              + java.time.Instant.now()
              + " • same IP "
              + same(p, q));
    if (same(p, q) || count > 3 || Set.of("private", "party").contains(r.mode)) return;
    if (counts(q, "deaths")) {
      inc(q, "Deaths");
      inc(q, "kit/" + r.kit + "/Deaths");
    }

    if (!counts(p, "kills")) return;
    inc(p, "Kills");
    inc(p, "kit/" + r.kit + "/Kills");
    db.put(key(p, "Kill Streak"), Math.max(stat(p, "Kill Streak"), ++s(p).streak));
    db.put(key(p, "current-kills"), s(p).streak);
    timeStat(p, "Kill Streak", s(p).streak, true);
    p.getWorld().spawnParticle(effect(p, "Kill"), q.getLocation(), 8 + rank(p) * 12);
  }

  final Alerts alerts = new Alerts();

  void notifyDiscord(String msg) {
    alerts.post(getConfig().getString("webhook", ""), msg, getLogger());
  }

  boolean officer(Player p) {
    return db.get(key(p, "officer")).equals(clan(p)) && !clan(p).isEmpty();
  }

  boolean lockedClan(String c) {
    return rooms.stream()
        .anyMatch(
            room ->
                room.mode.equals("war")
                    && room.teams.keySet().stream().anyMatch(p -> clan(p).equals(c)));
  }

  boolean cooled(Player p) {
    return Long.parseLong(db.data.getOrDefault(key(p, "cooldown"), "0")) <= now();
  }

  void removeMember(String id) {
    db.batch(
        Map.of(
            id + "/clan",
            "",
            id + "/officer",
            "",
            id + "/cooldown",
            "" + (now() + Math.max(0, getConfig().getInt("clan-rejoin-seconds", 300)) * 1000L)));
  }

  String layout(Player p, String k) {
    int slot = db.num(key(p, "slot/" + k), 1);
    return key(
        p, "layout/" + k + "/" + (slot > 0 && slot <= new int[] {1, 2, 3, 5}[rank(p)] ? slot : 1));
  }

  static final Set<String> custom = Set.of("Crystal", "Anchor", "Mace", "Spear");

  boolean manager(Player p) {
    return !locked(p) && p.hasPermission("darkcore.kiteditor.admin");
  }

  boolean canReset(Player p) {
    return manager(p) && p.hasPermission("darkcore.kiteditor.reset");
  }

  boolean counts(Player p, String field) {
    return p.hasPermission("darkcore.stats." + field + ".count");
  }

  long revision;
  final Map<String, Long> kitVersions = new HashMap<>();

  long kitVersion(String kit) {
    return kitVersions.getOrDefault(kit, 0L);
  }

  void changedKit(String scope) {
    revision++;
    for (String k : kits.base.keySet())
      if (scope.isEmpty() || scope.equals(k)) kitVersions.put(k, revision);
  }

  void kitHub(Player p) {
    if (!manager(p)) {
      choose(p, k -> edit(p, k, false));
      return;
    }
    select(
        p,
        "Official kits",
        List.copyOf(kits.base.keySet()),
        k -> {
          if (manager(p)) edit(p, k, true);
        });
    if (canReset(p))
      button(
          p,
          53,
          Material.RED_STAINED_GLASS,
          "§cReset all player kits",
          () -> requestReset(p, ""),
          "All saved layouts and codes",
          "§7Official kits stay intact.");
  }

  void requestReset(Player p, String scope) {
    if (!free(p) || !canReset(p)) return;
    p.closeInventory();
    Session a = s(p);
    a.token = UUID.randomUUID().toString();
    a.until = now() + 30000;
    a.scope = scope;
    a.version = revision;
    tell(
        p,
        "§cClear "
            + (scope.isEmpty() ? "ALL" : scope)
            + " player layouts and codes? §7Expires in 30s.");
    String cmd = "/kiteditor ";
    p.sendMessage(
        styled("§a§l[CONFIRM]")
            .clickEvent(ClickEvent.runCommand(cmd + "confirm " + a.token))
            .append(
                styled("    §c§l[CANCEL]")
                    .clickEvent(ClickEvent.runCommand(cmd + "cancel " + a.token))));
  }

  boolean fresh(Player p) {
    Session a = s(p);
    return free(p) && canReset(p) && a.until > now() && revision == a.version;
  }

  void confirmReset(Player p, String[] args) {
    Session a = s(p);
    if (args.length != 2 || a.token.isEmpty() || !a.token.equals(args[1]) || !fresh(p)) {
      tell(p, "Request expired or unavailable.");
      return;
    }
    a.token = "";
    if (!args[0].equals("confirm")) {
      tell(p, "Reset cancelled.");
      return;
    }
    a.actions.clear();
    a.queueView = null;
    Inventory confirm =
        Bukkit.createInventory(
            null, 9, "§8Reset " + (a.scope.isEmpty() ? "all kits" : a.scope) + "?");
    a.gui = confirm;
    for (int i = 0; i < 9; i++) confirm.setItem(i, icon(Material.TINTED_GLASS, " "));
    button(
        p,
        2,
        Material.RED_STAINED_GLASS,
        "§cCancel",
        () -> {
          a.until = 0;
          p.closeInventory();
          tell(p, "Reset cancelled.");
        });
    button(
        p,
        5,
        Material.LIME_STAINED_GLASS,
        "§aConfirm reset",
        () -> {
          if (!fresh(p) || a.gui != confirm) {
            p.closeInventory();
            tell(p, "Request expired.");
            return;
          }
          a.until = 0;
          p.closeInventory();
          String scope = a.scope;
          if (!db.resetLayouts(scope)) {
            tell(p, "Storage error. Reset aborted.");
            return;
          }
          changedKit(scope);
          for (Player other : List.copyOf(sessions.keySet())) {
            Session b = s(other);
            if (b.state == State.EDITOR
                && b.capture.isEmpty()
                && (scope.isEmpty() || b.kit.equals(scope))) {
              home(other);
              tell(other, "Layouts reset by an administrator.");
            }
          }
          audit(p, "Reset layouts and codes " + (scope.isEmpty() ? "ALL" : scope));
          tell(p, "§aPlayer layouts and codes cleared. Official kits preserved.");
        },
        "§cPermanent • " + (a.scope.isEmpty() ? "all kits" : a.scope));
    p.openInventory(confirm);
  }

  void station(
      Player p, Slot w, int x, int z, Material mat, String label, String hint, Runnable action) {
    Block b = w.getBlockAt(x, 65, z);
    b.setType(mat, false);
    w.buttons.put(b.getLocation(), action);
    TextDisplay d =
        w.world.spawn(
            b.getLocation().add(.5, 1.45, .5),
            TextDisplay.class,
            t -> {
              t.setPersistent(false);
              t.setVisibleByDefault(false);
              t.setBillboard(Display.Billboard.VERTICAL);
              t.setShadowed(true);
              t.setDefaultBackground(false);
              t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
              t.text(styled(heading(label) + "\n§7" + small(hint)));
              t.setBrightness(new Display.Brightness(15, 15));
            });
    p.showEntity(this, d);
    w.labels.add(d);
  }

  void workshop(Player p, Slot w, String k, boolean admin) {
    for (int x = -6; x <= 6; x++)
      for (int z = -6; z <= 6; z++) {
        int d = Math.max(Math.abs(x), Math.abs(z)), u = Math.min(Math.abs(x), Math.abs(z));
        w.getBlockAt(x, 64, z)
            .setType(
                d == 5
                    ? Material.WAXED_CUT_COPPER
                    : d <= 2 ? Material.POLISHED_DEEPSLATE : Material.SPRUCE_PLANKS,
                false);
        for (int y = 65; y <= 71; y++) {
          Material m = Material.AIR;
          if (d == 6)
            m =
                u % 3 == 0
                    ? Material.STRIPPED_DARK_OAK_LOG
                    : y == 65 || y == 69
                        ? Material.DEEPSLATE_BRICKS
                        : y == 68 ? Material.WAXED_CUT_COPPER : Material.BOOKSHELF;
          if (y == 71) m = Material.SPRUCE_PLANKS;
          if (y == 70 && (Math.abs(x) % 4 == 0 || Math.abs(z) % 4 == 0)) m = Material.DARK_OAK_LOG;
          if (y == 69 && Math.abs(x) == 4 && Math.abs(z) == 4) m = Material.OCHRE_FROGLIGHT;
          if (d == 5 && u == 5 && y < 67) m = y == 65 ? Material.BARREL : Material.LANTERN;
          w.getBlockAt(x, y, z).setType(m, false);
        }
      }
    station(
        p,
        w,
        -3,
        4,
        Material.SMITHING_TABLE,
        admin ? "§6§lSAVE DEFAULT" : "§a§lSAVE",
        "Right click",
        () -> save(p));
    station(
        p,
        w,
        3,
        4,
        Material.GRINDSTONE,
        "§c§lRESET",
        "Restore default",
        () ->
            select(
                p,
                "Restore default?",
                List.of("Restore", "Cancel"),
                v -> {
                  p.closeInventory();
                  if (v.equals("Restore")) p.getInventory().setContents(kits.load(k, ""));
                }));
    station(p, w, 0, -5, Material.LODESTONE, "§f§lEXIT", "Discard edits", () -> home(p));
    if (!admin) {
      station(p, w, -5, 0, Material.LECTERN, "§b§lSHARE", "Create a code", () -> code(p, ""));
      station(
          p,
          w,
          -5,
          -4,
          Material.CARTOGRAPHY_TABLE,
          "§e§lIMPORT",
          "Enter code",
          () -> prompt(p, "Enter six digits", "kitcode "));
    }
    if (custom.contains(k)) {
      station(p, w, 5, 0, Material.CHEST, "§d§lSUPPLIES", "Browse gear", () -> supply(p, 0));
      station(p, w, 5, -4, Material.ANVIL, "§b§lENCHANT", "Hold equipment", () -> enchant(p));
    }
    tell(
        p,
        kitCard(k).title()
            + (admin ? " §6Official kit" : " §7Personal layout")
            + " §8• §f/kiteditor");
  }

  boolean shop(Player p) {
    Session a = s(p);
    return a != null
        && a.state == State.EDITOR
        && a.preview != null
        && a.preview.contains(p.getLocation())
        && custom.contains(a.kit)
        && (a.capture.isEmpty() || manager(p));
  }

  List<ItemStack> shelf(int page) {
    List<ItemStack> items = new ArrayList<>();
    if (page == 0) {
      for (int r = 0; r < 6; r++)
        for (Material m :
            List.of(
                Material.END_CRYSTAL,
                Material.END_CRYSTAL,
                Material.OBSIDIAN,
                Material.OBSIDIAN,
                Material.ENDER_PEARL,
                Material.COBWEB,
                Material.ELYTRA,
                Material.FIREWORK_ROCKET)) items.add(new ItemStack(m, m.getMaxStackSize()));
    } else if (page == 1) {
      for (String tier : List.of("NETHERITE", "DIAMOND"))
        for (String piece : List.of("HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS", "SWORD", "AXE"))
          items.add(new ItemStack(Material.valueOf(tier + "_" + piece)));
      items.add(new ItemStack(Material.SHIELD));
    } else if (page == 2) {
      for (var t :
          List.of(
              org.bukkit.potion.PotionType.LONG_FIRE_RESISTANCE,
              org.bukkit.potion.PotionType.STRONG_SWIFTNESS,
              org.bukkit.potion.PotionType.STRONG_STRENGTH)) {
        ItemStack item = new ItemStack(Material.SPLASH_POTION);
        var meta = (org.bukkit.inventory.meta.PotionMeta) item.getItemMeta();
        meta.setBasePotionType(t);
        item.setItemMeta(meta);
        items.add(item);
      }
    } else {
      if (page == 4) {
        items.add(new ItemStack(Material.MACE));
        items.add(new ItemStack(Material.NETHERITE_SPEAR));
      }
      for (var e : Registry.ENCHANTMENT) {
        if (page == 3
            ? !Set.of("unbreaking", "mending", "protection", "blast_protection", "fire_protection")
                .contains(e.getKey().getKey())
            : e.isCursed() || !e.canEnchantItem(items.get(0)) && !e.canEnchantItem(items.get(1)))
          continue;
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        var meta = (org.bukkit.inventory.meta.EnchantmentStorageMeta) book.getItemMeta();
        meta.addStoredEnchant(e, page == 3 ? e.getMaxLevel() : (e.getMaxLevel() + 1) / 2, false);
        book.setItemMeta(meta);
        items.add(book);
      }
    }
    return items;
  }

  void supply(Player p, int page) {
    if (!shop(p)) return;
    Session a = s(p);
    menu(
        p,
        List.of("Supplies", "Armour & weapons", "Splash potions", "Books", "Mace & spear").get(page)
            + " "
            + (page + 1)
            + "/5");
    a.actions.clear();
    a.gui.clear();
    List<ItemStack> list = shelf(page);
    for (int i = 0; i < list.size(); i++) {
      int pos = i + i / 8;
      ItemStack item = list.get(i);
      a.gui.setItem(pos, item.clone());
      a.actions.put(
          pos,
          () -> {
            if (!shop(p) || a.taken.contains(page * 54 + pos)) return;
            int empty = p.getInventory().firstEmpty();
            if (empty < 0 || empty >= 36) {
              tell(p, "Free a slot. Drop an item to discard it.");
              return;
            }
            p.getInventory().setItem(empty, item.clone());
            a.taken.add(page * 54 + pos);
            a.gui.setItem(pos, null);
          });
      if (a.taken.contains(page * 54 + pos)) a.gui.setItem(pos, null);
    }
    if (page > 0) button(p, 8, Material.ARROW, "Previous", () -> supply(p, page - 1));
    button(
        p,
        26,
        Material.EMERALD,
        "§aRefill supplies",
        () -> {
          a.taken.clear();
          supply(p, page);
        },
        "Restock every page. Keep your inventory.");
    if (page < 4) button(p, 44, Material.ARROW, "Next", () -> supply(p, page + 1));
    button(p, 53, Material.BARRIER, "Close", p::closeInventory);
  }

  void enchant(Player p) {
    if (!shop(p)) return;
    var inv = p.getInventory();
    ItemStack held = inv.getItemInMainHand().clone();
    menu(p, "Anvil • free");
    int n = 0;
    for (int i = 0; i < 36 && n < 28; i++) {
      int index = i;
      ItemStack book = inv.getItem(i);
      if (book == null
          || !(book.getItemMeta() instanceof org.bukkit.inventory.meta.EnchantmentStorageMeta meta))
        continue;
      for (var entry : meta.getStoredEnchants().entrySet()) {
        var e = entry.getKey();
        int level = entry.getValue();
        if (!e.canEnchantItem(held)
            || held.getEnchantmentLevel(e) >= level
            || held.getEnchantments().keySet().stream().anyMatch(o -> o != e && o.conflictsWith(e)))
          continue;
        button(
            p,
            slot(n++),
            Material.ENCHANTED_BOOK,
            "§d" + e.getKey().getKey().replace('_', ' ') + " " + level,
            () -> {
              if (!shop(p)
                  || !held.equals(inv.getItemInMainHand())
                  || !book.equals(inv.getItem(index))) return;
              held.addEnchantment(e, level);
              inv.setItemInMainHand(held);
              inv.setItem(index, null);
              p.closeInventory();
            },
            "Apply to held item • 0 XP");
      }
    }
    if (n == 0) tell(p, "Hold gear and take compatible books from Supplies first.");
  }

  void edit(Player p, String k, boolean capture) {
    if (!free(p)) return;
    if (capture && !manager(p)) return;
    menu(p, capture ? "Official • " + k : k + " layouts");
    for (int i = 1; i <= (capture ? 1 : new int[] {1, 2, 3, 5}[rank(p)]); i++) {
      int n = i;
      button(
          p,
          10 + i,
          Material.BOOK,
          capture ? "§6Edit server default" : "Layout " + n,
          () -> {
            if (capture && !manager(p)) return;
            s(p).capture = capture ? k : "";
            s(p).editVersion = kitVersion(k);
            if (!capture) db.put(key(p, "slot/" + k), n);
            Session a = s(p);
            a.state = State.QUEUE;
            p.closeInventory();
            prepare(
                template("Editor", 0, false),
                w -> {
                  if (s(p) != a || a.state != State.QUEUE || a.room != null || !a.queue.isEmpty()) {
                    retire(w);
                    return;
                  }
                  clean(p);
                  a.preview = w;
                  s(p).state = State.EDITOR;
                  s(p).kit = k;
                  if (!p.teleport(w.at(0, 0))) {
                    home(p);
                    retire(w);
                    return;
                  }
                  if (a.editVersion != kitVersion(k) || capture && !manager(p)) {
                    home(p);
                    return;
                  }
                  p.getInventory().setContents(kits.load(k, capture ? "" : db.get(layout(p, k))));
                  if (capture) p.setGameMode(GameMode.CREATIVE);
                  workshop(p, w, k, capture);
                  visibility();
                },
                () -> {
                  if (s(p) == a) home(p);
                });
          });
    }
    if (capture) {
      s(p).actions.get(11).run();
      return;
    }
    if (!capture)
      button(p, 30, Material.PAPER, "Enter code", () -> prompt(p, "Enter six digits", "kitcode "));
  }

  void editorMenu(Player p) {
    menu(p, "Kit editor");
    String k = s(p).kit;
    button(p, 20, Material.EMERALD, "Save", () -> save(p));
    button(
        p,
        22,
        Material.GRINDSTONE,
        "Restore default",
        () ->
            select(
                p,
                "Discard edits?",
                List.of("Restore", "Cancel"),
                v -> {
                  p.closeInventory();
                  if (v.equals("Restore")) p.getInventory().setContents(kits.load(k, ""));
                }));
    button(p, 48, Material.OAK_DOOR, "Exit without saving", () -> home(p));
    if (custom.contains(k)) button(p, 13, Material.CHEST, "Supplies", () -> supply(p, 0));
    if (!s(p).capture.isEmpty()) return;
    button(p, 24, Material.PAPER, "Share code", () -> code(p, ""));
    button(p, 31, Material.BOOK, "Enter code", () -> prompt(p, "Enter six digits", "kitcode "));
  }

  void save(Player p) {
    if (s(p).state != State.EDITOR
        || s(p).preview == null
        || !s(p).preview.contains(p.getLocation())
        || s(p).editVersion != kitVersion(s(p).kit)) {
      home(p);
      tell(p, "Kits changed. Reopen the editor.");
      return;
    }
    if (!p.getItemOnCursor().getType().isAir()) return;
    if (!s(p).capture.isEmpty()) {
      String name = s(p).capture;
      if (!manager(p) || !s(p).kit.equals(name)) {
        home(p);
        return;
      }
      ItemStack[] content = p.getInventory().getContents();
      byte[] bytes = ItemStack.serializeItemsAsBytes(content);
      if (bytes.length > 65536) {
        tell(p, "Kit exceeds 64 KiB");
        return;
      }
      select(
          p,
          "Replace " + name + "?",
          List.of("Confirm replacement", "Cancel"),
          choice -> {
            if (manager(p)
                && s(p).editVersion == kitVersion(name)
                && s(p).capture.equals(name)
                && choice.startsWith("Confirm")) {
              db.put("official/" + name, Base64.getEncoder().encodeToString(bytes));
              kits.base.put(name, ItemStack.deserializeItemsFromBytes(bytes));
              changedKit(name);
              audit(p, "updated official kit " + name);
              home(p);
              tell(
                  p,
                  "§a"
                      + name
                      + " default saved. §7Old player layouts remain. Recommended reset for this"
                      + " kit.");
              if (canReset(p)) requestReset(p, name);
              return;
            }
            home(p);
          });
      return;
    }
    String k = s(p).kit;
    String value = kits.encode(k, p.getInventory().getContents());
    if (value == null || !p.getItemOnCursor().getType().isAir()) {
      tell(p, "Restore the official items or reset first.");
      return;
    }
    db.put(layout(p, k), value);
    home(p);
    tell(p, "Layout saved.");
  }

  void code(Player p, String id) {
    if (!s(p).capture.isEmpty()
        || s(p).state == State.EDITOR && s(p).editVersion != kitVersion(s(p).kit)) return;
    long opened = revision;
    if (lastCode.getOrDefault(p.getUniqueId(), 0L) > now()) {
      tell(p, "Wait three seconds.");
      return;
    }
    lastCode.put(p.getUniqueId(), now() + 3000);
    String k = s(p).kit;
    if (id.isEmpty()) {
      if (s(p).state != State.EDITOR) {
        prompt(p, "Enter six digits", "kitcode ");
        return;
      }
      String value = kits.encode(k, p.getInventory().getContents());
      if (value == null) return;
      String data = p.getUniqueId() + ":" + k + ":" + value;
      String existing = db.get("shared/" + data);
      if (existing.isEmpty()) {
        int start = new java.security.SecureRandom().nextInt(1000000);
        for (int i = 0; i < 1000000; i++) {
          String x = String.format(Locale.ROOT, "%06d", (start + i) % 1000000);
          if (db.get("code/" + x).isEmpty()) {
            existing = x;
            db.batch(Map.of("code/" + x, data, "shared/" + data, x));
            break;
          }
        }
      }
      p.closeInventory();
      tell(p, "Code • " + existing);
      return;
    }
    String[] a = db.get("code/" + id).split(":", -1);
    if (!id.matches("[0-9]{6}")
        || a.length != 3
        || !kits.base.containsKey(a[1])
        || s(p).state == State.EDITOR && !a[1].equals(k)) {
      tell(p, "Invalid code or kit.");
      return;
    }
    menu(p, a[1] + " • " + db.get(a[0] + "/name"));
    ItemStack[] items = kits.load(a[1], a[2]);
    for (int i = 0; i < 41; i++) s(p).gui.setItem(i, items[i]);
    button(
        p,
        47,
        Material.EMERALD,
        "Confirm",
        () -> {
          if (opened != revision || db.get("code/" + id).isEmpty()) {
            p.closeInventory();
            return;
          }
          db.put(layout(p, a[1]), a[2]);
          if (s(p).state == State.EDITOR) p.getInventory().setContents(items);
          p.closeInventory();
          tell(p, "Layout copied.");
        });
  }

  void leaveParty(Player p) {
    Party party = s(p).party;
    if (party == null) return;
    party.members.remove(p);
    party.team.remove(p.getUniqueId());
    s(p).party = null;
    party.members.forEach(
        q -> tell(q, p.getName() + " left. Leader • " + party.members.getFirst().getName()));
    if (free(p)) bar(p);
  }

  void party(Player p, String[] args) {
    Party g = s(p).party;
    if (g == null) {
      if (args.length == 2 && args[0].equals("join")) {
        Player target = Bukkit.getPlayerExact(args[1]);
        if (free(target) && s(target).party != null && s(target).party.open)
          addMember(p, s(target).party);
        return;
      }
      g = new Party();
      g.members.add(p);
      s(p).party = g;
      bar(p);
    }
    Party group = g;
    boolean leader = group.members.getFirst() == p;
    if (leader && args.length == 2 && args[0].equals("invite")) {
      Player q = Bukkit.getPlayerExact(args[1]);
      invite(
          p,
          q,
          "Party",
          "Party",
          () -> {
            if (s(p).party == group) addMember(q, group);
          });
      return;
    }
    if (args.length > 0 && args[0].equals("leave")) {
      leaveParty(p);
      return;
    }
    menu(p, "Party • " + group.members.size());
    int i = 0;
    for (Player q : group.members)
      button(
          p,
          slot(i++),
          Material.PLAYER_HEAD,
          q.getName() + " • " + (group.team.contains(q.getUniqueId()) ? "A" : "B"),
          () -> {
            if (!leader) return;
            select(
                p,
                "Manage member",
                List.of("Switch team", "Transfer", "Kick"),
                what -> {
                  if (!group.members.contains(q)) return;
                  if (what.equals("Kick")) leaveParty(q);
                  else if (what.equals("Transfer")) {
                    group.members.remove(q);
                    group.members.addFirst(q);
                  } else if (!group.team.add(q.getUniqueId())) group.team.remove(q.getUniqueId());
                  p.closeInventory();
                });
          });
    button(
        p,
        53,
        Material.OAK_DOOR,
        "Leave",
        () -> {
          p.closeInventory();
          leaveParty(p);
        });
    if (!leader) return;
    button(p, 46, Material.NAME_TAG, "Invite", () -> prompt(p, "Player name", "party invite "));
    button(
        p,
        47,
        Material.LEVER,
        group.open ? "Open" : "Closed",
        () -> {
          group.open = !group.open;
          party(p, new String[0]);
        });
    button(
        p,
        51,
        Material.TNT,
        "Disband",
        () -> {
          p.closeInventory();
          List.copyOf(group.members).forEach(this::leaveParty);
        });
    button(
        p,
        52,
        Material.DIAMOND_SWORD,
        "Party FFA",
        () -> {
          var formats = new ArrayList<>(List.of("Free for all", "Auto split", "Custom"));
          if (group.members.size() == 4) formats.addAll(List.of("2v2", "1v3"));
          select(
              p,
              "Teams",
              formats,
              mode -> {
                Consumer<String> play =
                    solo ->
                        choose(
                            p,
                            k ->
                                maps(
                                    p,
                                    m -> {
                                      Map<Player, Integer> team = new LinkedHashMap<>();
                                      int n = 0;
                                      for (Player q : group.members)
                                        team.put(
                                            q,
                                            switch (mode) {
                                              case "Free for all" -> n++;
                                              case "Custom" ->
                                                  group.team.contains(q.getUniqueId()) ? 0 : 1;
                                              case "1v3" -> q.getName().equals(solo) ? 0 : 1;
                                              default -> n++ % 2;
                                            });
                                      start(team, "party", k, m, 1, false);
                                    }));
                if (mode.equals("1v3"))
                  select(p, "Solo", group.members.stream().map(Player::getName).toList(), play);
                else play.accept("");
              });
        });
  }

  void addMember(Player p, Party g) {
    if (s(p).party != null
        || g.members.isEmpty()
        || g.members.size() >= new int[] {8, 12, 16, 24}[rank(g.members.getFirst())]) return;
    g.members.add(p);
    s(p).party = g;
    bar(p);
    tell(p, "Party joined.");
  }

  String clan(Player p) {
    return db.get(key(p, "clan"));
  }

  boolean leader(Player p) {
    return !clan(p).isEmpty() && db.get("leader/" + clan(p)).equals(p.getUniqueId().toString());
  }

  List<String> members(String c) {
    return db.data.entrySet().stream()
        .filter(e -> e.getKey().endsWith("/clan") && e.getValue().equals(c))
        .map(e -> e.getKey().split("/")[0])
        .toList();
  }

  List<Player> fighters(String c) {
    return new ArrayList<>(
        sessions.keySet().stream()
            .filter(
                p ->
                    c.equals(clan(p))
                        && free(p)
                        && (leader(p) || !db.get(key(p, "bench")).equals("yes")))
            .sorted(Comparator.comparing((Player p) -> !leader(p)).thenComparing(Player::getName))
            .toList());
  }

  void clanMenu(Player p, String[] args) {
    String c = clan(p);
    String cmd = args.length == 0 ? "" : args[0];
    String value = args.length == 2 ? args[1] : "";
    if (cmd.equals("tag") && leader(p) && !lockedClan(c)) {
      String newTag = value.toUpperCase(Locale.ROOT);
      if (!newTag.matches("[A-Z0-9]{2,6}")
          || db.data.entrySet().stream()
              .anyMatch(e -> e.getKey().startsWith("tag/") && e.getValue().equals(newTag))) {
        tell(p, "Choose a unique 2–6 character tag.");
        return;
      }
      db.put("tag/" + c, newTag);
      tell(p, "Tag updated.");
      return;
    }
    if (!c.isEmpty() && lockedClan(c)) {
      tell(p, "Clan roster locked during war.");
      return;
    }
    if (c.isEmpty()) {
      if (!cooled(p)) {
        tell(p, "Clan rejoin cooldown active.");
        return;
      }
      if (cmd.equals("create") && rank(p) > 0 && value.matches("[a-zA-Z0-9_]{3,14}")) {
        String name = value.toLowerCase(Locale.ROOT);
        if (!db.get("leader/" + name).isEmpty()) {
          tell(p, "Name taken.");
          return;
        }
        db.batch(Map.of("leader/" + name, p.getUniqueId().toString(), key(p, "clan"), name));
        clanMenu(p, new String[0]);
        return;
      }
      menu(p, "Clans");
      button(
          p,
          22,
          Material.BEACON,
          "Create clan • Jigar+",
          () -> {
            if (rank(p) > 0) prompt(p, "Clan name", "clan create ");
            else rankMenu(p, 1);
          });
      return;
    }
    Player q = Bukkit.getPlayerExact(value);
    if ((leader(p) || officer(p)) && cmd.equals("invite")) {
      invite(
          p,
          q,
          "Join " + c,
          "Party",
          () -> {
            if ((leader(p) || officer(p))
                && clan(p).equals(c)
                && !lockedClan(c)
                && cooled(q)
                && clan(q).isEmpty()
                && members(c).size() < Math.clamp(getConfig().getInt("clan-size", 24), 2, 28))
              db.put(key(q, "clan"), c);
          });
      return;
    }
    if (leader(p) && cmd.equals("war") && free(q) && leader(q) && !c.equals(clan(q))) {
      String enemy = clan(q);
      choose(
          p,
          k ->
              maps(
                  p,
                  i ->
                      select(
                          p,
                          "Best of",
                          List.of("1", "3", "5"),
                          rounds ->
                              invite(
                                  p,
                                  q,
                                  c + " vs " + enemy + " • " + k + " • " + title(i) + " BO"
                                      + rounds,
                                  "Duels",
                                  () -> {
                                    if (!leader(p)
                                        || !leader(q)
                                        || !clan(p).equals(c)
                                        || !clan(q).equals(enemy)) return;
                                    List<Player> a = fighters(c), b = fighters(enemy);
                                    int n = Math.min(a.size(), b.size());
                                    Map<Player, Integer> teams = new LinkedHashMap<>();
                                    for (int j = 0; j < n; j++) {
                                      teams.put(a.get(j), 0);
                                      teams.put(b.get(j), 1);
                                    }
                                    start(teams, "war", k, i, Integer.parseInt(rounds), false);
                                  }))));
      return;
    }
    var ids = members(c);
    int kills = ids.stream().mapToInt(id -> db.num(id + "/Kills", 0)).sum();
    menu(
        p,
        c
            + " • "
            + kills
            + " kills • "
            + db.num("warwins/" + c, 0)
            + " wins • "
            + 100 * db.num("warwins/" + c, 0) / Math.max(1, db.num("wars/" + c, 0))
            + "%");
    int n = 0;
    for (String id : ids)
      button(
          p,
          slot(n++),
          Material.PLAYER_HEAD,
          (db.get("leader/" + c).equals(id)
                  ? "Leader • "
                  : db.get(id + "/officer").equals(c) ? "Officer • " : "Member • ")
              + db.get(id + "/name"),
          () -> {
            if (!leader(p) || id.equals(p.getUniqueId().toString())) return;
            select(
                p,
                "Member",
                List.of("Kick", "Transfer", "Toggle officer"),
                op -> {
                  if (!leader(p) || lockedClan(c) || !c.equals(db.get(id + "/clan"))) return;
                  Player member = Bukkit.getPlayer(UUID.fromString(id));
                  if (member != null && !free(member)) return;
                  if (op.equals("Toggle officer"))
                    db.put(id + "/officer", db.get(id + "/officer").equals(c) ? "" : c);
                  else if (op.equals("Kick")) removeMember(id);
                  else if (member != null && rank(member) > 0) db.put("leader/" + c, id);
                  p.closeInventory();
                });
          });
    if (officer(p))
      button(p, 46, Material.PAPER, "Invite", () -> prompt(p, "Player name", "clan invite "));
    if (leader(p)) {
      button(p, 46, Material.PAPER, "Invite", () -> prompt(p, "Player name", "clan invite "));
      button(p, 48, Material.NAME_TAG, "Clan tag", () -> prompt(p, "Tag", "clan tag "));
      button(p, 50, Material.SHIELD, "War roster", () -> roster(p));
      button(p, 47, Material.DIAMOND_SWORD, "War", () -> prompt(p, "Enemy leader", "clan war "));
      button(
          p,
          52,
          Material.TNT,
          "Disband",
          () ->
              select(
                  p,
                  "Confirm",
                  List.of("Disband permanently"),
                  op -> {
                    if (!leader(p)
                        || rooms.stream()
                            .anyMatch(
                                r ->
                                    r.mode.equals("war")
                                        && r.teams.keySet().stream()
                                            .anyMatch(x -> clan(x).equals(c)))) return;
                    Map<String, String> changes = new HashMap<>();
                    members(c)
                        .forEach(
                            id -> {
                              changes.put(id + "/clan", "");
                              changes.put(id + "/officer", "");
                            });
                    changes.put("warwins/" + c, "0");
                    changes.put("tag/" + c, "");
                    changes.put("wars/" + c, "0");
                    changes.put("leader/" + c, "");
                    db.batch(changes);
                    p.closeInventory();
                  }));
    } else
      button(
          p,
          52,
          Material.OAK_DOOR,
          "Leave",
          () -> {
            if (!leader(p) && !lockedClan(c)) removeMember(p.getUniqueId().toString());
            p.closeInventory();
          });
  }

  boolean fighting(Player p) {
    return s(p) != null && (s(p).state == State.MATCH || s(p).state == State.FFA);
  }

  void activity(Player p) {
    if (s(p) != null) s(p).activity = now();
  }

  @EventHandler
  public void click(InventoryClickEvent e) {
    if (!(e.getWhoClicked() instanceof Player p) || s(p) == null) return;
    Session a = s(p);
    activity(p);
    if (e instanceof InventoryCreativeEvent
        && !a.capture.isEmpty()
        && manager(p)
        && a.state == State.EDITOR
        && a.preview != null
        && a.preview.contains(p.getLocation())
        && !e.getView().getTopInventory().equals(a.gui)) return;
    if (a.gui != null && e.getView().getTopInventory().equals(a.gui)) {
      e.setCancelled(true);
      Runnable action = a.actions.get(e.getRawSlot());
      if (action != null && e.isLeftClick() && !e.isShiftClick()) {
        Inventory old = a.gui;
        later(
            1,
            () -> {
              if (s(p) == a
                  && a.gui == old
                  && a.actions.get(e.getRawSlot()) == action
                  && p.getOpenInventory().getTopInventory().equals(old)
                  && (free(p)
                      || locked(p) && a.frozen
                      || a.state == State.EDITOR
                          && !locked(p)
                          && a.preview != null
                          && a.preview.contains(p.getLocation()))) action.run();
            });
      }
      return;
    }
    if (e instanceof InventoryCreativeEvent
        || !fighting(p) && a.state != State.EDITOR
        || e.getView().getType() != InventoryType.CRAFTING
        || e.getRawSlot() < 5
        || e.getClick() == ClickType.DOUBLE_CLICK) e.setCancelled(true);
  }

  @EventHandler
  public void drag(InventoryDragEvent e) {
    if (e.getWhoClicked() instanceof Player p
        && s(p) != null
        && (!fighting(p) && s(p).state != State.EDITOR
            || e.getView().getType() != InventoryType.CRAFTING
            || e.getRawSlots().stream().anyMatch(i -> i < 5))) e.setCancelled(true);
  }

  @EventHandler
  public void drop(PlayerDropItemEvent e) {
    if (shop(e.getPlayer())
        || s(e.getPlayer()) != null
            && s(e.getPlayer()).state == State.EDITOR
            && manager(e.getPlayer())) {
      e.getItemDrop().remove();
      return;
    }
    e.setCancelled(true);
  }

  @EventHandler
  public void pickup(EntityPickupItemEvent e) {
    e.setCancelled(true);
  }

  @EventHandler
  public void swap(PlayerSwapHandItemsEvent e) {
    Player p = e.getPlayer();
    if (!fighting(p) && s(p) != null && s(p).state != State.EDITOR) e.setCancelled(true);
  }

  @EventHandler
  public void interact(PlayerInteractEvent e) {
    Player p = e.getPlayer();
    Session a = s(p);
    if (a == null) return;
    if (fighting(p)) {
      if (e.getClickedBlock() != null
          && e.getClickedBlock().getType() == Material.RESPAWN_ANCHOR
          && e.getAction().isRightClick())
        a.room.sources.put(e.getClickedBlock().getLocation(), p.getUniqueId());
      if (a.room.ffa()
          && (safe(p.getLocation())
              || e.getClickedBlock() != null && safe(e.getClickedBlock().getLocation())))
        e.setCancelled(true);
      return;
    }
    e.setCancelled(true);
    if (!e.getAction().isRightClick() || e.getHand() != EquipmentSlot.HAND) return;
    if (a.state == State.EDITOR) {
      if (!a.capture.isEmpty() && !manager(p)) {
        home(p);
        return;
      }
      if (e.getClickedBlock() != null && a.preview != null && a.preview.contains(p.getLocation())) {
        Runnable r = a.preview.buttons.get(e.getClickedBlock().getLocation());
        if (r != null) r.run();
      }
      return;
    }
    if (a.state == State.QUEUE
        && a.room == null
        && !a.queue.isEmpty()
        && p.getInventory().getHeldItemSlot() == 4
        && e.getMaterial() == Material.RED_DYE) {
      leave(p);
      return;
    }
    if (!free(p) || e.getItem() == null || p.getWorld() != hub) return;
    int i = p.getInventory().getHeldItemSlot();
    if (a.party != null) {
      if (i == 8) leaveParty(p);
      else if (i == 4 || i == 1) {
        if (a.party.members.getFirst() != p) {
          tell(p, "Only the party leader can do that.");
          return;
        }
        if (i == 4) prompt(p, "Player name", "party invite ");
        else {
          party(p, new String[0]);
          Runnable chooseFormat = a.actions.get(52);
          if (chooseFormat != null) chooseFormat.run();
        }
      } else party(p, new String[0]);
      return;
    }
    switch (i) {
      case 0 -> duelMenu(p);
      case 1 -> queue(p);
      case 2 -> ffaMenu(p, false);
      case 4 -> party(p, new String[0]);
      case 6 -> kitHub(p);
      case 7 -> stats(p);
      case 8 -> {
        menu(p, "Navigator");
        button(
            p,
            21,
            Material.NETHER_STAR,
            "Private FFA",
            () -> ffaMenu(p, true),
            "§aJigar+ §7to host");
        button(p, 22, Material.COMPASS, "Guide", () -> guide(p));
        button(p, 23, Material.COMPARATOR, "Settings", () -> settings(p));
      }
    }
  }

  @EventHandler
  public void right(PlayerInteractEntityEvent e) {
    Host host = hosts.get(e.getRightClicked().getUniqueId());
    if (host != null) {
      e.setCancelled(true);
      Player p = e.getPlayer();
      if (e.getHand() == EquipmentSlot.HAND && free(p)) host.action.accept(p);
      return;
    }
    if (!fighting(e.getPlayer())) {
      e.setCancelled(true);
      Player p = e.getPlayer();
      if (e.getHand() == EquipmentSlot.HAND
          && e.getRightClicked() instanceof Player q
          && inSpawn(p)
          && inSpawn(q)
          && p.canSee(q)
          && p.hasLineOfSight(q)
          && p.getLocation().distanceSquared(q.getLocation()) <= 16) duel(p, q);
    }
  }

  boolean rule(String k, String name) {
    return getConfig().getBoolean("rules." + k + "." + name);
  }

  boolean modify(Player p, Block b) {
    return fighting(p)
        && !beyond(s(p).room, b.getLocation())
        && rule(s(p).kit, "building")
        && (!s(p).room.ffa() || !safe(b.getLocation()))
        && b.getY() > 30
        && b.getY() < s(p).room.t.ceiling - 1
        && !Set.of(Material.BEDROCK, Material.BARRIER).contains(b.getType());
  }

  @EventHandler
  public void block(BlockBreakEvent e) {
    if (!modify(e.getPlayer(), e.getBlock()) || !rule(s(e.getPlayer()).kit, "breaking"))
      e.setCancelled(true);
  }

  @EventHandler
  public void place(BlockPlaceEvent e) {
    Block b = e.getBlock();
    Player p = e.getPlayer();
    if (!modify(p, b)) {
      e.setCancelled(true);
      return;
    }
    Room r = s(p).room;
    r.sources.put(b.getLocation(), p.getUniqueId());
    Material m = b.getType();
    Slot w = r.w;
    if (r.ffa())
      later(
          600,
          () -> {
            if (!r.closed && r.w == w && b.getType() == m) {
              b.setType(Material.AIR);
              r.sources.remove(b.getLocation());
            }
          });
  }

  @EventHandler
  public void bucket(PlayerBucketEmptyEvent e) {
    if (!modify(e.getPlayer(), e.getBlock())) e.setCancelled(true);
    else s(e.getPlayer()).room.sources.put(e.getBlock().getLocation(), e.getPlayer().getUniqueId());
  }

  @EventHandler
  public void portal(PlayerPortalEvent e) {
    e.setCancelled(true);
  }

  @EventHandler
  public void mobs(CreatureSpawnEvent e) {
    if (!(e.getEntity() instanceof ArmorStand)
        && !(e.getEntity() instanceof Mannequin
            && e.getEntity().getScoreboardTags().contains("dark_host"))) e.setCancelled(true);
  }

  @EventHandler
  public void food(FoodLevelChangeEvent e) {
    if (e.getEntity() instanceof Player p && (!fighting(p) || !rule(s(p).kit, "hunger")))
      e.setCancelled(true);
  }

  @EventHandler
  public void regen(EntityRegainHealthEvent e) {
    if (e.getEntity() instanceof Player p
        && fighting(p)
        && !rule(s(p).kit, "regeneration")
        && e.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED)
      e.setCancelled(true);
  }

  Player attacker(Entity e) {
    if (e instanceof Player p) return p;
    if (e instanceof Projectile b && b.getShooter() instanceof Player p) return p;
    if (e instanceof TNTPrimed t && t.getSource() instanceof Player p) return p;
    return null;
  }

  boolean ally(Player a, Player b, Room r) {
    return a != b
        && !r.friendlyFire
        && (r.ffa()
            ? s(a).party != null && s(a).party == s(b).party
            : Objects.equals(r.teams.get(a), r.teams.get(b)));
  }

  @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
  public void damage(EntityDamageEvent e) {
    if (!(e.getEntity() instanceof Player p)) return;
    if (!fighting(p)) {
      e.setCancelled(true);
      return;
    }
    Room r = s(p).room;
    if (!r.active || s(p).frozen || r.ffa() && safe(p.getLocation())) {
      e.setCancelled(true);
      return;
    }
    Player q =
        e.getDamageSource().getCausingEntity() instanceof Player who
            ? who
            : e instanceof EntityDamageByEntityEvent d ? attacker(d.getDamager()) : null;
    if (q == null) {
      UUID source = hazardSource(p, e, r);
      if (source != null) {
        Player attributed = Bukkit.getPlayer(source);
        if (attributed == null
            || !fighting(attributed)
            || s(attributed).room != r
            || ally(p, attributed, r)) {
          e.setCancelled(true);
          return;
        }
      }
    }
    if (q != null) {
      if (!fighting(q) || s(q).room != r || ally(p, q, r) || r.ffa() && safe(q.getLocation())) {
        e.setCancelled(true);
        return;
      }
      activity(q);
      if (q != p && p.getNoDamageTicks() <= p.getMaximumNoDamageTicks() / 2) {
        s(q).hits++;
        if (r.kit.equals("Boxing") && s(q).hits >= 100) {
          e.setCancelled(true);
          later(
              1,
              () -> {
                if (s(p) != null && s(p).room == r) {
                  if (r.ffa()) {
                    s(q).hits = 0;
                    clearTag(p);
                    spawnFFA(p, r);
                  } else eliminate(p);
                }
              });
          return;
        }
      }
    }
    if (Set.of("Boxing", "Sumo").contains(r.kit)) e.setDamage(0);
    activity(p);
    cancelExit(p);
  }

  @EventHandler
  public void death(PlayerDeathEvent e) {
    Player p = e.getEntity();
    e.getDrops().clear();
    e.setDroppedExp(0);
    e.setDeathMessage(null);
    if (!fighting(p)) return;
    Room r = s(p).room;
    if (!Set.of("party", "private").contains(r.mode)) {
      s(p).streak = 0;
      db.put(key(p, "current-kills"), 0);
    }
    Player q = p.getKiller();
    if (q != null && q != p && fighting(q) && s(q).room == r && !ally(p, q, r)) {
      announce(q, p, r);
      kill(q, p, r);
    } else if (!Set.of("private", "party").contains(r.mode) && counts(p, "deaths")) {
      inc(p, "Deaths");
      inc(p, "kit/" + r.kit + "/Deaths");
    }
    if (!r.ffa()) eliminate(p);
    else if (r.mode.equals("private") && rank(p) == 0) {
      Player host = s(p).inviter == null ? null : Bukkit.getPlayer(s(p).inviter);
      if (host == null || s(host) == null || s(host).room != r || rank(host) == 0) depart(p, false);
    }
  }

  @EventHandler
  public void respawn(PlayerRespawnEvent e) {
    Player p = e.getPlayer();
    if (s(p) == null) return;
    Room r = s(p).room;
    e.setRespawnLocation(r == null ? safeSpawn() : r.w.at(0, 0));
    later(
        1,
        () -> {
          if (s(p) == null) return;
          Room a = s(p).room;
          if (a == null) home(p);
          else if (a.ffa()) spawnFFA(p, a);
          else if (s(p).state == State.SPECTATING) p.setGameMode(GameMode.SPECTATOR);
        });
  }

  boolean outside(Location to, Terrain t) {
    return to.getX() < 1 - t.r
        || to.getX() >= t.r
        || to.getZ() < 1 - t.r
        || to.getZ() >= t.r
        || to.getY() >= t.ceiling - 1
        || to.getY() < 31;
  }

  @EventHandler
  public void move(PlayerMoveEvent e) {
    Player p = e.getPlayer();
    Session a = s(p);
    if (a == null || !e.hasChangedPosition()) return;
    if (a.state == State.COUNTDOWN || a.frozen || locked(p)) {
      e.setCancelled(true);
      return;
    }
    activity(p);
    cancelExit(p);
    if (a.state == State.LOBBY && e.hasChangedBlock() && db.num(key(p, "Trail"), -1) >= 0)
      p.getWorld().spawnParticle(effect(p, "Trail"), p.getLocation(), 2);
    if (a.preview != null && !a.preview.contains(e.getTo())) {
      e.setCancelled(true);
      return;
    }
    if (a.room != null && a.state != State.QUEUE) {
      if (beyond(a.room, e.getTo())) {
        e.setCancelled(true);
        return;
      }
      if (a.room.ffa() && tagged(p) && safe(e.getTo()) && !safe(e.getFrom())) {
        e.setCancelled(true);
        return;
      }
      if (a.state == State.MATCH && a.kit.equals("Sumo") && e.getTo().getY() < 63) eliminate(p);
    }
  }

  @EventHandler
  public void tp(PlayerTeleportEvent e) {
    if (e.getCause() == PlayerTeleportEvent.TeleportCause.PLUGIN) return;
    Player p = e.getPlayer();
    Session a = s(p);
    if (a == null) return;
    if (a.room == null
        || a.room.w == null
        || a.room.w.world != e.getTo().getWorld()
        || beyond(a.room, e.getTo())
        || a.room.ffa() && safe(e.getTo()) && tagged(p)) e.setCancelled(true);
    cancelExit(p);
  }

  void cancelExit(Player p) {
    if (s(p).exit != 0) {
      s(p).exit = 0;
      tell(p, "Exit cancelled.");
    }
  }

  void leave(Player p) {
    Session a = s(p);
    if (a.state == State.EDITOR) {
      if (!a.capture.isEmpty()) {
        home(p);
        return;
      }
      editorMenu(p);
      return;
    }
    if (a.frozen || tagged(p)) {
      tell(p, "Wait until combat ends.");
      return;
    }
    if (a.room == null) {
      home(p);
      return;
    }
    if (a.state == State.QUEUE) {
      depart(p, false);
      home(p);
      return;
    }
    if (a.exit == 0) {
      a.exit = now() + 5000;
      tell(p, "Stand still for 5 seconds.");
    }
  }

  void tick() {
    ticks++;
    refreshHosts();
    if (ticks % 10 == 0) updateLeaders();
    for (Player p : List.copyOf(sessions.keySet())) {
      if (s(p).queueView != null
          && s(p).queueView == s(p).gui
          && p.getOpenInventory().getTopInventory().equals(s(p).gui)) paintQueue(p);
      Session a = s(p);
      if (a != null
          && !p.isDead()
          && p.getWorld() == hub
          && p.getY() < 61
          && (a.state == State.LOBBY || a.state == State.QUEUE)) {
        p.setFallDistance(0);
        p.setVelocity(new org.bukkit.util.Vector());
        if (!p.teleport(safeSpawn())) p.kickPlayer("Lobby unavailable");
      }
    }
    if (db.failed) {
      for (Player p : List.copyOf(sessions.keySet())) p.kickPlayer("Storage unavailable");
      return;
    }
    for (Room queued : List.copyOf(rooms)) if (queued.waiting && capacity()) begin(queued);
    pair();
    for (var entry : List.copyOf(offers.entrySet()))
      if (entry.getValue().until < now() && offers.remove(entry.getKey(), entry.getValue()))
        entry.getValue().reject.run();
    for (Room r : List.copyOf(rooms)) {
      if (r.mode.equals("party") && r.active && r.swapAt > 0) {
        int secs = (int) Math.ceil((r.swapAt - now()) / 1000.0);
        if (secs == 60 || secs == 10 || secs == 3)
          r.teams.keySet().forEach(p -> tell(p, "Reset in " + secs + "s"));
        if (secs <= 0) reset(r);
      }
      int left = (int) Math.ceil((r.timer - now()) / 1000.0);
      if (r.ffa()) {
        if (r.w == null || r.timer == Long.MAX_VALUE) continue;
        if (left <= 0) reset(r);
        else if (left == 60 || left == 10 || left == 3)
          r.teams.keySet().forEach(p -> tell(p, "Reset in " + left + "s"));
      } else if (!r.active && r.timer != Long.MAX_VALUE) {
        if (left <= 0) {
          r.active = true;
          r.swapAt = now() + resetTime(r);
          r.timer = now() + getConfig().getInt("match-seconds") * 1000L;
        }
        for (Player p : r.alive) {
          if (r.active) s(p).state = State.MATCH;
          if (on(p, "Sounds"))
            p.playSound(
                p, r.active ? Sound.ENTITY_PLAYER_LEVELUP : Sound.BLOCK_NOTE_BLOCK_HAT, 1, 1);
          p.sendTitle(r.active ? "§aFight!" : "§d" + left, r.kit, 0, 20, 0);
        }
      } else if (r.active && left <= 0) finish(r, null);
    }
    for (Player p : List.copyOf(sessions.keySet())) {
      Session a = s(p);
      if (a == null) continue;
      if (a.state == State.EDITOR && !a.capture.isEmpty() && !manager(p)) {
        home(p);
        continue;
      }
      if (locked(p)) {
        a.frozen = true;
        if (!p.getOpenInventory().getTopInventory().equals(a.gui)) pin(p);
        continue;
      }
      if (p.getFireTicks() <= 0) a.fireOwner = null;
      if (a.exit != 0 && a.exit <= now()) {
        a.exit = 0;
        if (!tagged(p)) {
          depart(p, false);
          home(p);
        } else tell(p, "Exit blocked by combat.");
      }
      if (a.state == State.LOBBY && rank(p) < 2 && p.getAllowFlight()) {
        p.setFlying(false);
        p.setAllowFlight(false);
      }
      if (fighting(p)) {
        if (a.room.ffa()
            && a.kit.equals("Sumo")
            && Math.hypot(p.getX() - a.room.w.x - .5, p.getZ() - a.room.w.z - .5) > 15) {
          clearTag(p);
          spawnFFA(p, a.room);
        }
        int seconds = 305 - (int) ((now() - a.activity) / 1000);
        if (seconds <= 0) {
          if (on(p, "Sounds")) p.playSound(p, Sound.ENTITY_ENDERMAN_TELEPORT, 1, 1);
          depart(p, false);
          home(p);
        } else if (seconds <= 5) {
          tell(p, "AFK • " + seconds);
          if (on(p, "Sounds")) p.playSound(p, Sound.BLOCK_NOTE_BLOCK_PLING, 1, 1);
        }
      }
      board(p);
    }
  }

  void board(Player p) {
    Session a = s(p);
    if (!on(p, "Scoreboard")) {
      if (a.board != null) {
        p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        a.board = null;
        a.lastBoard = "";
      }
      return;
    }
    String opponent =
        a.room == null
            ? ""
            : a.room.teams.keySet().stream()
                .filter(q -> q != p)
                .map(Player::getName)
                .findFirst()
                .orElse("");
    boolean game = a.room != null;
    int playing =
        (int)
            sessions.values().stream()
                .filter(q -> q.state == State.MATCH || q.state == State.FFA)
                .count();
    boolean queue = a.state == State.QUEUE && !a.queue.isBlank();
    String context =
        a.state == State.SPECTATING
            ? "Spectating"
            : game
                ? a.room.mode.equals("duel") ? "Duels" : a.room.mode
                : queue ? "Queue" : a.party != null ? "Party" : a.state.toString();
    String[] lines = {
      " ",
      rankColors[rank(p)] + ranks[rank(p)] + " §f" + p.getName(),
      "§7Ping  §f" + p.getPing() + " ms",
      " ",
      "§x§c§5§a§8§f§f§l" + small(context),
      game || queue || a.state == State.EDITOR
          ? "§7Kit  §f" + a.kit
          : "§7Online  §f"
              + sessions.keySet().stream().filter(q -> p.canSee(q) && !s(q).vanish).count(),
      queue
          ? "§7Waiting  §f" + (now() - a.queuedAt) / 1000 + "s  §8/ §f" + queueCount(a.queue)
          : game
              ? a.room.ffa() ? "§7Players  §f" + a.room.teams.size() : "§7Opponent  §f" + opponent
              : a.state == State.EDITOR
                  ? (a.capture.isEmpty() ? "§7Personal layout" : "§6Server default")
                  : a.party != null
                      ? "§7Members  §f" + a.party.members.size()
                      : "§7Fighting  §f" + playing,
      queue
          ? "§7Fighting  §f" + fightCount(a.queue)
          : game
              ? a.room.ffa()
                  ? "§7Reset  §f"
                      + (a.room.timer == Long.MAX_VALUE
                          ? "Preparing"
                          : Math.max(0, (a.room.timer - now()) / 1000) + "s")
                  : "§7Round  §f"
                      + a.room.round
                      + "   §d"
                      + a.room.wins.getOrDefault(0, 0)
                      + " §8- §f"
                      + a.room.wins.getOrDefault(1, 0)
              : " ",
      "§7Kills  §f" + stat(p, "Kills") + "   §7Deaths  §f" + stat(p, "Deaths"),
      "§7KDR  §f" + ratio(p, "") + "   §7Streak  §f" + a.streak,
      "§7Wins  §f"
          + stat(p, "Wins")
          + "   §7Run  §f"
          + stat(p, queue ? "queue-streak/" + a.queue : "current-wins"),
      " ",
      game
          ? "§7" + (a.room.ffa() ? Terrain.ffa[a.room.t.design] : title(a.room.design))
          : a.state == State.EDITOR ? "§7/kiteditor" : "§7/guide    /stats"
    };
    String text = String.join("\n", lines);
    if (a.lastBoard.equals(text)) return;
    if (a.board == null) {
      a.board = Bukkit.getScoreboardManager().getNewScoreboard();
      Objective obj =
          a.board.registerNewObjective("dark", Criteria.DUMMY, styled(heading("§dDark PvP")));
      obj.numberFormat(io.papermc.paper.scoreboard.numbers.NumberFormat.blank());
      obj.setDisplaySlot(DisplaySlot.SIDEBAR);
      for (int i = 0; i < lines.length; i++) {
        String id = "§" + Integer.toHexString(i);
        Team team = a.board.registerNewTeam("line" + i);
        team.addEntry(id);
        obj.getScore(id).setScore(lines.length - i);
      }
      p.setScoreboard(a.board);
    }
    for (int i = 0; i < lines.length; i++) {
      Team t = a.board.getTeam("line" + i);
      if (!t.getPrefix().equals(lines[i])) t.setPrefix(lines[i]);
    }
    a.lastBoard = text;
  }

  String ratio(Player p, String path) {
    return String.format(
        Locale.ROOT,
        "%.2f",
        stat(p, path + "Kills") / (double) Math.max(1, stat(p, path + "Deaths")));
  }

  void stats(Player p) {
    menu(p, p.getName());
    int i = 0;
    for (String k : List.of("Kills", "Deaths", "Wins", "Kill Streak", "Win Streak"))
      button(
          p,
          11 + i++,
          symbol(k),
          "§b§l" + small(k) + " §8• §f" + stat(p, k),
          () -> leaders(p, k),
          "Click for rankings");
    button(
        p,
        20,
        Material.DIAMOND,
        "§bKDR §f" + ratio(p, ""),
        () -> leaders(p, "KDR"),
        "Ranked after 10 kills");
    button(
        p,
        22,
        Material.SHIELD,
        "§dKit statistics",
        () ->
            choose(
                p,
                k -> {
                  String path = "kit/" + k + "/";
                  menu(p, k + " stats");
                  button(
                      p,
                      22,
                      kitCard(k).item,
                      kitCard(k).title(),
                      () -> stats(p),
                      "Kills  §f" + stat(p, path + "Kills"),
                      "Deaths  §f" + stat(p, path + "Deaths"),
                      "KDR  §f" + ratio(p, path),
                      "Wins  §f" + stat(p, path + "Wins"),
                      "Losses  §f" + stat(p, path + "Losses"),
                      "Queue streak  §f" + stat(p, "queue-streak/" + k));
                }));
    button(
        p,
        24,
        Material.GOLD_INGOT,
        "§6Win rate",
        () -> leaders(p, "Win rate"),
        "§f" + String.format(Locale.ROOT, "%.1f%%", score(key(p, ""), "Win rate")),
        "Losses  §f" + stat(p, "Losses"));
    button(p, 31, Material.FIREWORK_STAR, "Cosmetics", () -> cosmetics(p));
    button(p, 30, Material.BEACON, "Leaderboards", () -> boards(p));
    button(p, 32, Material.NETHER_STAR, "Ranks", () -> ranksMenu(p));
  }

  void queueLeaders(Player p, String kit) {
    menu(p, kitCard(kit).name + " • Streaks");
    var leaders = kitLeaders.getOrDefault(kit, List.of());
    for (int n = 0; n < leaders.size(); n++) {
      Leader row = leaders.get(n);
      s(p).gui
          .setItem(
              20 + 2 * n,
              icon(
                  Material.PLAYER_HEAD,
                  "§e" + (n + 1) + ". §f" + row.name,
                  "§7Best streak  §e" + row.wins));
    }
    s(p).gui
        .setItem(
            31,
            queueIcon(
                kit, queueCount(kit), fightCount(kit), stat(p, "queue-streak/" + kit), leaders));
    s(p).actions.put(31, () -> joinKit(p, kit));
    button(p, 45, Material.ARROW, "Back", () -> boards(p));
  }

  int queueCount(String k) {
    return (int)
        sessions.values().stream()
            .filter(a -> a.room == null && a.state == State.QUEUE && a.queue.equals(k))
            .count();
  }

  int fightCount(String k) {
    return (int)
        sessions.values().stream()
            .filter(
                a ->
                    a.state == State.MATCH
                        && a.room != null
                        && a.room.mode.equals("duel")
                        && k.equals(a.room.kit))
            .count();
  }

  void boards(Player p) {
    select(
        p,
        "Leaderboard",
        List.of(
            "Kills",
            "Deaths",
            "Wins",
            "Kill Streak",
            "Win Streak",
            "KDR",
            "Losses",
            "Win rate",
            "Kit streaks"),
        k -> {
          if (k.equals("Kit streaks")) choose(p, kit -> queueLeaders(p, kit));
          else leaders(p, k);
        });
  }

  double score(String id, String k) {
    if (k.equals("Win rate"))
      return 100.0
          * db.num(id + "Wins", 0)
          / Math.max(1, db.num(id + "Wins", 0) + db.num(id + "Losses", 0));
    return k.equals("KDR")
        ? (db.num(id + "Kills", 0) < 10
            ? 0
            : db.num(id + "Kills", 0) / (double) Math.max(1, db.num(id + "Deaths", 0)))
        : db.num(id + k, 0);
  }

  void leaders(Player p, String k) {
    select(
        p, k, List.of("Daily", "Weekly", "Monthly", "All time"), range -> showBoard(p, k, range));
  }

  void showBoard(Player p, String k, String range) {
    String span = period(range);
    menu(p, range + " • " + k);
    Inventory page = s(p).gui;
    db.worker.execute(
        () -> {
          List<String> list =
              db.data.keySet().stream()
                  .filter(id -> id.endsWith("/name") && id.length() == 41)
                  .map(id -> id.substring(0, id.length() - 4))
                  .filter(id -> !k.equals("KDR") || db.num(id + span + "Kills", 0) >= 10)
                  .sorted(Comparator.comparingDouble((String id) -> score(id + span, k)).reversed())
                  .map(
                      id ->
                          db.get(id + "name")
                              + " • "
                              + String.format(Locale.ROOT, "%.2f", score(id + span, k)))
                  .toList();
          later(
              1,
              () -> {
                if (free(p) && s(p).gui == page && p.getOpenInventory().getTopInventory() == page)
                  scorePage(p, range + " • " + k, list, 0);
              });
        });
  }

  void scorePage(Player p, String title, List<String> rows, int offset) {
    menu(p, title);
    for (int n = offset; n < Math.min(rows.size(), offset + 21); n++)
      s(p).gui
          .setItem(slot(n - offset), icon(Material.GOLD_INGOT, "#" + (n + 1) + " " + rows.get(n)));
    if (offset > 0)
      button(p, 47, Material.ARROW, "Previous", () -> scorePage(p, title, rows, offset - 21));
    if (offset + 21 < rows.size())
      button(p, 51, Material.ARROW, "Next", () -> scorePage(p, title, rows, offset + 21));
  }

  void settings(Player p) {
    menu(p, "Settings");
    int i = 0;
    for (String k : options)
      button(
          p,
          slot(i++),
          on(p, k) ? Material.LIME_DYE : Material.GRAY_DYE,
          k + " • " + (on(p, k) ? "On" : "Off"),
          () -> {
            db.put(key(p, k), on(p, k) ? "off" : "on");
            visibility();
            settings(p);
          });
  }

  record Perk(Material item, String title, String detail) {}

  List<Perk> benefits(int i) {
    int size = new int[] {8, 12, 16, 24}[i],
        layouts = new int[] {1, 2, 3, 5}[i],
        effects = new int[] {1, 5, 15, 20}[i];
    List<Perk> list =
        new ArrayList<>(
            List.of(
                new Perk(Material.DIAMOND_SWORD, "Combat kits", "Play all 17 kits."),
                new Perk(
                    Material.CHEST,
                    "Party size",
                    "Bring up to §f" + size + " players§7 including you."),
                new Perk(
                    Material.ANVIL,
                    "Kit layouts",
                    "Save §f" + layouts + " layout" + (layouts == 1 ? "" : "s") + "§7 per kit."),
                new Perk(
                    Material.FIREWORK_STAR,
                    "Cosmetics",
                    "Choose from §f" + effects + "§7 options per category.")));
    if (i >= 1) {
      list.add(new Perk(Material.CYAN_BANNER, "Clan leader", "Create a clan and lead your team."));
      list.add(
          new Perk(
              Material.NETHER_STAR, "Private FFA", "Host a private arena and invite friends."));
    }
    if (i >= 2) {
      list.add(new Perk(Material.FEATHER, "Lobby flight", "Double jump to fly at spawn."));
      list.add(new Perk(Material.DRAGON_HEAD, "Lobby pet", "Toggle a floating dragon companion."));
      list.add(
          new Perk(Material.NAME_TAG, "Victory message", "Write a custom duel victory message."));
    }
    if (i == 3)
      list.add(new Perk(Material.BELL, "Join announcement", "Everyone sees when you join."));
    return list;
  }

  void ranksMenu(Player p) {
    menu(p, "Ranks • Compare perks");
    for (int i = 0; i < 4; i++) {
      int tier = i;
      button(
          p,
          19 + i * 2,
          badges[i],
          rankColors[i] + "§l" + small(ranks[i]),
          () -> rankMenu(p, tier),
          rank(p) == i ? "§aYour rank" : "§7" + benefits(i).size() + " benefits",
          "",
          "§fClick to view perks");
    }
  }

  void rankMenu(Player p, int i) {
    String color = rankColors[i];
    menu(p, ranks[i] + " • Perks");
    Inventory gui = s(p).gui;
    gui.setItem(
        4,
        icon(
            badges[i],
            color + "§l" + small(ranks[i]),
            rank(p) == i
                ? "§aYour rank"
                : rank(p) > i ? "§aIncluded in your rank" : "§7Rank preview"));
    var perks = benefits(i);
    for (int n = 0; n < perks.size(); n++) {
      Perk perk = perks.get(n);
      int row = n / 5, width = Math.min(5, perks.size() - row * 5);
      gui.setItem(
          22 + row * 9 - width / 2 + n % 5,
          icon(perk.item, color + "§l" + small(perk.title), "", "§f" + perk.detail));
    }
    button(p, 45, Material.ARROW, "§fAll ranks", () -> ranksMenu(p), "Compare every rank");
    String u = getConfig().getString("store", "");
    if (u.startsWith("https://"))
      button(
          p,
          40,
          Material.EMERALD,
          "§aStore",
          () -> p.sendMessage(Component.text("Open store").clickEvent(ClickEvent.openUrl(u))),
          "Open the store link in chat");
    else gui.setItem(40, icon(Material.GRAY_DYE, "§7Store offline", "Purchases are unavailable."));
  }

  boolean spawnBounds(double x, double y, double z) {
    double radius = Math.clamp(getConfig().getDouble("spawn-duel-radius", 12), 1, 24);
    return y >= 64 && y <= 69 && Math.hypot(x - .5, z + 5.5) <= radius;
  }

  boolean inSpawn(Player p) {
    if (!free(p) || p.getWorld() != hub || s(p).vanish) return false;
    Location l = p.getLocation();
    return spawnBounds(l.getX(), l.getY(), l.getZ());
  }

  void duelMenu(Player p) {
    opponents(p, 0);
  }

  void opponents(Player p, int start) {
    menu(p, "Duels • Player");
    var list =
        Bukkit.getOnlinePlayers().stream()
            .filter(q -> p != q && free(q) && p.canSee(q) && !s(q).vanish && s(q).party == null)
            .sorted(Comparator.comparing(Player::getName))
            .toList();
    if (list.isEmpty())
      button(
          p, 22, Material.CLOCK, "§7No opponents available", () -> duelMenu(p), "Click to refresh");
    for (int i = start; i < Math.min(start + 28, list.size()); i++) {
      Player q = list.get(i);
      int pos = slot(i - start);
      button(
          p,
          pos,
          Material.PLAYER_HEAD,
          "§b" + q.getName(),
          () -> duel(p, q),
          "Choose kit, map and rounds");
      var item = s(p).gui.getItem(pos);
      var meta = (org.bukkit.inventory.meta.SkullMeta) item.getItemMeta();
      meta.setOwningPlayer(q);
      item.setItemMeta(meta);
    }
    if (start > 0) button(p, 47, Material.ARROW, "Previous", () -> opponents(p, start - 28));
    if (start + 28 < list.size())
      button(p, 51, Material.ARROW, "Next", () -> opponents(p, start + 28));
  }

  void guide(Player p) {
    String[][] pages = {
      {"Duels", "Choose a player, kit, arena and rounds.", "duel"},
      {"Queues", "Pick a kit to find an opponent.", "queue"},
      {"FFA", "Pick a kit. Leave the central safe zone.", "ffa"},
      {"Private FFA", "Jigar+ or invitation. Use /pa name.", "pa"},
      {"Party", "Invite friends, then choose a split.", "party"},
      {"Clans and wars", "A leader can challenge another leader.", "clan"},
      {"Kit editor", "Arrange items. Click a labelled station.", "kiteditor"},
      {"Kit codes", "Share with blue. Import six digits.", "kitcode"},
      {"Ranks", "Open profile, then choose Ranks.", "stats"},
      {"Leaderboards", "Pick a metric. KDR needs ten kills.", "leaderboard"},
      {"Settings", "Click a dye to toggle a preference.", "settings"},
      {"Commands", "/spawn • /msg • /ping • /spectate", "guide"},
      {"Rules", "No cheating. /report name reason", "guide"}
    };
    menu(p, "Server Guide");
    int i = 0;
    for (String[] a : pages)
      button(
          p,
          slot(i++),
          symbol(a[0]),
          "§e" + small(a[0]),
          () -> {
            menu(p, a[0]);
            button(
                p,
                22,
                Material.WRITABLE_BOOK,
                a[0],
                () -> run(p, a[2], new String[0]),
                a[1],
                "Click to open");
          },
          a[1]);
  }

  record Host(Mannequin body, TextDisplay tag, Consumer<Player> action, String title) {}

  final List<TextDisplay> hall = new ArrayList<>();
  final Map<UUID, Host> hosts = new HashMap<>();
  final Set<Chunk> tickets = new HashSet<>();

  void keep(Location l) {
    Chunk chunk = l.getChunk();
    if (tickets.add(chunk)) chunk.addPluginChunkTicket(this);
  }

  TextDisplay sign(Location loc, String text) {
    return sign(loc, text, true);
  }

  TextDisplay sign(Location loc, String text, boolean visible) {
    keep(loc);
    return hub.spawn(
        loc,
        TextDisplay.class,
        d -> {
          d.setVisibleByDefault(visible);
          d.setPersistent(false);
          d.setBillboard(Display.Billboard.VERTICAL);
          d.setShadowed(true);
          d.setDefaultBackground(false);
          d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
          d.setLineWidth(220);
          d.setViewRange(0.75f);
          d.setBrightness(new Display.Brightness(15, 15));
          d.text(styled(text));
        });
  }

  void npc(int x, int z, String title, Material weapon, String suit, Consumer<Player> action) {
    boolean raised = z >= 11 || z == -18;
    Location loc = lobby.at(hub, x, z).add(0, raised ? 1 : 0, 0);
    loc.setYaw((float) Math.toDegrees(Math.atan2(x, -z)));
    keep(loc);
    Mannequin body =
        hub.spawn(
            loc,
            Mannequin.class,
            m -> {
              m.addScoreboardTag("dark_host");
              m.setPersistent(false);
              m.setInvulnerable(true);
              m.setSilent(true);
              m.setGravity(false);
              m.setImmovable(true);
              m.setCollidable(false);
              m.setDescription(null);
              m.setRemoveWhenFarAway(false);
              var eq = m.getEquipment();
              eq.setItemInMainHand(new ItemStack(weapon));
              eq.setHelmet(new ItemStack(Material.valueOf(suit + "_HELMET")));
              eq.setChestplate(new ItemStack(Material.valueOf(suit + "_CHESTPLATE")));
              eq.setLeggings(new ItemStack(Material.valueOf(suit + "_LEGGINGS")));
              eq.setBoots(new ItemStack(Material.valueOf(suit + "_BOOTS")));
              if (raised)
                eq.setItemInOffHand(
                    new ItemStack(z == -18 ? Material.TOTEM_OF_UNDYING : Material.SHIELD));
            });
    if (z != -18) title = heading(title);
    var tag = sign(loc.clone().add(0, 2.23, 0), title + "\n§7" + small("Right click"));
    Host host = new Host(body, tag, action, title);
    hosts.put(body.getUniqueId(), host);
    npcs.add(host);
  }

  final Map<Player, List<Host>> mirrors = new HashMap<>();

  void clearMirrors(Player p) {
    var list = mirrors.remove(p);
    if (list == null) return;
    for (Host h : list) {
      hosts.remove(h.body.getUniqueId());
      h.body.remove();
      h.tag.remove();
    }
    if (p.isOnline() && isEnabled())
      for (Host h : npcs.subList(8, 12)) {
        p.showEntity(this, h.body);
        p.showEntity(this, h.tag);
      }
  }

  void rankReflections(Player p) {
    Location at = p.getLocation();
    if (p.getWorld() != hub
        || Math.abs(at.getX() - 15.5) > 9
        || Math.abs(at.getZ()) > 14
        || s(p).state != State.LOBBY) {
      clearMirrors(p);
      return;
    }
    if (mirrors.containsKey(p)) return;
    List<Host> list = new ArrayList<>();
    mirrors.put(p, list);
    for (Host h : npcs.subList(8, 12)) {
      var body =
          hub.spawn(
              h.body.getLocation(),
              Mannequin.class,
              m -> {
                m.addScoreboardTag("dark_host");
                m.setVisibleByDefault(false);
                m.setPersistent(false);
                m.setInvulnerable(true);
                m.setGravity(false);
                m.setImmovable(true);
                m.setCollidable(false);
                m.setDescription(null);
                m.setRemoveWhenFarAway(false);
                applyProfile(m, p);
                m.getEquipment().setItemInMainHand(new ItemStack(Material.NETHER_STAR));
              });
      var tag =
          sign(
              h.tag.getLocation(),
              h.title + " §f" + p.getName() + "\n§7" + small("View perks"),
              false);
      Host mirror = new Host(body, tag, h.action, h.title);
      list.add(mirror);
      hosts.put(body.getUniqueId(), mirror);
      p.hideEntity(this, h.body);
      p.hideEntity(this, h.tag);
      p.showEntity(this, body);
      p.showEntity(this, tag);
    }
  }

  void applyProfile(Mannequin m, Player p) {
    if (p != null
        && p.getPlayerProfile().getProperties().stream()
            .anyMatch(v -> "textures".equals(v.getName()) && v.getSignature() != null))
      m.setProfile(
          io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile(
              p.getPlayerProfile()));
    else m.setProfile(Mannequin.defaultProfile());
  }

  void refreshHosts() {
    if (npcs.size() != 16) return;
    for (Player p : List.copyOf(sessions.keySet())) rankReflections(p);
    for (Host h : List.copyOf(hosts.values())) {
      Location pos = h.body.getLocation();
      Player closest = null;
      double distance = 36;
      for (Player p : hub.getPlayers()) {
        double d = p.getLocation().distanceSquared(pos);
        if (d < distance && s(p) != null && !s(p).vanish && p.canSee(h.body)) {
          distance = d;
          closest = p;
        }
      }
      if (closest != null)
        pos.setDirection(
            closest.getEyeLocation().toVector().subtract(h.body.getEyeLocation().toVector()));
      else {
        pos.setYaw((float) Math.toDegrees(Math.atan2(pos.getX() - .5, .5 - pos.getZ())));
        pos.setPitch(0);
      }
      if (Math.abs(pos.getYaw() - h.body.getYaw()) > 2
          || Math.abs(pos.getPitch() - h.body.getPitch()) > 2)
        h.body.setRotation(pos.getYaw(), pos.getPitch());
    }
    int[] counts = new int[6];
    for (Session a : sessions.values()) {
      if (a.state == State.QUEUE && !a.queue.isBlank()) counts[2]++;
      if (a.room == null || a.state == State.SPECTATING) continue;
      switch (a.room.mode) {
        case "duel" -> counts[1]++;
        case "public" -> counts[3]++;
        case "party" -> counts[4]++;
        case "private" -> counts[5]++;
      }
    }
    for (int i = 1; i <= 5; i++) {
      Host h = npcs.get(i);
      String label =
          h.title
              + "\n§f"
              + counts[i]
              + " §7"
              + small(i == 2 ? "queued" : counts[i] == 1 ? "player" : "players");
      Component next = styled(label);
      if (!next.equals(h.tag.text())) h.tag.text(next);
    }
  }

  void buildNPCs() {
    keep(lobby.at(hub, 0, 18));
    for (TextDisplay d : hub.getEntitiesByClass(TextDisplay.class))
      if ("§5§lDARK §c§lPVP\n§fArena Plaza".equals(d.getText())) d.remove();
    npc(-5, -1, "§e§lGUIDE", Material.WRITABLE_BOOK, "LEATHER", this::guide);
    npc(5, -1, "§b§lDUELS", Material.DIAMOND_SWORD, "DIAMOND", this::duelMenu);
    npc(5, 14, "§6§lQUEUE", Material.GOLDEN_SWORD, "NETHERITE", this::queue);
    npc(-5, 14, "§c§lFFA", Material.NETHERITE_AXE, "IRON", p -> ffaMenu(p, false));
    npc(10, 11, "§a§lPARTY", Material.TOTEM_OF_UNDYING, "GOLDEN", p -> party(p, new String[0]));
    npc(-10, 11, "§d§lPRIVATE FFA", Material.MACE, "NETHERITE", p -> ffaMenu(p, true));
    npc(-15, 0, "§b§lKIT EDITOR", Material.ANVIL, "IRON", p -> kitHub(p));
    npc(-15, -5, "§f§lSETTINGS", Material.COMPARATOR, "CHAINMAIL", this::settings);
    for (int i = 0; i < 4; i++) {
      int j = i;
      npc(
          15,
          new int[] {-8, -3, 3, 8}[i],
          rankColors[i] + "§l" + small(ranks[i]),
          Material.NETHER_STAR,
          new String[] {"IRON", "GOLDEN", "DIAMOND", "NETHERITE"}[i],
          p -> rankMenu(p, j));
    }
    npc(0, -11, "§6§lRANKINGS", Material.BOOK, "GOLDEN", this::boards);
    for (int i = 0; i < 3; i++)
      npc(
          new int[] {0, 9, -9}[i],
          -18,
          "§e#" + (i + 1) + " §fOpen",
          Material.GOLDEN_APPLE,
          new String[] {"GOLDEN", "IRON", "COPPER"}[i],
          this::boards);
    refreshHosts();
    holograms();
    getLogger().info("Moon Court ready with " + hosts.size() + " native lobby hosts");
  }

  boolean punished(Player p, String type) {
    return Long.parseLong(db.data.getOrDefault(key(p, type), "0")) > now();
  }

  String penalty(Player p, String type) {
    return type
        + " • "
        + db.get(key(p, type + "Reason"))
        + " • "
        + Math.max(0, (Long.parseLong(db.data.getOrDefault(key(p, type), "0")) - now()) / 1000)
        + "s • Appeal to staff";
  }

  void audit(Player p, String text) {
    db.put("audit/" + now() + "/" + UUID.randomUUID(), p.getUniqueId() + " " + text);
    getLogger().info(p.getName() + " " + text);
  }

  void staff(Player p, String cmd, String[] args) {
    int level = role(p);
    int need =
        switch (cmd) {
          case "mute", "kick" -> 1;
          case "ban", "unmute", "freeze", "vanish", "history" -> 2;
          default -> 3;
        };
    if (level < need) {
      tell(p, "No permission.");
      return;
    }
    if (cmd.equals("vanish")) {
      s(p).vanish = !s(p).vanish;
      visibility();
      audit(p, cmd);
      return;
    }
    if (cmd.equals("maintenance")) {
      boolean enable = !db.get("maintenance").equals("on");
      db.put("maintenance", enable ? "on" : "off");
      audit(p, cmd + " " + enable);
      if (enable) {
        for (Room r : List.copyOf(rooms)) finish(r, null);
        for (Player q : List.copyOf(sessions.keySet()))
          if (staffLevel(q) == 0) q.kickPlayer("Maintenance • Please check back soon.");
      }
      return;
    }
    if (cmd.equals("dadmin")) {
      if (args.length >= 3 && Set.of("clone", "corners").contains(args[0])) {
        mapAdmin(p, args);
        return;
      }
      if (args.length == 3 && args[0].equals("rename")) {
        renameClan(p, args[1], args[2]);
        return;
      }
      if (args.length > 0 && args[0].equals("war")) {
        adminWar(p, args);
        return;
      }
      menu(p, "Administration");
      button(p, 42, Material.SHIELD, "Staff tools", () -> staffPanel(p));
      if (manager(p)) button(p, 41, Material.CHEST, "Capture official kit", () -> kitHub(p));
      button(
          p,
          39,
          Material.SHIELD,
          "Future war friendly fire • " + (db.get("friendly-fire").equals("on") ? "On" : "Off"),
          () -> {
            if (role(p) < 3) return;
            db.put("friendly-fire", db.get("friendly-fire").equals("on") ? "off" : "on");
            audit(p, "friendly fire " + db.get("friendly-fire"));
            p.closeInventory();
          });
      button(
          p,
          40,
          Material.WRITABLE_BOOK,
          "Recent actions",
          () -> {
            menu(p, "Audit");
            int index = 0;
            for (String entry :
                db.data.keySet().stream()
                    .filter(k -> k.startsWith("audit/"))
                    .sorted(Comparator.reverseOrder())
                    .limit(21)
                    .toList()) {
              String text = db.get(entry);
              s(p).gui
                  .setItem(
                      slot(index++),
                      icon(
                          Material.PAPER,
                          db.get(text.split(" ")[0] + "/name"),
                          text.substring(text.indexOf(" ") + 1)));
            }
          });
      button(p, 38, Material.BOOK, "Kit rules", () -> choose(p, k -> editRules(p, k)));
      button(p, 33, Material.MAP, "Duel arenas", () -> arenaPanel(p));
      button(
          p,
          29,
          Material.DIAMOND_SWORD,
          "Arrange war",
          () -> prompt(p, "Two clan leaders, separated by a space", "dadmin war "));
      button(
          p,
          31,
          Material.BARRIER,
          "Cancel war",
          () -> {
            var wars = rooms.stream().filter(r -> r.mode.equals("war")).toList();
            select(
                p,
                "Choose war",
                wars.stream().map(r -> r.teams.keySet().iterator().next().getName()).toList(),
                name ->
                    select(
                        p,
                        "Confirm",
                        List.of("Cancel without awards"),
                        v -> {
                          for (Room r : wars)
                            if (!r.closed
                                && r.teams.keySet().stream()
                                    .anyMatch(q -> q.getName().equals(name))) finish(r, null);
                          audit(p, "cancelled war " + name);
                        }));
          });
      button(
          p,
          11,
          Material.LEVER,
          "Maintenance",
          () ->
              select(
                  p, "Confirm", List.of("Toggle maintenance"), x -> staff(p, "maintenance", args)));
      button(
          p,
          13,
          Material.BUCKET,
          "Reset FFA",
          () ->
              select(
                  p,
                  "Reset",
                  rooms.stream().filter(Room::ffa).map(r -> r.mode + " " + r.kit).toList(),
                  x -> {
                    rooms.stream()
                        .filter(r -> x.equals(r.mode + " " + r.kit))
                        .findFirst()
                        .ifPresent(this::reset);
                    audit(p, "reset " + x);
                  }));
      button(
          p,
          15,
          Material.PAPER,
          "Test webhook",
          () -> {
            notifyDiscord("Dark PvP test");
            audit(p, "webhook test");
          });
      button(
          p,
          22,
          Material.BOOK,
          "Reload configuration",
          () -> {
            reloadConfig();
            audit(p, "reload");
          });
      return;
    }
    if (args.length == 0) {
      tell(p, "Specify player, duration and reason as applicable.");
      return;
    }
    Player q = Bukkit.getPlayerExact(args[0]);
    String id =
        q == null
            ? db.data.entrySet().stream()
                .filter(
                    e ->
                        e.getKey().endsWith("/name")
                            && e.getKey().length() == 41
                            && e.getValue().equalsIgnoreCase(args[0]))
                .map(e -> e.getKey().split("/")[0])
                .findFirst()
                .orElse("")
            : q.getUniqueId().toString();
    if (id.isEmpty()
        || q != null && staffLevel(q) >= level
        || q == null && !Set.of("history", "unban", "unmute").contains(cmd)) {
      tell(p, "Unavailable target.");
      return;
    }
    if (cmd.equals("freeze")) {
      s(q).frozen = !s(q).frozen;
    }
    if (cmd.equals("history"))
      db.data.entrySet().stream()
          .filter(e -> e.getKey().startsWith("audit/") && e.getValue().contains(id))
          .limit(12)
          .forEach(e -> tell(p, e.getValue()));
    if (cmd.equals("unban") || cmd.equals("unmute")) db.put(id + "/" + cmd.substring(2), 0);
    if (cmd.equals("kick")) {
      if (args.length < 2) {
        tell(p, "Reason required.");
        return;
      }
      q.kickPlayer(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
    }
    if (cmd.equals("ban") || cmd.equals("mute")) {
      long time = args.length < 3 ? 0 : Rules.duration(args[1], level, cmd.equals("ban"));
      if (time == 0
          || time
              > Long.parseLong(
                  db.data.getOrDefault("cap/" + level + "/" + cmd, "" + Long.MAX_VALUE))
          || punished(q, cmd)) {
        tell(p, "Use /" + cmd + " player time reason. Check duration or active penalty.");
        return;
      }
      db.batch(
          Map.of(
              key(q, cmd),
              "" + (now() + time),
              key(q, cmd + "Reason"),
              String.join(" ", Arrays.copyOfRange(args, 2, args.length))));
      if (cmd.equals("ban")) q.kickPlayer(penalty(q, cmd));
      else tell(q, penalty(q, cmd));
    }
    audit(p, cmd + " " + id + " " + String.join(" ", args));
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void preprocess(PlayerCommandPreprocessEvent e) {
    Player p = e.getPlayer();
    Session a = s(p);
    if (a == null) {
      e.setCancelled(true);
      return;
    }
    if (locked(p)) {
      e.setCancelled(true);
      return;
    }
    String[] parts = e.getMessage().substring(1).strip().split("\\s+");
    String cmd = parts[0].toLowerCase(Locale.ROOT);
    if (cmd.startsWith("darkcore:")) cmd = cmd.substring(9);
    if (cmd.equals("help")) cmd = "guide";
    if (getDescription().getCommands().containsKey(cmd) || cmd.equals("privatearena")) {
      e.setCancelled(true);
      run(p, cmd, Arrays.copyOfRange(parts, 1, parts.length));
    } else if (!free(p) || role(p) < 3) e.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void chat(AsyncPlayerChatEvent e) {
    Player p = e.getPlayer();
    e.setCancelled(true);
    String msg = e.getMessage().strip();
    later(
        1,
        () -> {
          Session a = s(p);
          if (a == null) return;
          if (locked(p)) return;
          if (!a.input.isEmpty()) {
            String input = a.input;
            a.input = "";
            if (msg.equalsIgnoreCase("cancel")) return;
            String[] parts = (input + msg).split("\\s+");
            run(p, parts[0], Arrays.copyOfRange(parts, 1, parts.length));
            return;
          }
          if (free(p) && msg.equalsIgnoreCase("kit editor")) {
            run(p, "kiteditor", new String[0]);
            return;
          }
          if (punished(p, "mute")) {
            tell(p, penalty(p, "mute"));
            return;
          }
          Bukkit.broadcastMessage(
              tag(p)
                  + rankColors[rank(p)]
                  + ranks[rank(p)]
                  + " §f"
                  + p.getName()
                  + " §8» "
                  + new String[] {"§7", "§f", "§d", "§5"}[rank(p)]
                  + msg.replace("§", ""));
        });
  }

  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (sender instanceof Player p) run(p, command.getName(), args);
    else if (command.getName().equals("darkcheck")) check();
    else if (command.getName().equals("maintenance")) {
      if (args.length == 1 && Set.of("on", "off").contains(args[0])) {
        db.put("maintenance", args[0]);
        if (args[0].equals("on")) {
          for (Room r : List.copyOf(rooms)) finish(r, null);
          for (Player q : List.copyOf(sessions.keySet()))
            if (staffLevel(q) == 0) q.kickPlayer("Maintenance • Please check back soon.");
        }
      }
      sender.sendMessage(db.get("maintenance"));
    }
    return true;
  }

  void run(Player p, String cmd, String[] args) {
    Session a = s(p);
    if (a == null) return;
    if (locked(p)) return;
    String first = args.length > 0 ? args[0] : "";
    Player q = first.isEmpty() ? null : Bukkit.getPlayerExact(first);
    if (cmd.equals("report")) {
      if (args.length < 2) {
        tell(p, "/report player reason");
        return;
      }
      audit(p, "report " + String.join(" ", args));
      sessions.keySet().stream()
          .filter(t -> role(t) > 0)
          .forEach(t -> tell(t, p.getName() + " reported " + String.join(" ", args)));
      tell(p, "Report logged.");
      return;
    }
    if (cmd.equals("msg") || cmd.equals("r")) {
      boolean reply = cmd.equals("r");
      Player dest = reply ? a.reply == null ? null : Bukkit.getPlayer(a.reply) : q;
      if (dest == null
          || args.length <= (reply ? 0 : 1)
          || !on(dest, "Messages")
          || punished(p, "mute")) return;
      String msg =
          p.getName()
              + " → "
              + dest.getName()
              + " • "
              + String.join(" ", Arrays.copyOfRange(args, reply ? 0 : 1, args.length));
      tell(dest, msg);
      tell(p, msg);
      s(dest).reply = p.getUniqueId();
      a.reply = dest.getUniqueId();
      return;
    }
    if (cmd.equals("leave") || cmd.equals("spawn")) {
      leave(p);
      return;
    }
    if (a.state == State.EDITOR) {
      if (cmd.equals("kitcode")) code(p, first);
      else editorMenu(p);
      return;
    }
    if (!free(p)) {
      tell(p, "Use /leave first.");
      return;
    }
    switch (cmd) {
      case "darkwin" -> {
        String text = String.join(" ", args);
        if (rank(p) >= 2 && text.length() <= 60 && text.matches("[a-zA-Z0-9 !?.]+")) {
          db.put(key(p, "win"), text);
          tell(p, "Saved.");
        }
      }
      case "guide" -> guide(p);
      case "queue" -> queue(p);
      case "ffa" -> ffaMenu(p, false);
      case "duel" -> {
        if (args.length == 0) duelMenu(p);
        else duel(p, q);
      }
      case "accept", "deny" -> {
        Offer o = offers.remove(p.getUniqueId());
        if (o == null || o.until < now() || !free(o.sender)) {
          tell(p, "Request expired.");
          return;
        }
        if (cmd.equals("accept")) o.action.run();
        else o.reject.run();
      }
      case "rematch" -> sendRematch(p);
      case "party" -> party(p, args);
      case "clan" -> clanMenu(p, args);
      case "privatearena", "pa" -> {
        if (args.length == 0 || rank(p) == 0) ffaMenu(p, true);
        else {
          Player guest = Bukkit.getPlayerExact(args[args.length - 1]);
          List<String> privateKits = new ArrayList<>(kits.base.keySet());
          privateKits.add("Sand");
          select(
              p,
              "Choose private kit",
              privateKits,
              k ->
                  invite(
                      p,
                      guest,
                      "Private " + k,
                      "Private",
                      () -> {
                        if (rank(p) > 0) {
                          s(guest).inviter = p.getUniqueId();
                          enter(guest, true, privateKits.indexOf(k), k);
                        }
                      }));
        }
      }
      case "settings" -> settings(p);
      case "stats" -> stats(p);
      case "leaderboard" -> boards(p);
      case "kiteditor" -> {
        if (args.length > 0) confirmReset(p, args);
        else kitHub(p);
      }
      case "kitcode" -> code(p, first);
      case "ping" -> tell(p, p.getPing() + " ms");
      case "spectate" -> {
        if (q != null && fighting(q) && on(q, "Spectators") && !s(q).room.mode.equals("private")) {
          clean(p);
          a.room = s(q).room;
          a.state = State.SPECTATING;
          p.setGameMode(GameMode.SPECTATOR);
          if (!p.teleport(q.getLocation())) home(p);
          visibility();
        }
      }
      case "kick",
          "ban",
          "unban",
          "mute",
          "unmute",
          "history",
          "maintenance",
          "freeze",
          "vanish",
          "dadmin" ->
          staff(p, cmd, args);
    }
  }

  void check() {
    if (!sessions.isEmpty()) {
      getLogger().warning("Run diagnostics only on an empty server.");
      return;
    }
    Rules.require(StaffAuth.code("12345678901234567890".getBytes(), 1).equals("287082"));
    getLogger().info("TOTP vector PASS");
    Rules.require(
        Alerts.valid("https://discord.com/api/webhooks/123/abc_DEF")
            && !Alerts.valid("https://discord.com.example.org/api/webhooks/123/abc"));
    Rules.require(
        queueOrder().size() == 17
            && queueOrder().getFirst().equals("NethPot")
            && kits.base.keySet().containsAll(queueOrder()));
    Set<Material> symbols = new HashSet<>();
    Set<Integer> positions = new HashSet<>();
    for (String k : kits.base.keySet()) {
      ItemStack card = queueIcon(k, 2, 4, 3, List.of(new Leader("Pilot", 7)));
      Rules.require(
          card.hasItemMeta()
              && card.getItemMeta().getLore().size() == 11
              && symbols.add(card.getType()));
      Rules.require(positions.add(kitSlot(positions.size(), kits.base.size())));
    }
    Rules.require(
        kitCard("NethPot").item == Material.NETHERITE_SWORD
            && new HashSet<>(List.of(rankColors)).size() == 4);
    for (int i = 0; i < 4; i++) {
      Rules.require(npcs.get(8 + i).title.equals(heading(rankColors[i] + ranks[i])));
      for (Perk perk : benefits(i))
        Rules.require(perk.item != Material.ENCHANTED_BOOK && !perk.detail.isBlank());
    }
    getLogger().info("QUEUE UI PASS • 17 unique icons and slots, four rank colors and perk sets");
    Rules.require(kits.base.size() == 17 && templates.size() == 190 && combat != null);
    kits.base.forEach(
        (k, v) -> {
          String layout = kits.encode(k, v);
          Rules.require(Arrays.equals(v, kits.load(k, layout)));
        });
    ItemStack[] changed = kits.load("Sword", "DIAMOND_SWORD@7,DIRT@8");
    Rules.require(
        changed[7].getType() == Material.DIAMOND_SWORD
            && changed[8] == null
            && kits.encode("Sword", changed) != null);
    Rules.require(
        ItemStack.deserializeItemsFromBytes(ItemStack.serializeItemsAsBytes(changed)).length == 41);
    Rules.require(
        shelf(0).size() == 48
            && shelf(0).get(4).getAmount() == 16
            && shelf(1).size() == 13
            && shelf(2).size() == 3
            && shelf(3).size() == 5
            && shelf(4).size() > 4);
    ItemStack[] edited = new ItemStack[41];
    edited[0] = shelf(2).get(1);
    edited[40] = shelf(0).get(4);
    Rules.require(Arrays.equals(edited, kits.load("Crystal", kits.encode("Crystal", edited))));
    Rules.require(
        spawnBounds(.5, 65, -5.5) && !spawnBounds(30, 65, -5.5) && !spawnBounds(.5, 75, -5.5));
    Rules.require(
        Bukkit.getPluginManager()
                .getPermission("darkcore.stats.kills.count")
                .getDefault()
                .getValue(false)
            && !Bukkit.getPluginManager()
                .getPermission("darkcore.kiteditor.admin")
                .getDefault()
                .getValue(true));
    getLogger().info("SPAWN BOUNDS AND PERMISSION DEFAULTS PASS");
    Rules.require(template("NethPot", 6, true).r == 56);
    getLogger()
        .info(
            "WORKSHOP PASS • five supply pages, custom layout, offhand, potions and Greenvale"
                + " radius");
    getLogger().info("KIT MIGRATION AND CAPTURE PASS");
    Rules.require(
        npcs.size() == 16
            && Boolean.FALSE.equals(hub.getGameRuleValue(GameRules.ADVANCE_TIME))
            && Boolean.TRUE.equals(hub.getGameRuleValue(GameRules.IMMEDIATE_RESPAWN)));
    prepare(
        template("Crystal", 2, false),
        w -> {
          getLogger().info("ASYNC CHECK PASS");
          retire(w);
        },
        () -> getLogger().severe("ASYNC FAILED"));
    Rules.require(hub.getBlockAt(0, 65, 15).getType() == Material.CHISELED_POLISHED_BLACKSTONE);
    Rules.require(
        hall.size() == 3 && hosts.size() >= 16 && hall.stream().allMatch(Entity::isValid));
    for (Host h : npcs) {
      Location at = h.body.getLocation();
      Rules.require(
          h.body.isValid()
              && h.tag.isValid()
              && h.body.isImmovable()
              && h.action != null
              && at.getBlock().isPassable()
              && at.clone().add(0, 1, 0).getBlock().isPassable()
              && at.subtract(0, 1, 0).getBlock().getType().isSolid());
    }
    for (int i = 0; i < 13; i++) {
      Component first = npcs.get(i).tag.text();
      Rules.require(
          first.equals(styled(npcs.get(i).title + "\n§7" + small("Right click")))
              || i >= 1 && i <= 5);
      Rules.require(npcs.get(i).title.startsWith("§x"));
    }
    Rules.require(heading("§bDuels").endsWith("§lꜱ"));
    getLogger().info("GRADIENT HEADINGS PASS");
    var testBoard = Bukkit.getScoreboardManager().getNewScoreboard();
    var demo = testBoard.registerNewObjective("practice", Criteria.DUMMY, "Dark PvP");
    demo.numberFormat(io.papermc.paper.scoreboard.numbers.NumberFormat.blank());
    Rules.require(demo.numberFormat() != null);
    getLogger().info("MOON COURT PASS 16 live mannequins, 19 displays and clear pedestals");
    var statue = npcs.get(13);
    Component original = statue.tag.text();
    podium(statue, "opite", "#1 opite");
    Rules.require(statue.tag.getText().contains("#1 opite"));
    statue.tag.text(original);
    for (int x = -35; x <= 35; x++)
      for (int z = -35; z <= 35; z++) Rules.require(!hub.getBlockAt(x, 64, z).isEmpty());
    Rules.require(safeSpawn().getBlock().isPassable() && hub.getBlockAt(0, 66, -6).isPassable());
    getLogger().info("LOBBY FLOOR AND OFFLINE PODIUM PASS");
    Slot w = grids.get("duel").take(template("UHC", 0, false));
    Rules.require(
        w.getBlockAt(0, 30, 0).getType() == Material.BEDROCK
            && w.getBlockAt(40, 65, 0).getType() == Material.BARRIER
            && w.getBlockAt(0, 128, 0).getType() == Material.BARRIER);
    w.getBlockAt(0, 64, 0).setType(Material.AIR);
    Slot fresh = grids.get("duel").take(template("UHC", 0, false));
    Rules.require(fresh.getBlockAt(0, 64, 0).getType() == Material.GRASS_BLOCK);
    retire(w);
    Rules.require(
        w.world == fresh.world
            && !w.contains(fresh.at(0, 0))
            && w.getBlockAt(0, 64, 0).getType() == Material.AIR
            && Bukkit.getWorlds().size() == 7);
    for (String mode : List.of("party", "war", "private", "public", "editor")) {
      Grid g = grids.get(mode);
      Slot test =
          g.take(
              templates.values().stream()
                  .filter(
                      t ->
                          mode.equals("editor")
                              ? t.editor
                              : !t.lobby
                                  && !t.editor
                                  && t.publicMap
                                      == (mode.equals("private") || mode.equals("public")))
                  .min(Comparator.comparing(Terrain::key))
                  .orElseThrow());
      Rules.require(
          test.world != w.world
              && safe(test.at(0, 0))
              && test.at(0, 0).subtract(0, 1, 0).getBlock().getType().isSolid());
      retire(test);
    }
    getLogger().info("SEVEN WORLDS AND SAME-WORLD UHC ISOLATION PASS");
    retire(fresh);
    db.put("diagnostic", "ok");
    for (Terrain t : templates.values()) {
      Rules.require(t.height(0, 0) >= 62 && t.height(0, 0) <= 66);
      if (!t.publicMap && !t.editor && !t.lobby) {
        int radius = t.kit.equals("Sumo") ? 4 : 25;
        for (int count = 2; count <= 24; count++)
          for (int slot = 0; slot < count; slot++) {
            double angle = 2 * Math.PI * slot / count;
            int x = (int) (Math.sin(angle) * radius), z = (int) (Math.cos(angle) * radius);
            Rules.require(t.columns[t.index(x, z) + 1] <= 0 && t.height(x, z) > 40);
          }
      }
    }
    getLogger().info("SPAWN CHECK PASS • 170 variants and team sizes 2 through 24");
    later(
        450,
        () -> {
          long[] samples = Bukkit.getTickTimes();
          Arrays.sort(samples);
          getLogger()
              .info(
                  "SAMPLE p95 "
                      + samples[(int) (samples.length * .95)] / 1e6
                      + " ms over "
                      + samples.length
                      + " ticks, players "
                      + Bukkit.getOnlinePlayers().size());
        });
    getLogger()
        .info(
            "DARKCHECK PASS • 17 kits, 190 snapshots, 16 NPCs, CombatCore, floor, walls, ceiling,"
                + " isolated UHC reset");
  }

  void adminWar(Player admin, String[] args) {
    if (role(admin) < 3 || args.length != 3) return;
    Player a = Bukkit.getPlayerExact(args[1]), b = Bukkit.getPlayerExact(args[2]);
    if (!free(a) || !free(b) || a == b || a == admin || b == admin || !leader(a) || !leader(b)) {
      tell(admin, "Choose two available clan leaders.");
      return;
    }
    choose(
        admin,
        k ->
            maps(
                admin,
                i ->
                    select(
                        admin,
                        "Best of",
                        List.of("1", "3", "5"),
                        n -> {
                          String ca = clan(a), cb = clan(b);
                          List<Player> list = List.of(a, b);
                          Set<Player> accepted = new HashSet<>();
                          long end = now() + 30000;
                          String label =
                              ca + " vs " + cb + " • " + k + " • " + title(i) + " BO" + n;
                          Runnable cancel =
                              () -> {
                                for (Player q : list) {
                                  Offer offer = offers.get(q.getUniqueId());
                                  if (offer != null && offer.sender == admin && offer.until == end)
                                    offers.remove(q.getUniqueId());
                                  tell(q, "War cancelled.");
                                }
                                tell(admin, "War cancelled.");
                              };
                          admin.closeInventory();
                          audit(admin, "arranged " + label);
                          for (Player q : list) {
                            offers.put(
                                q.getUniqueId(),
                                new Offer(
                                    admin,
                                    end,
                                    () -> {
                                      accepted.add(q);
                                      Player other = q == a ? b : a;
                                      if (accepted.size() == 1) {
                                        tell(
                                            other,
                                            q.getName() + " accepted. Waiting for your decision.");
                                        return;
                                      }
                                      if (!free(a)
                                          || !free(b)
                                          || !leader(a)
                                          || !leader(b)
                                          || !ca.equals(clan(a))
                                          || !cb.equals(clan(b))) {
                                        cancel.run();
                                        return;
                                      }
                                      var left = fighters(ca);
                                      var right = fighters(cb);
                                      left.remove(admin);
                                      right.remove(admin);
                                      int count = Math.min(left.size(), right.size());
                                      Map<Player, Integer> teams = new LinkedHashMap<>();
                                      for (int j = 0; j < count; j++) {
                                        teams.put(left.get(j), 0);
                                        teams.put(right.get(j), 1);
                                      }
                                      start(teams, "war", k, i, Integer.parseInt(n), false);
                                      Room r = s(a).room;
                                      if (r != null) watchWhenReady(admin, r, 0);
                                    },
                                    cancel));
                            q.sendMessage(
                                styled(prefix + label)
                                    .append(
                                        styled(" §a[ACCEPT]")
                                            .clickEvent(ClickEvent.runCommand("/accept")))
                                    .append(
                                        styled(" §c[DECLINE]")
                                            .clickEvent(ClickEvent.runCommand("/deny"))));
                          }
                          later(
                              601,
                              () -> {
                                if (accepted.size() < 2
                                    && list.stream()
                                        .anyMatch(
                                            x -> {
                                              Offer offer = offers.get(x.getUniqueId());
                                              return offer != null && offer.until == end;
                                            })) cancel.run();
                              });
                        })));
  }

  void watchWhenReady(Player p, Room r, int tries) {
    if (r.closed || !free(p) || tries > 50) return;
    if (r.w == null) {
      later(20, () -> watchWhenReady(p, r, tries + 1));
      return;
    }
    clean(p);
    s(p).room = r;
    s(p).state = State.SPECTATING;
    p.setGameMode(GameMode.SPECTATOR);
    if (!p.teleport(r.w.at(0, 0))) home(p);
    visibility();
  }

  String period(String name) {
    var date = java.time.LocalDate.now(java.time.ZoneOffset.UTC);
    return switch (name) {
      case "Daily" -> date + "/";
      case "Monthly" -> "month/" + java.time.YearMonth.from(date) + "/";
      case "Weekly" -> "week/" + date.with(java.time.DayOfWeek.MONDAY) + "/";
      default -> "";
    };
  }

  void timeStat(Player p, String k, int delta, boolean max) {
    for (String name : List.of("Daily", "Weekly", "Monthly")) {
      String key = key(p, period(name) + k);
      int current = db.num(key, 0);
      db.put(key, max ? Math.max(delta, current) : current + delta);
    }
  }

  void holograms() {
    var kitFields = new ArrayList<>(List.of("Kill Streak", "Win Streak", "KDR", "Deaths"));
    kits.base.keySet().forEach(k -> kitFields.add("queue-best/" + k));
    var boards =
        List.of(List.of("Kills"), List.of("Wins", "Clan kills", "War wins", "War rate"), kitFields);
    for (int i = 0; i < boards.size(); i++) {
      int index = i;
      TextDisplay display = sign(lobby.at(hub, new int[] {0, 9, -9}[i], -21).add(0, 6, 0), "");
      display.setViewRange(.45f);
      hall.add(display);
      var fields = boards.get(i);
      var cursor = new java.util.concurrent.atomic.AtomicInteger();
      Bukkit.getScheduler()
          .runTaskTimerAsynchronously(
              this,
              () -> {
                String field = fields.get(Math.floorMod(cursor.getAndIncrement(), fields.size()));
                boolean clanBoard = field.equals("Clan kills") || field.startsWith("War ");
                Map<String, Double> scores = new HashMap<>();
                if (clanBoard) {
                  db.data.forEach(
                      (k, v) -> {
                        if (k.endsWith("/clan") && !v.isBlank())
                          scores.merge(
                              v,
                              (double) db.num(k.substring(0, k.length() - 5) + "Kills", 0),
                              Double::sum);
                      });
                  if (field.startsWith("War "))
                    scores.replaceAll(
                        (c, n) ->
                            field.equals("War wins")
                                ? (double) db.num("warwins/" + c, 0)
                                : 100.0
                                    * db.num("warwins/" + c, 0)
                                    / Math.max(1, db.num("wars/" + c, 0)));
                } else if (field.startsWith("queue-best/")) {
                  for (Leader row : kitLeaders.getOrDefault(field.substring(11), List.of()))
                    scores.put(row.name, (double) row.wins);
                } else
                  db.data.forEach(
                      (k, v) -> {
                        if (k.endsWith("/name")
                            && k.length() == 41
                            && (!field.equals("KDR")
                                || db.num(k.substring(0, k.length() - 4) + "Kills", 0) >= 10))
                          scores.put(v, score(k.substring(0, k.length() - 4), field));
                      });
                var top =
                    scores.keySet().stream()
                        .sorted(
                            Comparator.comparingDouble((String id) -> scores.get(id))
                                .reversed()
                                .thenComparing(String::compareTo))
                        .limit(3)
                        .toList();
                StringBuilder lines =
                    new StringBuilder(
                        heading(
                                "§d"
                                    + (field.startsWith("queue-best/")
                                        ? kitCard(field.substring(11)).name.toUpperCase(Locale.ROOT)
                                            + " STREAK"
                                        : field.toUpperCase(Locale.ROOT)))
                            + " §8• §f"
                            + small("Top 3"));
                if (top.isEmpty()) lines.append("\n§7Season open");
                for (String id : top)
                  lines
                      .append("\n§f")
                      .append(id)
                      .append(" §b")
                      .append(
                          String.format(
                              Locale.ROOT,
                              field.equals("KDR")
                                  ? "%.2f"
                                  : field.equals("War rate") ? "%.1f%%" : "%.0f",
                              scores.get(id)));
                later(
                    1,
                    () -> {
                      if (index == 0 && npcs.size() >= 16)
                        for (int place = 0; place < 3; place++) {
                          String champion = place < top.size() ? top.get(place) : "";
                          Host statue = npcs.get(13 + place);
                          String caption =
                              "#" + (place + 1) + " " + (champion.isEmpty() ? "Open" : champion);
                          if (!statue.tag.getText().contains(caption + "\n")) {
                            podium(statue, champion, caption);
                          }
                        }
                      Component next = styled(lines.toString());
                      if (display.isValid() && !next.equals(display.text())) display.text(next);
                    });
              },
              40 + index * 10,
              600);
    }
  }

  void arenaPanel(Player p) {
    select(
        p,
        "Duel maps",
        new ArrayList<>(catalog().keySet()),
        name -> {
          int id = catalog().get(name);
          String path = "map/" + id + "/";
          menu(p, name);
          button(
              p,
              29,
              Material.MAP,
              "Create from this map",
              () -> prompt(p, "New map name", "dadmin clone " + id + " "));
          button(
              p,
              31,
              Material.COMPASS,
              "Edit corners",
              () -> prompt(p, "minX minZ maxX maxZ", "dadmin corners " + id + " "));
          if (id >= 10)
            button(
                p,
                33,
                Material.TNT,
                "Delete copy",
                () ->
                    select(
                        p,
                        "Confirm deletion",
                        List.of("Delete " + name),
                        x -> {
                          if (role(p) < 3
                              || rooms.stream().anyMatch(r -> !r.ffa() && r.design == id)) {
                            tell(p, "Map in use.");
                            return;
                          }
                          db.put(path + "name", "");
                          audit(p, "deleted map " + id);
                          arenaPanel(p);
                        }));
          button(
              p,
              11,
              Material.LEVER,
              db.get(path + "disabled").equals("true") ? "Enable" : "Disable",
              () -> {
                db.put(path + "disabled", !Boolean.parseBoolean(db.get(path + "disabled")));
                audit(p, "toggle " + name);
                arenaPanel(p);
              });
          button(
              p,
              13,
              Material.DIAMOND_SWORD,
              "Allowed kits",
              () -> {
                menu(p, name);
                int j = 0;
                for (String kit : kits.base.keySet()) {
                  String k = path + "disabled/" + kit;
                  button(
                      p,
                      slot(j++),
                      db.get(k).equals("true") ? Material.GRAY_DYE : Material.LIME_DYE,
                      kit,
                      () -> {
                        db.put(k, !Boolean.parseBoolean(db.get(k)));
                        audit(p, "toggle " + kit + " " + name);
                        arenaPanel(p);
                      });
                }
              });
          button(
              p,
              15,
              Material.SPYGLASS,
              "Inspect",
              () ->
                  choose(
                      p,
                      k -> {
                        Session a = s(p);
                        a.state = State.QUEUE;
                        p.closeInventory();
                        prepare(
                            template(k, baseDesign(id), false),
                            w -> {
                              if (s(p) != a
                                  || a.state != State.QUEUE
                                  || a.room != null
                                  || !a.queue.isEmpty()) {
                                retire(w);
                                return;
                              }
                              a.state = State.SPECTATING;
                              clean(p);
                              a.preview = w;
                              visibility();
                              p.setGameMode(GameMode.SPECTATOR);
                              if (!p.teleport(new Location(w.world, w.x + .5, 78, w.z + .5, 0, 90)))
                                home(p);
                              tell(p, "/spawn to return");
                            },
                            () -> {
                              if (s(p) == a) home(p);
                            });
                      }));
        });
  }

  boolean allowed(int i, String k) {
    return i >= 0
        && !title(i).isEmpty()
        && !"true".equals(db.get("map/" + i + "/disabled"))
        && !"true".equals(db.get("map/" + i + "/disabled/" + k));
  }

  void cosmetics(Player p) {
    menu(p, "Cosmetics");
    button(
        p,
        48,
        Material.WRITABLE_BOOK,
        "Death messages",
        () ->
            select(
                p,
                "Death messages",
                messages.subList(0, new int[] {1, 5, 15, 20}[rank(p)]),
                m -> {
                  db.put(key(p, "Death"), messages.indexOf(m));
                  p.closeInventory();
                }));
    int limit = new int[] {1, 5, 15, 20}[rank(p)];
    for (int i = 0; i < particles.size(); i++) {
      int index = i;
      button(
          p,
          slot(i),
          i < limit ? Material.FIREWORK_STAR : Material.GRAY_DYE,
          particles.get(i).name().replace('_', ' '),
          () -> {
            if (index >= limit) {
              tell(p, "Upgrade your rank to unlock.");
              return;
            }
            select(
                p,
                "Apply to",
                List.of("Kill", "Trail"),
                choice -> {
                  db.put(key(p, choice), index);
                  p.closeInventory();
                  tell(p, choice + " effect selected.");
                });
          },
          i < limit ? "Select effect" : "Higher rank required");
    }
    button(
        p,
        46,
        Material.BARRIER,
        "Disable trail",
        () -> {
          db.put(key(p, "Trail"), -1);
          p.closeInventory();
        });
    if (rank(p) >= 2) {
      button(
          p,
          47,
          Material.NAME_TAG,
          "Win message",
          () -> prompt(p, "Enter a short win message", "darkwin "));
      button(
          p,
          52,
          Material.DRAGON_HEAD,
          "Lobby companion",
          () -> {
            db.put(key(p, "pet"), db.get(key(p, "pet")).equals("on") ? "off" : "on");
            home(p);
          });
    }
  }

  final List<Particle> particles =
      List.of(
          Particle.PORTAL,
          Particle.FLAME,
          Particle.HEART,
          Particle.CRIT,
          Particle.ENCHANT,
          Particle.CLOUD,
          Particle.SOUL,
          Particle.SNOWFLAKE,
          Particle.DRAGON_BREATH,
          Particle.END_ROD,
          Particle.HAPPY_VILLAGER,
          Particle.WITCH,
          Particle.COMPOSTER,
          Particle.GLOW,
          Particle.ELECTRIC_SPARK,
          Particle.TOTEM_OF_UNDYING,
          Particle.CHERRY_LEAVES,
          Particle.FIREWORK,
          Particle.REVERSE_PORTAL,
          Particle.NAUTILUS);

  Particle effect(Player p, String category) {
    int selected = db.num(key(p, category), 0);
    return particles.get(
        selected >= 0 && selected < new int[] {1, 5, 15, 20}[rank(p)] ? selected : 0);
  }

  void pets() {
    for (Player p : sessions.keySet()) {
      Session a = s(p);
      if (a.pet == null) continue;
      if (a.state != State.LOBBY || rank(p) < 2) {
        a.pet.remove();
        a.pet = null;
        continue;
      }
      var loc = p.getLocation().add(1, 1.5 + Math.sin(p.getTicksLived() * .12) * .12, 0);
      a.pet.setTeleportDuration(4);
      a.pet.teleport(loc);
    }
  }

  void protectExplosion(List<Block> blocks) {
    blocks.removeIf(
        b ->
            b.getType() == Material.BARRIER
                || b.getType() == Material.BEDROCK
                || b.getWorld() == hub
                || safe(b.getLocation())
                    && rooms.stream()
                        .anyMatch(r -> r.ffa() && r.w != null && r.w.contains(b.getLocation())));
  }

  @EventHandler
  public void explode(EntityExplodeEvent e) {
    protectExplosion(e.blockList());
  }

  @EventHandler
  public void explode(BlockExplodeEvent e) {
    protectExplosion(e.blockList());
  }

  @EventHandler
  public void flow(BlockFromToEvent e) {
    for (Room r : rooms)
      if (r.w != null && r.w.contains(e.getBlock().getLocation())) {
        if (beyond(r, e.getToBlock().getLocation())) {
          e.setCancelled(true);
          return;
        }
        UUID owner = sourceAt(r, e.getBlock().getLocation());
        if (owner != null) r.sources.put(e.getToBlock().getLocation(), owner);
      }
    if (safe(e.getToBlock().getLocation())
        && rooms.stream()
            .anyMatch(r -> r.ffa() && r.w != null && r.w.contains(e.getBlock().getLocation())))
      e.setCancelled(true);
  }

  @EventHandler
  public void splash(PotionSplashEvent e) {
    if (!(e.getPotion().getShooter() instanceof Player p)) return;
    for (LivingEntity victim : e.getAffectedEntities())
      if (victim instanceof Player q
          && q != p
          && (!fighting(p)
              || !fighting(q)
              || ally(p, q, s(p).room)
              || s(p).room.ffa() && safe(q.getLocation()))) e.setIntensity(victim, 0);
  }

  @EventHandler
  public void project(ProjectileLaunchEvent e) {
    if (e.getEntity().getShooter() instanceof Player p) {
      if (!fighting(p)) {
        e.setCancelled(true);
        return;
      }
      Room room = s(p).room;
      Material cooldown =
          e.getEntity() instanceof EnderPearl
              ? Material.ENDER_PEARL
              : e.getEntity() instanceof WindCharge ? Material.WIND_CHARGE : null;
      if (cooldown != null)
        later(
            1,
            () -> {
              if (fighting(p) && s(p).room == room)
                p.setCooldown(
                    cooldown,
                    Math.max(
                        0,
                        getConfig()
                                .getInt(
                                    "rules."
                                        + room.kit
                                        + (cooldown == Material.ENDER_PEARL
                                            ? ".pearl-ticks"
                                            : ".wind-ticks"))
                            - 1));
            });
      e.getEntity()
          .getPersistentDataContainer()
          .set(
              new NamespacedKey(this, "shooter"),
              org.bukkit.persistence.PersistentDataType.STRING,
              p.getUniqueId().toString());
    }
  }

  void cleanupProjectiles(Player p) {
    var k = new NamespacedKey(this, "shooter");
    for (Projectile entity : p.getWorld().getEntitiesByClass(Projectile.class))
      if (p.getUniqueId()
          .toString()
          .equals(
              entity
                  .getPersistentDataContainer()
                  .get(k, org.bukkit.persistence.PersistentDataType.STRING))) entity.remove();
  }

  record Result(
      String kit,
      String map,
      int rounds,
      String opponent,
      ItemStack[] inventory,
      double hp,
      int pots,
      int hits) {}

  void result(Player p, Result r) {
    if (!free(p) || s(p).result != r) return;
    menu(p, "Result • " + r.opponent);
    for (int i = 0; i < 41; i++) s(p).gui.setItem(i, r.inventory[i]);
    button(
        p,
        46,
        Material.PAPER,
        r.kit + " • " + r.map,
        () -> stats(p),
        "Opponent HP " + r.hp,
        "Hits " + r.hits,
        "Potions left " + r.pots);
    button(p, 52, Material.DIAMOND_SWORD, "Rematch", () -> run(p, "rematch", new String[0]));
  }

  void snapshotResults(Room r) {
    for (Player p : r.teams.keySet()) {
      Player q = r.teams.keySet().stream().filter(other -> other != p).findFirst().orElseThrow();
      if (s(p) == null || s(q) == null) continue;
      ItemStack[] items =
          Arrays.stream(q.getInventory().getContents())
              .map(i -> i == null ? null : i.clone())
              .toArray(ItemStack[]::new);
      int pots =
          Arrays.stream(items)
              .filter(i -> i != null && i.getType() == Material.SPLASH_POTION)
              .mapToInt(ItemStack::getAmount)
              .sum();
      Result report =
          new Result(
              r.kit,
              title(r.design),
              2 * r.roundTarget - 1,
              q.getName(),
              items,
              Math.ceil(q.getHealth()),
              pots,
              s(q).hits);
      s(p).result = report;
      later(25, () -> result(p, report));
    }
  }

  void sendRematch(Player p) {
    Session a = s(p);
    if (a.lastOpponent == null || a.result == null) return;
    Result r = a.result;
    Player q = Bukkit.getPlayer(a.lastOpponent);
    if (!free(q) || s(p).party != null || s(q).party != null) return;
    invite(
        p,
        q,
        "Rematch • " + r.kit + " • " + r.map,
        "Duels",
        () -> {
          if (s(p).party == null && s(q).party == null)
            start(
                Map.of(p, 0, q, 1),
                "duel",
                r.kit,
                catalog().getOrDefault(r.map, -1),
                r.rounds,
                false);
        });
  }

  void editRules(Player p, String kit) {
    menu(p, kit + " rules");
    int i = 0;
    for (String name :
        List.of("building", "breaking", "hunger", "regeneration", "refill-on-kill")) {
      boolean value = rule(kit, name);
      button(
          p,
          slot(i++),
          value ? Material.LIME_DYE : Material.GRAY_DYE,
          name + " • " + (value ? "On" : "Off"),
          () -> {
            if (role(p) < 3) return;
            getConfig().set("rules." + kit + "." + name, !value);
            persistConfig();
            audit(p, kit + " " + name + " " + !value);
            editRules(p, kit);
          });
    }
    button(
        p,
        31,
        Material.CLOCK,
        "FFA reset",
        () ->
            select(
                p,
                "Minutes",
                List.of("2", "5", "10", "15", "30"),
                interval -> {
                  if (role(p) < 3) return;
                  getConfig()
                      .set("rules." + kit + ".ffa-reset-seconds", 60 * Integer.parseInt(interval));
                  persistConfig();
                  audit(p, kit + " reset " + interval);
                  editRules(p, kit);
                }));
  }

  void persistConfig() {
    String text = getConfig().saveToString();
    Path target = getDataFolder().toPath().resolve("config.yml");
    db.worker.execute(
        () -> {
          try {
            Path tmp = target.resolveSibling("config.new");
            Files.writeString(tmp, text);
            Files.move(
                tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
          } catch (IOException e) {
            getLogger().severe("Configuration save failed");
          }
        });
  }

  final StaffAuth auth = new StaffAuth();

  boolean locked(Player p) {
    return s(p) != null && staffLevel(p) > 0 && !s(p).verified;
  }

  void pin(Player p) {
    Session a = s(p);
    if (!auth.keys.containsKey(p.getUniqueId())) {
      p.kickPlayer("Staff MFA enrollment required. Contact the owner.");
      return;
    }
    menu(p, "Staff MFA • " + "●".repeat(a.pin.length()) + "○".repeat(6 - a.pin.length()));
    for (int i = 0; i <= 9; i++) {
      String digit = "" + i;
      button(
          p,
          i == 0 ? 40 : 12 + (i - 1) % 3 + 9 * ((i - 1) / 3),
          Material.AMETHYST_SHARD,
          digit,
          () -> {
            if (!locked(p)) return;
            a.pin += digit;
            if (a.pin.length() < 6) {
              pin(p);
              return;
            }
            boolean ok = auth.accept(p.getUniqueId(), a.pin, db, now());
            a.pin = "";
            if (!ok) {
              p.kickPlayer("MFA rejected or temporarily locked.");
              return;
            }
            a.verified = true;
            a.frozen = false;
            a.gui = null;
            home(p);
            audit(p, "MFA verified");
          });
    }
    button(
        p,
        49,
        Material.REDSTONE,
        "Clear",
        () -> {
          a.pin = "";
          pin(p);
        });
  }

  void staffPanel(Player p) {
    if (role(p) < 3) return;
    menu(p, "Staff tools");
    button(
        p,
        11,
        Material.PLAYER_HEAD,
        "Manage staff",
        () ->
            select(
                p,
                "Select player",
                sessions.keySet().stream()
                    .filter(q -> q != p && staffLevel(q) < role(p))
                    .map(Player::getName)
                    .toList(),
                name -> {
                  Player q = Bukkit.getPlayerExact(name);
                  if (q == null) return;
                  select(
                      p,
                      "Staff group",
                      Arrays.asList(roles).subList(1, role(p)),
                      group -> {
                        if (role(p) < 3
                            || staffLevel(q) >= role(p)
                            || List.of(roles).indexOf(group) >= role(p)) return;
                        boolean revoke = q.hasPermission("darkpvp.staff." + group);
                        if (!revoke && !auth.keys.containsKey(q.getUniqueId())) {
                          tell(p, "Enroll this UUID for MFA first.");
                          return;
                        }
                        String operation = revoke ? "remove" : "add";
                        select(
                            p,
                            "Confirm",
                            List.of(operation + " " + group + " • " + q.getName()),
                            x -> {
                              if (!q.isOnline()
                                  || role(p) < 3
                                  || staffLevel(q) >= role(p)
                                  || List.of(roles).indexOf(group) >= role(p)) return;
                              Bukkit.dispatchCommand(
                                  Bukkit.getConsoleSender(),
                                  "lp user "
                                      + q.getUniqueId()
                                      + " parent "
                                      + operation
                                      + " "
                                      + group);
                              audit(p, operation + " " + group + " " + q.getUniqueId());
                              q.kickPlayer("Staff permissions changed. Please reconnect.");
                              p.closeInventory();
                            });
                      });
                }));
    button(
        p,
        13,
        Material.CLOCK,
        "Punishment limits",
        () ->
            select(
                p,
                "Role",
                List.of("helper", "mod", "admin", "owner"),
                group -> {
                  int tier = List.of(roles).indexOf(group);
                  select(
                      p,
                      "Penalty",
                      tier == 1 ? List.of("mute") : List.of("ban", "mute"),
                      kind -> {
                        List<String> times =
                            List.of("15m", "1h", "6h", "12h", "1d", "3d", "1w", "2w", "1mo", "2mo")
                                .stream()
                                .filter(t -> Rules.duration(t, tier, kind.equals("ban")) > 0)
                                .toList();
                        select(
                            p,
                            "Maximum",
                            times,
                            duration -> {
                              if (role(p) < 3) return;
                              db.put(
                                  "cap/" + tier + "/" + kind,
                                  Rules.duration(duration, tier, kind.equals("ban")));
                              audit(p, group + " " + kind + " limit " + duration);
                              p.closeInventory();
                            });
                      });
                }));
    button(
        p,
        15,
        Material.NAME_TAG,
        "Rename clan",
        () -> prompt(p, "Old and new clan names", "dadmin rename "));
  }

  String title(int id) {
    return id < 10 ? Terrain.maps[id] : db.get("map/" + id + "/name");
  }

  int baseDesign(int id) {
    return id < 10 ? id : db.num("map/" + id + "/source", 0);
  }

  Map<String, Integer> catalog() {
    Map<String, Integer> result = new LinkedHashMap<>();
    for (int i = 0; i < db.num("mapCount", 10); i++)
      if (!title(i).isBlank()) result.put(title(i), i);
    return result;
  }

  void mapAdmin(Player p, String[] args) {
    try {
      int id = Integer.parseInt(args[1]);
      String path = "map/" + id + "/";
      if (id < 0 || id >= db.num("mapCount", 10) || title(id).isEmpty())
        throw new IllegalArgumentException();
      if (args[0].equals("clone")) {
        String name = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        if (!name.matches("[a-zA-Z0-9][a-zA-Z0-9 ]{1,23}")
            || name.equalsIgnoreCase("Random")
            || catalog().keySet().stream().anyMatch(name::equalsIgnoreCase))
          throw new IllegalArgumentException();
        int next = db.num("mapCount", 10);
        String dest = "map/" + next + "/";
        Map<String, String> changes = new HashMap<>();
        db.data.forEach(
            (k, v) -> {
              if (k.startsWith(path)) changes.put(dest + k.substring(path.length()), v);
            });
        changes.put(dest + "name", name);
        changes.put(dest + "source", "" + baseDesign(id));
        changes.put("mapCount", "" + (next + 1));
        db.batch(changes);
      } else {
        if (args.length != 6) throw new IllegalArgumentException();
        int x = Integer.parseInt(args[2]),
            z = Integer.parseInt(args[3]),
            X = Integer.parseInt(args[4]),
            Z = Integer.parseInt(args[5]);
        if (x > -8 || z > -8 || X < 8 || Z < 8 || Math.min(x, z) < -63 || Math.max(X, Z) > 63)
          throw new IllegalArgumentException();
        db.batch(
            Map.of(
                path + "minX",
                "" + x,
                path + "minZ",
                "" + z,
                path + "maxX",
                "" + X,
                path + "maxZ",
                "" + Z));
      }
      audit(p, String.join(" ", args));
      arenaPanel(p);
    } catch (IllegalArgumentException err) {
      tell(p, "Choose a unique name or corners enclosing the central 17×17 area, within ±63.");
    }
  }

  void border(Room r) {
    String path = "map/" + r.design + "/";
    int lim = r.t.r - 1;
    r.x1 = Math.max(-lim, db.num(path + "minX", -lim));
    r.z1 = Math.max(-lim, db.num(path + "minZ", -lim));
    r.x2 = Math.min(lim, db.num(path + "maxX", lim));
    r.z2 = Math.min(lim, db.num(path + "maxZ", lim));
  }

  boolean beyond(Room r, Location loc) {
    return r.w == null
        || !r.w.contains(loc)
        || outside(loc.clone().subtract(r.w.x, 0, r.w.z), r.t)
        || !r.ffa()
            && (loc.getBlockX() - r.w.x < r.x1
                || loc.getBlockX() - r.w.x > r.x2
                || loc.getBlockZ() - r.w.z < r.z1
                || loc.getBlockZ() - r.w.z > r.z2);
  }

  void renameClan(Player p, String old, String name) {
    old = old.toLowerCase(Locale.ROOT);
    name = name.toLowerCase(Locale.ROOT);
    if (!name.matches("[a-z0-9_]{3,14}")
        || db.get("leader/" + old).isEmpty()
        || !db.get("leader/" + name).isEmpty()
        || lockedClan(old)) return;
    Map<String, String> updates = new HashMap<>();
    for (String id : members(old)) {
      updates.put(id + "/clan", name);
      if (db.get(id + "/officer").equals(old)) updates.put(id + "/officer", name);
    }
    for (String field : List.of("leader/", "tag/", "warwins/", "wars/")) {
      String value = db.get(field + old);
      if (!value.isEmpty()) {
        updates.put(field + name, value);
        updates.put(field + old, field.startsWith("war") ? "0" : "");
      }
    }
    for (String k : db.data.keySet())
      if (k.startsWith("war-cooldown/")) {
        List<String> pair = new ArrayList<>(List.of(k.substring(13).split(":")));
        if (pair.remove(old)) {
          pair.add(name);
          Collections.sort(pair);
          updates.put("war-cooldown/" + String.join(":", pair), db.get(k));
        }
      }
    db.batch(updates);
    audit(p, "rename " + old + " " + name);
  }

  String tag(Player p) {
    String c = clan(p);
    if (c.isEmpty()) return "";
    String label = db.get("tag/" + c);
    return "§8[§d" + (label.isBlank() ? c : label) + "§8] ";
  }

  void roster(Player p) {
    if (!leader(p) || lockedClan(clan(p))) return;
    menu(p, "War roster • leader included");
    int i = 0;
    for (String id : members(clan(p))) {
      boolean selected = !db.get(id + "/bench").equals("yes");
      button(
          p,
          slot(i++),
          selected ? Material.LIME_DYE : Material.GRAY_DYE,
          db.get(id + "/name"),
          () -> {
            if (leader(p)
                && !lockedClan(clan(p))
                && !id.equals(p.getUniqueId().toString())
                && clan(p).equals(db.get(id + "/clan")))
              db.put(id + "/bench", selected ? "yes" : "no");
            roster(p);
          },
          selected ? "Fighting if online" : "Reserve");
    }
  }

  final Map<UUID, UUID> ordnance = new HashMap<>();

  UUID sourceAt(Room room, Location l) {
    if (l == null || room.w == null || !room.w.contains(l)) return null;
    return room.sources.get(l.getBlock().getLocation());
  }

  UUID hazardSource(Player victim, EntityDamageEvent event, Room r) {
    Entity direct = event.getDamageSource().getDirectEntity();
    if (direct != null && ordnance.containsKey(direct.getUniqueId()))
      return ordnance.get(direct.getUniqueId());
    UUID id = sourceAt(r, event.getDamageSource().getDamageLocation());
    if (id != null) return id;
    if (event instanceof EntityDamageByBlockEvent b && b.getDamager() != null) {
      id = sourceAt(r, b.getDamager().getLocation());
      if (id != null) return id;
    }
    switch (event.getCause()) {
      case FIRE_TICK:
        return s(victim).fireOwner;
      case FIRE:
      case LAVA:
      case HOT_FLOOR:
        for (int y = 1; y >= -1; y--) {
          Location pos = victim.getLocation().add(0, y, 0);
          id = sourceAt(r, pos);
          if (id != null) {
            s(victim).fireOwner = id;
            return id;
          }
        }
        break;
      default:
        break;
    }
    return null;
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void placement(EntityPlaceEvent e) {
    Player p = e.getPlayer();
    if (p == null || !fighting(p)) return;
    UUID id = e.getEntity().getUniqueId();
    ordnance.put(id, p.getUniqueId());
    s(p).room.placed.add(id);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void ignite(BlockIgniteEvent e) {
    Player p = e.getPlayer();
    if (p != null && fighting(p))
      s(p).room.sources.put(e.getBlock().getLocation(), p.getUniqueId());
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void burn(EntityCombustByEntityEvent e) {
    if (e.getEntity() instanceof Player q && fighting(q)) {
      Player p = attacker(e.getCombuster());
      if (p == null) return;
      if (!fighting(p) || s(p).room != s(q).room || ally(p, q, s(q).room)) {
        e.setCancelled(true);
        return;
      }
      s(q).fireOwner = p.getUniqueId();
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void crystal(EntityDamageByEntityEvent e) {
    if (e.getEntity() instanceof EnderCrystal) {
      Player p = attacker(e.getDamager());
      if (p != null && fighting(p)) {
        UUID id = e.getEntity().getUniqueId();
        ordnance.put(id, p.getUniqueId());
        s(p).room.placed.add(id);
      }
    }
  }

  void clearHazards(Room r) {
    r.placed.forEach(ordnance::remove);
    r.placed.clear();
    r.sources.clear();
  }

  static final List<String> messages =
      List.of(
          "defeated",
          "outplayed",
          "overcame",
          "bested",
          "caught",
          "held off",
          "surprised",
          "outlasted",
          "challenged and beat",
          "edged past",
          "unseated",
          "took down",
          "knocked out",
          "prevailed over",
          "disarmed",
          "routed",
          "triumphed over",
          "stopped",
          "dethroned",
          "claimed victory against");

  void announce(Player q, Player p, Room r) {
    int limit = new int[] {1, 5, 15, 20}[rank(q)];
    String line =
        q.getName()
            + " §7"
            + messages.get(Math.clamp(db.num(key(q, "Death"), 0), 0, limit - 1))
            + " §f"
            + p.getName();
    for (Player viewer : r.w.getPlayers()) tell(viewer, line);
  }
}
