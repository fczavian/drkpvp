package dark;

import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

final class StaffAuth {
  final Map<UUID, byte[]> keys = new HashMap<>();

  void read(Path dir) throws Exception {
    Files.createDirectories(dir);
    try (var files = Files.list(dir)) {
      for (Path p : files.toList()) {
        if (!p.getFileName().toString().matches("[0-9a-f-]{36}")) continue;
        byte[] k = Files.readAllBytes(p);
        if (k.length != 20) throw new IllegalStateException("Invalid staff key");
        keys.put(UUID.fromString(p.getFileName().toString()), k);
      }
    }
  }

  static String code(byte[] secret, long step) {
    try {
      Mac mac = Mac.getInstance("HmacSHA1");
      mac.init(new SecretKeySpec(secret, "HmacSHA1"));
      byte[] value = mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
      int offset = value[19] & 15;
      return String.format(
          Locale.ROOT, "%06d", (ByteBuffer.wrap(value).getInt(offset) & 0x7fffffff) % 1000000);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  boolean accept(UUID id, String supplied, Store db, long now) {
    byte[] secret = keys.get(id);
    if (secret == null) return false;
    String path = id + "/mfa-";
    long step = now / 30000;
    if (Long.parseLong(db.data.getOrDefault(path + "until", "0")) > now) return false;
    for (long t = step - 1; t <= step + 1; t++) {
      if (t > Long.parseLong(db.data.getOrDefault(path + "last", "0"))
          && code(secret, t).equals(supplied)) {
        db.batch(Map.of(path + "last", "" + t, path + "attempts", "0"));
        return true;
      }
    }
    int n = db.num(path + "attempts", 0) + 1;
    if (n >= 3) db.batch(Map.of(path + "until", "" + (now + 300000), path + "attempts", "0"));
    else db.put(path + "attempts", n);
    return false;
  }
}
