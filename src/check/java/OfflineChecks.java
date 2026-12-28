package dark;

import java.nio.file.*;
import java.util.*;
import java.util.logging.Logger;

public class OfflineChecks {
  public static void main(String[] args) throws Exception {
    Logger log = Logger.getLogger("DarkChecks");
    Path tmp = Files.createTempDirectory("darkcore-verify");
    String file = tmp.resolve("test.db").toString();
    UUID staff = UUID.randomUUID();
    byte[] key = new byte[20];
    new java.security.SecureRandom().nextBytes(key);
    Path keys = Files.createDirectory(tmp.resolve("staff-keys"));
    Files.write(keys.resolve(staff.toString()), key);
    StaffAuth auth = new StaffAuth();
    auth.read(keys);
    long time = 1800000000000L;
    Store db = new Store(file, log);
    db.ready();
    String pin = StaffAuth.code(key, time / 30000);
    Rules.require(auth.accept(staff, pin, db, time));
    Rules.require(!auth.accept(staff, pin, db, time));
    Rules.require(!auth.accept(UUID.randomUUID(), pin, db, time));
    for (int i = 0; i < 2; i++) Rules.require(!auth.accept(staff, "invalid", db, time));
    Rules.require(!auth.accept(staff, StaffAuth.code(key, time / 30000 + 1), db, time + 30000));
    String next = StaffAuth.code(key, time / 30000 + 11);
    Rules.require(auth.accept(staff, next, db, time + 330000));
    System.out.println("PASS MFA valid, missing enrollment, replay, lockout, recovery");
    long start = System.nanoTime();
    for (int i = 0; i < 100; i++) {
      Map<String, String> profile = new HashMap<>();
      for (int k = 0; k < 17; k++) profile.put("test/" + i + "/rating/" + k, "" + (900 + i));
      db.batch(profile);
    }
    db.put("maintenance", "on");
    db.put("war-cooldown/a:b", time);
    db.close();
    Rules.require(!db.failed);
    System.out.println(
        "100 synthetic profiles and 1700 ratings committed in "
            + (System.nanoTime() - start) / 1000000
            + " ms");
    Store reopened = new Store(file, log);
    reopened.ready();
    Rules.require(
        reopened.get("maintenance").equals("on")
            && reopened.get("war-cooldown/a:b").equals("" + time));
    for (int i = 0; i < 100; i++)
      for (int k = 0; k < 17; k++)
        Rules.require(reopened.num("test/" + i + "/rating/" + k, 0) == 900 + i);
    Rules.require(!auth.accept(staff, next, reopened, time + 330000));
    String code = staff + ":Crystal:v2.test";
    reopened.batch(
        Map.of(
            staff + "/layout/Crystal/1",
            "x",
            staff + "/layout/Sword/1",
            "y",
            "code/000000",
            code,
            "shared/" + code,
            "000000",
            "official/Crystal",
            "base",
            staff + "/Kills",
            "5"));
    Rules.require(
        reopened.resetLayouts("Crystal")
            && reopened.get("code/000000").isEmpty()
            && reopened.get("shared/" + code).isEmpty()
            && reopened.get(staff + "/layout/Sword/1").equals("y"));
    Rules.require(reopened.resetLayouts(""));
    reopened.close();
    Store check = new Store(file, log);
    check.ready();
    Rules.require(
        check.get(staff + "/layout/Sword/1").isEmpty()
            && check.get("official/Crystal").equals("base")
            && check.get(staff + "/Kills").equals("5"));
    check.close();
    System.out.println("PASS transactional scoped and global reset after restart");
    Store broken = new Store(tmp.resolve("missing/db").toString(), log);
    boolean rejected = false;
    try {
      broken.ready();
    } catch (IllegalStateException e) {
      rejected = true;
    } finally {
      broken.close();
    }
    Rules.require(rejected);
    System.out.println(
        "PASS persistence, maintenance, MFA replay after reboot, war cooldown, unavailable database"
            + " rejection");
  }
}
