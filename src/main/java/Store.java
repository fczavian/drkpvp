package dark;

import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Logger;

class Store {
  final Map<String, String> data = new ConcurrentHashMap<>();
  final ExecutorService worker = Executors.newSingleThreadExecutor();
  Connection db;
  volatile boolean failed;
  Logger log;
  final Future<?> opening;

  Store(String path, Logger logger) {
    log = logger;
    opening =
        worker.submit(
            () -> {
              try {
                db = DriverManager.getConnection("jdbc:sqlite:" + path);
                try (var s = db.createStatement()) {
                  s.execute("pragma journal_mode=WAL");
                  s.execute(
                      "create table if not exists records(k text primary key,v text not null)");
                  try (var r = s.executeQuery("select k,v from records")) {
                    while (r.next()) data.put(r.getString(1), r.getString(2));
                  }
                }
              } catch (Exception e) {
                throw new IllegalStateException(e);
              }
            });
  }

  void ready() {
    try {
      opening.get();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  String get(String k) {
    return data.getOrDefault(k, "");
  }

  int num(String k, int def) {
    return Integer.parseInt(data.getOrDefault(k, "" + def));
  }

  void put(String k, Object value) {
    batch(Map.of(k, value.toString()));
  }

  void batch(Map<String, String> m) {
    if (failed) throw new IllegalStateException("Storage offline");
    var copy = Map.copyOf(m);
    data.putAll(copy);
    worker.execute(
        () -> {
          try (var s = db.prepareStatement("insert or replace into records values(?,?)")) {
            db.setAutoCommit(false);
            for (var e : copy.entrySet()) {
              s.setString(1, e.getKey());
              s.setString(2, e.getValue());
              s.addBatch();
            }
            s.executeBatch();
            db.commit();
          } catch (Exception e) {
            failed = true;
            log.severe(e.toString());
            try {
              db.rollback();
            } catch (Exception ignored) {
            }
          }
        });
  }

  static boolean affected(String key, String value, String scope) {
    if (key.startsWith("code/") || key.startsWith("shared/")) {
      String data = key.startsWith("code/") ? value : key.substring(7);
      return scope.isEmpty() || data.contains(":" + scope + ":");
    }
    if (key.length() < 38 || key.charAt(36) != '/') return false;
    String tail = key.substring(37);
    return scope.isEmpty()
        ? tail.startsWith("layout/") || tail.startsWith("slot/")
        : tail.startsWith("layout/" + scope + "/") || tail.equals("slot/" + scope);
  }

  boolean resetLayouts(String scope) {
    if (failed) return false;
    List<String> keys = new ArrayList<>();
    data.forEach(
        (k, v) -> {
          if (affected(k, v, scope)) keys.add(k);
        });
    try {
      worker
          .submit(
              () -> {
                if (failed) throw new SQLException("Storage offline");
                try (var statement = db.prepareStatement("delete from records where k=?")) {
                  db.setAutoCommit(false);
                  for (String k : keys) {
                    statement.setString(1, k);
                    statement.addBatch();
                  }
                  statement.executeBatch();
                  db.commit();
                } catch (SQLException ex) {
                  db.rollback();
                  throw ex;
                }
                return true;
              })
          .get();
      keys.forEach(data::remove);
      return true;
    } catch (Exception e) {
      failed = true;
      log.severe(e.toString());
      return false;
    }
  }

  void close() {
    worker.submit(
        () -> {
          db.close();
          return true;
        });
    worker.shutdown();
    try {
      worker.awaitTermination(10, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
