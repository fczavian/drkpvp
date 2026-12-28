package dark;

import java.util.*;

public class Rules {
  static long duration(String s, int role, boolean ban) {
    if (!s.matches("[1-9][0-9]{0,6}(mo|[smhdw])")) return 0;
    long sec =
        Long.parseLong(s.replaceAll("[a-z]", ""))
            * switch (s.replaceAll("[0-9]", "")) {
              case "mo" -> 2592000L;
              case "w" -> 604800L;
              case "d" -> 86400L;
              case "h" -> 3600L;
              case "m" -> 60L;
              default -> 1L;
            };
    int days = role < 1 ? 0 : ban ? (role == 1 ? 0 : role == 2 ? 14 : 60) : role == 1 ? 1 : 7;
    return sec > days * 86400L ? 0 : sec * 1000;
  }

  static int elo(int a, int b) {
    return (int) Math.round(32 / (1 + Math.pow(10, (a - b) / 400.0)));
  }

  static boolean valid(int[] layout, int count) {
    return layout.length == count
        && Arrays.stream(layout).distinct().count() == count
        && Arrays.stream(layout).allMatch(i -> i >= 0 && i < 41);
  }

  static void require(boolean b) {
    if (!b) throw new AssertionError();
  }

  public static void main(String[] args) {
    require(
        duration("2mo", 3, true) == 5184000000L
            && duration("61d", 4, true) == 0
            && duration("2d", 1, false) == 0
            && duration("1s", 1, true) == 0
            && duration("1w", 2, false) == 604800000);
    require(
        !valid(new int[] {1, 1}, 2) && !valid(new int[] {41}, 1) && valid(new int[] {0, 40}, 2));
    for (int i = 0; i < 100000; i++) require(elo(i % 2000, 1000) + elo(1000, i % 2000) == 32);
    System.out.println("Moderation, layout and rating checks passed");
  }
}
