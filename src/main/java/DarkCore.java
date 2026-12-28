package dark;

import com.combatcore.CombatCorePlugin;
import com.combatcore.manager.CombatManager;
import de.oliver.fancynpcs.api.*;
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

  static final String prefix = "§5§lDARK §c§lPVP §8» §f";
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
    Inventory gui;
    Map<Integer, Runnable> actions = new HashMap<>();
    Result result;
    boolean frozen, vanish, quitting;
    World preview;
    ItemDisplay pet;
    Scoreboard board;
  }

  class Party {
    List<Player> members = new ArrayList<>();
    boolean open;
    Set<UUID> team = new HashSet<>();
  }

  class Room {
    World w;
    Terrain t;
    String mode, kit;
    int roundTarget, round;
    long timer;
    boolean active, closed, ranked, friendlyFire;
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
  final List<Npc> npcs = new ArrayList<>();
  final Set<World> owned = new HashSet<>();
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
    for (int i = 4; i > 0; i--) if (p.hasPermission("darkpvp.staff." + roles[i])) return i;
    return 0;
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
      hub = create(lobby);
      hub.setSpawnLocation(lobby.at(hub, 0, 0));
      Bukkit.getWorlds().forEach(this::rules);
      Bukkit.getPluginManager().registerEvents(this, this);
      Bukkit.getScheduler().runTaskTimer(this, this::tick, 20, 20);
      later(80, this::buildNPCs);
      Bukkit.getScheduler().runTaskTimer(this, this::pets, 5, 5);
      getLogger().info("Ready with " + templates.size() + " verified snapshots");
    } catch (Exception e) {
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

  World create(Terrain t) {
    return create(t, true);
  }

  World create(Terrain t, boolean sync) {
    String name = "dark_" + UUID.randomUUID();
    long start = now();
    World w =
        Objects.requireNonNull(
            new WorldCreator(name).generator(t).generateStructures(false).createWorld());
    w.setAutoSave(false);
    owned.add(w);
    rules(w);
    if (sync && !t.at(w, 0, 0).subtract(0, 1, 0).getBlock().getType().isSolid())
      throw new IllegalStateException("Unsafe instance");
    getLogger().info(t.key() + " ready in " + (now() - start) + "ms");
    return w;
  }

  void prepare(Terrain t, Consumer<World> callback, Runnable fail) {
    long start = now();
    World w;
    try {
      w = create(t, false);
    } catch (Exception ex) {
      getLogger().severe(ex.toString());
      fail.run();
      return;
    }
    List<CompletableFuture<Chunk>> pending = new ArrayList<>();
    int size = t.publicMap || t.editor ? 1 : 2;
    for (int x = -size; x <= size; x++)
      for (int z = -size; z <= size; z++) pending.add(w.getChunkAtAsync(x, z, true));
    CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new))
        .orTimeout(45, TimeUnit.SECONDS)
        .whenComplete(
            (v, err) ->
                later(
                    1,
                    () -> {
                      if (err != null
                          || !t.at(w, 0, 0).subtract(0, 1, 0).getBlock().getType().isSolid()) {
                        getLogger().warning("Map unavailable " + t.key());
                        retire(w);
                        fail.run();
                        return;
                      }
                      getLogger()
                          .info("Prepared " + t.key() + " async in " + (now() - start) + "ms");
                      callback.accept(w);
                    }));
  }

  void retire(World w) {
    if (!isEnabled() || w == null || !owned.contains(w) || w == hub) return;
    later(
        10,
        () -> {
          Path dir = w.getWorldFolder().toPath();
          if (!w.getPlayers().isEmpty() || !Bukkit.unloadWorld(w, false)) {
            retire(w);
            return;
          }
          owned.remove(w);
          db.worker.execute(
              () -> {
                try (var stream = Files.walk(dir)) {
                  for (var path : stream.sorted(Comparator.reverseOrder()).toList())
                    Files.deleteIfExists(path);
                } catch (Exception e) {
                  getLogger().warning(e.toString());
                }
              });
        });
  }

  public void onDisable() {
    alerts.stop();
    rooms.forEach(r -> r.closed = true);
    for (var n : npcs) FancyNpcsPlugin.get().getNpcManager().removeNpc(n);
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

  void home(Player p) {
    if (!p.isOnline() || s(p) == null || p.isDead() || s(p).quitting) return;
    Session a = s(p);
    World prev = p.getWorld();
    boolean edit = a.state == State.EDITOR;
    clearTag(p);
    clean(p);
    a.state = State.LOBBY;
    a.room = null;
    a.exit = 0;
    a.streak = 0;
    a.queue = "";
    a.input = "";
    a.activity = now();
    if (!p.teleport(lobby.at(hub, 0, 0))) {
      p.kickPlayer("Spawn unavailable");
      return;
    }
    if (edit) retire(prev);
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
        || db.get("maintenance").equals("on") && role(p) < 1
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
    if (!p.hasPlayedBefore()) tell(p, "Use your compass to explore Dark PvP.");
    if (rank(p) == 3) Bukkit.broadcastMessage(prefix + "§5Baadshah §f" + p.getName() + " joined");
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void quit(PlayerQuitEvent e) {
    Player p = e.getPlayer();
    if (s(p) == null) return;
    s(p).quitting = true;
    if (s(p).state == State.EDITOR || s(p).preview != null) retire(p.getWorld());
    if (s(p).pet != null) s(p).pet.remove();
    cleanupProjectiles(p);
    leaveParty(p);
    depart(p, true);
    sessions.remove(p);
    offers.remove(p.getUniqueId());
    offers.values().removeIf(o -> o.sender == p);
    p.getInventory().clear();
  }

  ItemStack icon(Material m, String name, String... lore) {
    ItemStack i = new ItemStack(m);
    var meta = i.getItemMeta();
    meta.setDisplayName("§d" + name);
    meta.setLore(Arrays.stream(lore).map(l -> "§7" + l).toList());
    meta.addItemFlags(ItemFlag.values());
    i.setItemMeta(meta);
    return i;
  }

  void bar(Player p) {
    p.getInventory().clear();
    String[] names =
        s(p).party == null
            ? new String[] {
              "Duels",
              "FFA",
              "Party",
              "Kit Editor",
              "Profile",
              "Private Arena",
              "Settings",
              "What can I do?"
            }
            : new String[] {"Invite", "Party FFA", "Members", "Party Settings", "Leave Party"};
    Material[] items = {
      Material.DIAMOND_SWORD,
      Material.DIAMOND_AXE,
      Material.NAME_TAG,
      Material.BOOK,
      Material.PLAYER_HEAD,
      Material.NETHER_STAR,
      Material.COMPARATOR,
      Material.COMPASS
    };
    for (int i = 0; i < names.length; i++)
      p.getInventory().setItem(i, icon(items[i], names[i], "Right click to open"));
  }

  boolean free(Player p) {
    return p != null
        && s(p) != null
        && !p.isDead()
        && !s(p).quitting
        && s(p).state == State.LOBBY
        && !s(p).frozen
        && !tagged(p);
  }

  void menu(Player p, String title) {
    Session a = s(p);
    a.gui = Bukkit.createInventory(null, 54, "§5Dark §8• §f" + title);
    a.actions.clear();
    for (int i = 0; i < 54; i++)
      if (i % 9 == 0 || i % 9 == 8 || i < 9 || i >= 45)
        a.gui.setItem(i, icon(Material.BLACK_STAINED_GLASS_PANE, " "));
    button(p, 49, Material.BARRIER, "Close", p::closeInventory);
    if (free(p)) button(p, 45, Material.ARROW, "Guide", () -> guide(p));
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
    menu(p, title);
    int n = 0;
    for (String k : entries) {
      if (n >= 28) break;
      button(p, slot(n++), Material.ENCHANTED_BOOK, k, () -> action.accept(k));
    }
  }

  void choose(Player p, Consumer<String> c) {
    select(p, "Choose kit", List.copyOf(kits.base.keySet()), c);
  }

  void maps(Player p, Consumer<Integer> c) {
    var list = new ArrayList<>(List.of(Terrain.maps));
    list.add("Random");
    select(
        p,
        "Choose map",
        list,
        k -> c.accept(k.equals("Random") ? new Random().nextInt(10) : list.indexOf(k)));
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
        Component.text(prefix + from.getName() + " • " + label + " ")
            .append(
                Component.text("§a[ACCEPT]").clickEvent(ClickEvent.runCommand("/darkcore:accept")))
            .append(
                Component.text(" §c[DENY]").clickEvent(ClickEvent.runCommand("/darkcore:deny"))));
    tell(from, "Sent to " + target.getName());
  }

  void duel(Player p, Player q) {
    if (!free(p) || !free(q) || p == q || s(p).party != null || s(q).party != null) {
      tell(p, "Choose another available solo player.");
      return;
    }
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
                        n ->
                            invite(
                                p,
                                q,
                                k + " • " + Terrain.maps[i] + " • Best of " + n,
                                "Duels",
                                () -> {
                                  if (s(p).party == null && s(q).party == null)
                                    start(
                                        Map.of(p, 0, q, 1),
                                        "duel",
                                        k,
                                        i,
                                        Integer.parseInt(n),
                                        false);
                                }))));
  }

  void queue(Player p) {
    if (s(p).party != null) return;
    select(
        p,
        "Queue",
        List.of("Ranked", "Unranked"),
        mode ->
            choose(
                p,
                k -> {
                  p.closeInventory();
                  Session a = s(p);
                  a.state = State.QUEUE;
                  a.queue = mode + ":" + k;
                  a.kit = k;
                  tell(p, "Queued • " + mode + " " + k + " • /leave");
                }));
  }

  boolean capacity() {
    return rooms.stream().filter(r -> !r.ffa()).count() < getConfig().getInt("max-matches");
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
        start(
            Map.of(p, 0, q, 1),
            "duel",
            s(p).kit,
            new Random().nextInt(10),
            1,
            k.startsWith("Ranked"));
      }
  }

  void start(
      Map<Player, Integer> teams, String mode, String kit, int design, int rounds, boolean ranked) {
    if (!allowed(design, kit)
        || teams.size() < 2
        || new HashSet<>(teams.values()).size() < 2
        || !teams.keySet().stream().allMatch(this::free)
        || !capacity()) {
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
      if (warCooldown.getOrDefault(pair, 0L) > now()) {
        teams.keySet().forEach(p -> tell(p, "War rematch cooldown."));
        return;
      }
      warCooldown.put(pair, now() + 600000);
    }
    Room r = new Room();
    r.mode = mode;
    r.friendlyFire = mode.equals("war") && db.get("friendly-fire").equals("on");
    r.kit = kit;
    r.ranked = ranked;
    r.teams.putAll(teams);
    r.roundTarget = rounds / 2 + 1;
    r.t = template(kit, design, false);
    r.timer = Long.MAX_VALUE;
    rooms.add(r);
    for (Player p : teams.keySet()) {
      p.closeInventory();
      s(p).state = State.QUEUE;
      s(p).room = r;
      s(p).kit = kit;
      tell(p, "Preparing arena…");
      if (mode.equals("duel"))
        s(p).lastOpponent =
            teams.keySet().stream().filter(q -> q != p).findFirst().get().getUniqueId();
    }
    prepare(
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
      int radius = r.kit.equals("Sumo") ? 4 : Math.min(25, r.t.r - 8);
      double angle = 2 * Math.PI * i++ / r.teams.size();
      Location loc =
          r.t.at(r.w, (int) (radius * Math.sin(angle)), (int) (radius * Math.cos(angle)));
      loc.setDirection(new org.bukkit.util.Vector(-Math.sin(angle), 0, -Math.cos(angle)));
      if (!p.teleport(loc)) {
        finish(r, null);
        return;
      }
      for (var entry : r.teams.entrySet())
        tell(p, "Team " + (entry.getValue() + 1) + " • " + entry.getKey().getName());
      tell(p, Terrain.maps[r.t.design] + " • Round " + r.round + " • Team " + (r.teams.get(p) + 1));
    }
    visibility();
    r.timer = now() + 5000;
  }

  void eliminate(Player p) {
    Room r = s(p).room;
    if (r == null || r.closed || r.ffa() || !r.alive.remove(p)) return;
    s(p).state = State.SPECTATING;
    clearTag(p);
    if (!p.isDead() && !s(p).quitting) p.setGameMode(GameMode.SPECTATOR);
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
            World old = r.w;
            prepare(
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
                        && s(viewer).state == State.SPECTATING) viewer.teleport(r.t.at(w, 0, 0));
                  retire(old);
                },
                () -> finish(r, null));
          }
        });
  }

  void finish(Room r, Integer winner) {
    if (r.closed) return;
    r.closed = true;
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
        inc(w, "Wins");
        inc(w, "Win Streak");
        db.put(key(l, "Win Streak"), 0);
        for (String periodName : List.of("Daily", "Weekly"))
          db.put(key(l, period(periodName) + "Win Streak"), 0);
        if (r.ranked) {
          String k = "ELO " + r.kit;
          int a = stat(w, k), b = stat(l, k), d = Rules.elo(a, b);
          timeStat(w, k, d, false);
          timeStat(l, k, -d, false);
          db.batch(Map.of(key(w, k), "" + (a + d), key(l, k), "" + (b - d)));
        }
      }
    }
    if (r.mode.equals("war")) {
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
            q.sendMessage(
                Component.text("§d[Rematch]").clickEvent(ClickEvent.runCommand("/rematch")));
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
      rankMenu(p, 1);
      return;
    }
    menu(p, priv ? "Private FFA" : "Public FFA");
    for (int i = 0; i < 18; i++) {
      int id = i;
      String k = i == 17 ? "Sand" : new ArrayList<>(kits.base.keySet()).get(i);
      var r = findFFA(priv, k);
      button(
          p,
          slot(i),
          Material.IRON_SWORD,
          k + " • " + (r == null ? 0 : r.teams.size()),
          () -> enter(p, priv, id, k),
          Terrain.ffa[i]);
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
    if (!p.teleport(r.t.at(r.w, new Random().nextInt(-3, 4), 0))) {
      depart(p, false);
      home(p);
    }
  }

  void reset(Room r) {
    if (r.w == null || r.timer == Long.MAX_VALUE) return;
    World old = r.w;
    r.timer = Long.MAX_VALUE;
    prepare(
        r.t,
        fresh -> {
          if (r.closed) {
            retire(fresh);
            return;
          }
          r.w = fresh;
          r.timer = now() + resetTime(r);
          for (Player p : List.copyOf(old.getPlayers())) {
            clearTag(p);
            p.setNoDamageTicks(60);
            p.setFallDistance(0);
            p.setFireTicks(0);
            if (!p.teleport(r.t.at(fresh, 0, 0))) {
              depart(p, false);
              home(p);
            }
          }
          retire(old);
        },
        () -> r.timer = now() + 65000);
  }

  boolean safe(Location l) {
    return Math.max(Math.abs(l.getBlockX()), Math.abs(l.getBlockZ())) <= 5;
  }

  boolean same(Player p, Player q) {
    return p.getAddress() == null
        || q.getAddress() == null
        || p.getAddress().getAddress().equals(q.getAddress().getAddress());
  }

  int stat(Player p, String k) {
    return db.num(key(p, k), k.startsWith("ELO") ? 1000 : 0);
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
    inc(p, "Kills");
    inc(q, "Deaths");
    s(q).streak = 0;
    db.put(key(p, "Kill Streak"), Math.max(stat(p, "Kill Streak"), ++s(p).streak));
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
    return key(p, "layout/" + k + "/" + db.num(key(p, "slot/" + k), 1));
  }

  void edit(Player p, String k) {
    if (!free(p)) return;
    menu(p, k + " layouts");
    for (int i = 1; i <= new int[] {1, 2, 3, 5}[rank(p)]; i++) {
      int n = i;
      button(
          p,
          10 + i,
          Material.BOOK,
          "Layout " + n,
          () -> {
            db.put(key(p, "slot/" + k), n);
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
                  s(p).state = State.EDITOR;
                  s(p).kit = k;
                  if (!p.teleport(new Location(w, .5, 65, .5))) {
                    home(p);
                    retire(w);
                    return;
                  }
                  p.getInventory().setContents(kits.load(k, db.get(layout(p, k))));
                  Material[] buttons = {
                    Material.EMERALD_BLOCK,
                    Material.REDSTONE_BLOCK,
                    Material.LAPIS_BLOCK,
                    Material.GOLD_BLOCK
                  };
                  for (int j = 0; j < 4; j++) w.getBlockAt(j * 2 - 3, 65, 4).setType(buttons[j]);
                  tell(p, "Green saves • Red resets • Blue shares • Gold imports • /kiteditor");
                  visibility();
                },
                () -> {
                  if (s(p) == a) home(p);
                });
          });
    }
    button(p, 30, Material.PAPER, "Enter code", () -> prompt(p, "Enter six digits", "kitcode "));
  }

  void editorMenu(Player p) {
    menu(p, "Kit editor");
    String k = s(p).kit;
    button(p, 20, Material.EMERALD, "Save", () -> save(p));
    button(
        p,
        22,
        Material.REDSTONE,
        "Reset",
        () -> {
          p.closeInventory();
          p.getInventory().setContents(kits.load(k, ""));
        });
    button(p, 24, Material.PAPER, "Share code", () -> code(p, ""));
    button(p, 31, Material.BOOK, "Enter code", () -> prompt(p, "Enter six digits", "kitcode "));
  }

  void save(Player p) {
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
            .filter(p -> c.equals(clan(p)) && free(p))
            .sorted(Comparator.comparing((Player p) -> !leader(p)).thenComparing(Player::getName))
            .toList());
  }

  void clanMenu(Player p, String[] args) {
    String c = clan(p);
    String cmd = args.length == 0 ? "" : args[0];
    String value = args.length == 2 ? args[1] : "";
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
                                  c
                                      + " vs "
                                      + enemy
                                      + " • "
                                      + k
                                      + " • "
                                      + Terrain.maps[i]
                                      + " BO"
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
    menu(p, c + " • " + kills + " kills • " + db.num("warwins/" + c, 0) + " wins");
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
    if (e.getView().getTopInventory() == a.gui) {
      e.setCancelled(true);
      Runnable action = a.actions.get(e.getRawSlot());
      if (action != null && e.isLeftClick() && !e.isShiftClick()) {
        Inventory old = a.gui;
        later(
            1,
            () -> {
              if (s(p) == a
                  && p.getOpenInventory().getTopInventory() == old
                  && (free(p) || a.state == State.EDITOR)) action.run();
            });
      }
      return;
    }
    if (!fighting(p) && a.state != State.EDITOR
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
      if (a.room.ffa()
          && (safe(p.getLocation())
              || e.getClickedBlock() != null && safe(e.getClickedBlock().getLocation())))
        e.setCancelled(true);
      return;
    }
    e.setCancelled(true);
    if (!e.getAction().isRightClick() || e.getHand() != EquipmentSlot.HAND) return;
    if (a.state == State.EDITOR) {
      if (e.getClickedBlock() != null)
        switch (e.getClickedBlock().getType()) {
          case EMERALD_BLOCK -> save(p);
          case REDSTONE_BLOCK -> p.getInventory().setContents(kits.load(a.kit, ""));
          case LAPIS_BLOCK -> code(p, "");
          case GOLD_BLOCK -> prompt(p, "Enter six digits", "kitcode ");
          default -> editorMenu(p);
        }
      return;
    }
    if (!free(p) || e.getItem() == null) return;
    int i = p.getInventory().getHeldItemSlot();
    if (a.party != null) {
      if (i == 4) leaveParty(p);
      else if (i == 0) prompt(p, "Player name", "party invite ");
      else party(p, new String[0]);
      return;
    }
    switch (i) {
      case 0 -> duelMenu(p);
      case 1 -> ffaMenu(p, false);
      case 2 -> party(p, new String[0]);
      case 3 -> choose(p, k -> edit(p, k));
      case 4 -> stats(p);
      case 5 -> ffaMenu(p, true);
      case 6 -> settings(p);
      case 7 -> guide(p);
    }
  }

  @EventHandler
  public void right(PlayerInteractEntityEvent e) {
    if (!fighting(e.getPlayer())) {
      e.setCancelled(true);
      if (e.getRightClicked() instanceof Player q && free(e.getPlayer())) duel(e.getPlayer(), q);
    }
  }

  boolean rule(String k, String name) {
    return getConfig().getBoolean("rules." + k + "." + name);
  }

  boolean modify(Player p, Block b) {
    return fighting(p)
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
    Material m = b.getType();
    World w = b.getWorld();
    if (r.ffa())
      later(
          600,
          () -> {
            if (!r.closed && r.w == w && b.getType() == m) b.setType(Material.AIR);
          });
  }

  @EventHandler
  public void bucket(PlayerBucketEmptyEvent e) {
    if (!modify(e.getPlayer(), e.getBlock())) e.setCancelled(true);
  }

  @EventHandler
  public void portal(PlayerPortalEvent e) {
    e.setCancelled(true);
  }

  @EventHandler
  public void mobs(CreatureSpawnEvent e) {
    if (!(e.getEntity() instanceof ArmorStand)) e.setCancelled(true);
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
    Player q = p.getKiller();
    if (q != null && q != p && fighting(q) && s(q).room == r) kill(q, p, r);
    if (!r.ffa()) eliminate(p);
    else if (r.mode.equals("private") && rank(p) == 0) depart(p, false);
  }

  @EventHandler
  public void respawn(PlayerRespawnEvent e) {
    Player p = e.getPlayer();
    if (s(p) == null) return;
    Room r = s(p).room;
    e.setRespawnLocation(r == null ? lobby.at(hub, 0, 0) : r.t.at(r.w, 0, 0));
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
    if (a.state == State.COUNTDOWN || a.frozen) {
      e.setCancelled(true);
      return;
    }
    activity(p);
    cancelExit(p);
    if (a.state == State.LOBBY && e.hasChangedBlock() && db.num(key(p, "Trail"), -1) >= 0)
      p.getWorld().spawnParticle(effect(p, "Trail"), p.getLocation(), 2);
    if (a.room != null && a.state != State.QUEUE) {
      if (outside(e.getTo(), a.room.t)) {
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
        || a.room.w != e.getTo().getWorld()
        || outside(e.getTo(), a.room.t)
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
    if (db.failed) {
      for (Player p : List.copyOf(sessions.keySet())) p.kickPlayer("Storage unavailable");
      return;
    }
    pair();
    for (var entry : List.copyOf(offers.entrySet()))
      if (entry.getValue().until < now() && offers.remove(entry.getKey(), entry.getValue()))
        entry.getValue().reject.run();
    for (Room r : List.copyOf(rooms)) {
      int left = (int) Math.ceil((r.timer - now()) / 1000.0);
      if (r.ffa()) {
        if (r.w == null || r.timer == Long.MAX_VALUE) continue;
        if (left <= 0) reset(r);
        else if (left == 60 || left == 10 || left == 3)
          r.teams.keySet().forEach(p -> tell(p, "Reset in " + left + "s"));
      } else if (!r.active && r.timer != Long.MAX_VALUE) {
        if (left <= 0) {
          r.active = true;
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
            && p.getLocation().toVector().setY(0).lengthSquared() > 225) {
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
    String text =
        "§d"
            + ranks[rank(p)]
            + "\n§f"
            + a.state
            + " "
            + (a.room == null ? a.queue : a.kit)
            + "\n§7"
            + (a.party == null
                ? "Online " + Bukkit.getOnlinePlayers().size()
                : "Party " + a.party.members.size())
            + "\n§c"
            + opponent
            + "\n§fKills "
            + stat(p, "Kills")
            + " §8• §fStreak "
            + a.streak
            + "\n§7Ping "
            + p.getPing()
            + " ms";
    if (a.lastBoard.equals(text)) return;
    if (a.board == null) {
      a.board = Bukkit.getScoreboardManager().getNewScoreboard();
      Objective obj = a.board.registerNewObjective("dark", Criteria.DUMMY, "§5§lDARK §c§lPVP");
      obj.setDisplaySlot(DisplaySlot.SIDEBAR);
      for (int i = 0; i < 6; i++) {
        String id = "§" + i;
        Team team = a.board.registerNewTeam("line" + i);
        team.addEntry(id);
        obj.getScore(id).setScore(6 - i);
      }
      p.setScoreboard(a.board);
    }
    String[] lines = text.split("\n");
    for (int i = 0; i < 6; i++) {
      Team t = a.board.getTeam("line" + i);
      if (!t.getPrefix().equals(lines[i])) t.setPrefix(lines[i]);
    }
    a.lastBoard = text;
  }

  void stats(Player p) {
    menu(p, p.getName());
    int i = 0;
    for (String k : List.of("Kills", "Deaths", "Wins", "Kill Streak", "Win Streak"))
      button(p, slot(i++), Material.PAPER, k + " • " + stat(p, k), () -> leaders(p, k));
    button(p, 31, Material.FIREWORK_STAR, "Cosmetics", () -> cosmetics(p));
    button(p, 30, Material.BEACON, "Leaderboards", () -> boards(p));
    button(
        p,
        32,
        Material.NETHER_STAR,
        "Ranks",
        () ->
            select(p, "Ranks", List.of(ranks), name -> rankMenu(p, List.of(ranks).indexOf(name))));
  }

  void boards(Player p) {
    select(
        p,
        "Leaderboard",
        List.of("Kills", "Deaths", "Wins", "Kill Streak", "Win Streak", "KDR", "ELO"),
        k -> {
          if (k.equals("ELO")) choose(p, kit -> leaders(p, "ELO " + kit));
          else leaders(p, k);
        });
  }

  double score(String id, String k) {
    return k.equals("KDR")
        ? (db.num(id + "Kills", 0) < 10
            ? 0
            : db.num(id + "Kills", 0) / (double) Math.max(1, db.num(id + "Deaths", 0)))
        : db.num(id + k, k.startsWith("ELO") ? 1000 : 0);
  }

  void leaders(Player p, String k) {
    select(p, k, List.of("Daily", "Weekly", "All time"), range -> showBoard(p, k, range));
  }

  void showBoard(Player p, String k, String range) {
    String span = period(range);
    menu(p, range + " • " + k);
    Inventory page = s(p).gui;
    db.worker.execute(
        () -> {
          List<String> list =
              db.data.keySet().stream()
                  .filter(id -> id.endsWith("/name"))
                  .map(id -> id.substring(0, id.length() - 4))
                  .sorted(Comparator.comparingDouble((String id) -> score(id + span, k)).reversed())
                  .limit(21)
                  .map(
                      id ->
                          db.get(id + "name")
                              + " • "
                              + String.format(Locale.ROOT, "%.2f", score(id + span, k)))
                  .toList();
          later(
              1,
              () -> {
                if (s(p) != null && s(p).gui == page) {
                  int i = 0;
                  for (String entry : list)
                    page.setItem(slot(i++), icon(Material.GOLD_INGOT, entry));
                }
              });
        });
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

  void rankMenu(Player p, int i) {
    menu(p, ranks[i]);
    int j = 0;
    for (String perk :
        List.of(
            "All combat kits",
            "Party size " + new int[] {8, 12, 16, 24}[i],
            "Layouts " + new int[] {1, 2, 3, 5}[i],
            "Kill particles")) s(p).gui.setItem(slot(j++), icon(Material.ENCHANTED_BOOK, perk));
    if (i > 0) {
      s(p).gui.setItem(21, icon(Material.BEACON, "Create clans"));
      s(p).gui.setItem(22, icon(Material.NETHER_STAR, "Private FFA"));
    }
    if (i >= 2) s(p).gui.setItem(23, icon(Material.FEATHER, "Lobby flight"));
    String u = getConfig().getString("store", "");
    button(
        p,
        40,
        Material.EMERALD,
        u.startsWith("https://") ? "Store" : "Store offline",
        () -> {
          if (u.startsWith("https://"))
            p.sendMessage(Component.text("§dOpen store").clickEvent(ClickEvent.openUrl(u)));
        });
  }

  void duelMenu(Player p) {
    select(
        p,
        "Duels",
        List.of("Challenge", "Queue"),
        k -> {
          if (k.equals("Queue")) queue(p);
          else prompt(p, "Opponent", "duel ");
        });
  }

  void guide(Player p) {
    String[][] pages = {
      {"Duels", "Choose a player, kit, arena and rounds.", "duel"},
      {"Queues", "Pick ranked or unranked, then a kit.", "queue"},
      {"FFA", "Pick a kit. Leave the central safe zone.", "ffa"},
      {"Private FFA", "Jigar+ or invitation. Use /pa name.", "pa"},
      {"Party", "Invite friends, then choose a split.", "party"},
      {"Clans and wars", "A leader can challenge another leader.", "clan"},
      {"Kit editor", "Arrange items. Green saves, red resets.", "kiteditor"},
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
          Material.BOOK,
          a[0],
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

  void npc(int x, int z, String label, Consumer<Player> action) {
    Location l = lobby.at(hub, x, z);
    l.setYaw((float) Math.toDegrees(Math.atan2(x, -z)));
    var d =
        new NpcData("dark" + npcs.size(), new UUID(0, 0), l)
            .setDisplayName(label)
            .setMirrorSkin(true)
            .setTurnToPlayer(true)
            .setOnClick(
                p ->
                    later(
                        1,
                        () -> {
                          if (free(p)) action.accept(p);
                        }));
    var api = FancyNpcsPlugin.get();
    var n = api.getNpcAdapter().apply(d);
    n.setSaveToFile(false);
    n.create();
    api.getNpcManager().registerNpc(n);
    n.spawnForAll();
    npcs.add(n);
  }

  void buildNPCs() {
    if (!Bukkit.getPluginManager().isPluginEnabled("FancyNpcs")) return;
    new me.clip.placeholderapi.expansion.PlaceholderExpansion() {
      public String getIdentifier() {
        return "darkpvp";
      }

      public String getAuthor() {
        return "DarkMC";
      }

      public String getVersion() {
        return "1.0";
      }

      public boolean persist() {
        return true;
      }

      public String onRequest(OfflinePlayer viewer, String id) {
        return viewer != null && id.equals("viewer") ? viewer.getName() : "";
      }
    }.register();
    npc(-3, 4, "Server Guide - Right Click", this::guide);
    npc(-8, 15, "Duels", this::duelMenu);
    npc(-4, 15, "Ranked", this::queue);
    npc(0, 15, "FFA", p -> ffaMenu(p, false));
    npc(4, 15, "Party", p -> party(p, new String[0]));
    npc(8, 15, "Private FFA", p -> ffaMenu(p, true));
    npc(-15, 3, "Kit Editor", p -> choose(p, k -> edit(p, k)));
    npc(-15, -3, "Settings", this::settings);
    for (int i = 0; i < 4; i++) {
      int j = i;
      npc(15, i * 4 - 6, ranks[i] + " %darkpvp_viewer%", p -> rankMenu(p, j));
    }
    npc(0, -15, "Leaderboards", this::boards);
    holograms();
    hub.spawn(
        lobby.at(hub, 0, 18).add(0, 4, 0),
        TextDisplay.class,
        d -> {
          d.setText("§5§lDARK §c§lPVP\n§fArena Plaza");
          d.setBillboard(Display.Billboard.CENTER);
        });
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
          if (role(q) == 0) q.kickPlayer("Maintenance • Please check back soon.");
      }
      return;
    }
    if (cmd.equals("dadmin")) {
      if (args.length > 0 && args[0].equals("war")) {
        adminWar(p, args);
        return;
      }
      menu(p, "Administration");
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
                .filter(e -> e.getKey().endsWith("/name") && e.getValue().equalsIgnoreCase(args[0]))
                .map(e -> e.getKey().split("/")[0])
                .findFirst()
                .orElse("")
            : q.getUniqueId().toString();
    if (id.isEmpty()
        || q != null && role(q) >= level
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
      if (time == 0 || punished(q, cmd)) {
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
              "§5"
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
            if (role(q) == 0) q.kickPlayer("Maintenance • Please check back soon.");
        }
      }
      sender.sendMessage(db.get("maintenance"));
    }
    return true;
  }

  void run(Player p, String cmd, String[] args) {
    Session a = s(p);
    if (a == null) return;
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
          choose(
              p,
              k ->
                  invite(
                      p,
                      guest,
                      "Private " + k,
                      "Private",
                      () -> enter(guest, true, new ArrayList<>(kits.base.keySet()).indexOf(k), k)));
        }
      }
      case "settings" -> settings(p);
      case "stats" -> stats(p);
      case "leaderboard" -> boards(p);
      case "kiteditor" -> choose(p, k -> edit(p, k));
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
    Rules.require(
        Alerts.valid("https://discord.com/api/webhooks/123/abc_DEF")
            && !Alerts.valid("https://discord.com.example.org/api/webhooks/123/abc"));
    Rules.require(kits.base.size() == 17 && templates.size() == 190 && combat != null);
    kits.base.forEach(
        (k, v) -> {
          String layout = kits.encode(k, v);
          Rules.require(Arrays.equals(v, kits.load(k, layout)));
        });
    Rules.require(
        npcs.size() == 13
            && Boolean.FALSE.equals(hub.getGameRuleValue(GameRules.ADVANCE_TIME))
            && Boolean.TRUE.equals(hub.getGameRuleValue(GameRules.IMMEDIATE_RESPAWN)));
    prepare(
        template("Crystal", 2, false),
        w -> {
          getLogger().info("ASYNC CHECK PASS");
          retire(w);
        },
        () -> getLogger().severe("ASYNC FAILED"));
    World w = create(template("UHC", 0, false));
    Rules.require(
        w.getBlockAt(0, 30, 0).getType() == Material.BEDROCK
            && w.getBlockAt(40, 65, 0).getType() == Material.BARRIER
            && w.getBlockAt(0, 128, 0).getType() == Material.BARRIER);
    w.getBlockAt(0, 64, 0).setType(Material.AIR);
    World fresh = create(template("UHC", 0, false));
    Rules.require(fresh.getBlockAt(0, 64, 0).getType() == Material.GRASS_BLOCK);
    retire(w);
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
            "DARKCHECK PASS • 17 kits, 190 snapshots, 13 NPCs, CombatCore, floor, walls, ceiling,"
                + " isolated UHC reset");
  }

  final Map<String, Long> warCooldown = new HashMap<>();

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
                              ca + " vs " + cb + " • " + k + " • " + Terrain.maps[i] + " BO" + n;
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
                                Component.text(prefix + label)
                                    .append(
                                        Component.text(" §a[ACCEPT]")
                                            .clickEvent(ClickEvent.runCommand("/accept")))
                                    .append(
                                        Component.text(" §c[DECLINE]")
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
    if (!p.teleport(r.t.at(r.w, 0, 0))) home(p);
    visibility();
  }

  String period(String name) {
    var date = java.time.LocalDate.now(java.time.ZoneOffset.UTC);
    return switch (name) {
      case "Daily" -> date + "/";
      case "Weekly" -> "week/" + date.with(java.time.DayOfWeek.MONDAY) + "/";
      default -> "";
    };
  }

  void timeStat(Player p, String k, int delta, boolean max) {
    for (String name : List.of("Daily", "Weekly")) {
      String key = key(p, period(name) + k);
      int current = db.num(key, k.startsWith("ELO") ? 1000 : 0);
      db.put(key, max ? Math.max(delta, current) : current + delta);
    }
  }

  void holograms() {
    for (int i = 0; i < 3; i++) {
      int index = i;
      TextDisplay display =
          hub.spawn(
              lobby.at(hub, (i - 1) * 6, -20).add(0, 3, 0),
              TextDisplay.class,
              d -> {
                d.setBillboard(Display.Billboard.CENTER);
                d.setPersistent(false);
              });
      String field = List.of("Kills", "Wins", "Kill Streak").get(i);
      Bukkit.getScheduler()
          .runTaskTimerAsynchronously(
              this,
              () -> {
                List<String> top =
                    db.data.keySet().stream()
                        .filter(id -> id.endsWith("/name"))
                        .map(id -> id.substring(0, id.length() - 4))
                        .sorted(
                            Comparator.comparingDouble((String id) -> score(id, field)).reversed())
                        .limit(3)
                        .toList();
                StringBuilder lines = new StringBuilder("§5§l" + field);
                for (String id : top)
                  lines
                      .append("\n§f")
                      .append(db.get(id + "name"))
                      .append(" §d")
                      .append((int) score(id, field));
                later(
                    1,
                    () -> {
                      if (display.isValid() && !lines.toString().equals(display.getText()))
                        display.setText(lines.toString());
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
        List.of(Terrain.maps),
        name -> {
          int id = List.of(Terrain.maps).indexOf(name);
          String path = "map/" + id + "/";
          menu(p, name);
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
                            template(k, id, false),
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
                              p.setGameMode(GameMode.SPECTATOR);
                              if (!p.teleport(new Location(w, .5, 78, .5, 0, 90))) home(p);
                              tell(p, "/spawn to return");
                            },
                            () -> {
                              if (s(p) == a) home(p);
                            });
                      }));
        });
  }

  boolean allowed(int i, String k) {
    return !"true".equals(db.get("map/" + i + "/disabled"))
        && !"true".equals(db.get("map/" + i + "/disabled/" + k));
  }

  void cosmetics(Player p) {
    menu(p, "Cosmetics");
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
                    && rooms.stream().anyMatch(r -> r.ffa() && r.w == b.getWorld()));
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
    if (safe(e.getToBlock().getLocation())
        && rooms.stream().anyMatch(r -> r.ffa() && r.w == e.getBlock().getWorld()))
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
              Terrain.maps[r.t.design],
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
                List.of(Terrain.maps).indexOf(r.map),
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
}
