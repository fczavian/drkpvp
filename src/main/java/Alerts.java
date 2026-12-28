package dark;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.logging.Logger;

final class Alerts {
  private final ThreadPoolExecutor queue =
      new ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS, new ArrayBlockingQueue<>(200));
  private final HttpClient client =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  static boolean valid(String url) {
    return url.matches("https://discord[.]com/api/webhooks/[0-9]+/[A-Za-z0-9_-]+");
  }

  void post(String url, String msg, Logger log) {
    if (!valid(url)) return;
    try {
      queue.execute(
          () -> {
            try {
              String escaped =
                  msg.replace("\\", "\\\\").replace("\"", "\\\"").replaceAll("[\\p{Cntrl}]", " ");
              var req =
                  HttpRequest.newBuilder(URI.create(url))
                      .timeout(Duration.ofSeconds(5))
                      .header("Content-Type", "application/json")
                      .POST(
                          HttpRequest.BodyPublishers.ofString(
                              "{\"allowed_mentions\":{\"parse\":[]},\"content\":\""
                                  + escaped
                                  + "\"}"))
                      .build();
              for (int n = 0; n < 3; n++) {
                var response = client.send(req, HttpResponse.BodyHandlers.discarding());
                if (response.statusCode() / 100 == 2) {
                  Thread.sleep(500);
                  return;
                }
                if (response.statusCode() != 429) break;
                double delay =
                    Double.parseDouble(response.headers().firstValue("Retry-After").orElse("3"));
                Thread.sleep((long) (1000 * Math.clamp(delay, 1, 120)));
              }
              log.warning("Webhook request rejected");
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
            } catch (Exception e) {
              log.warning("Webhook unavailable");
            }
          });
    } catch (RejectedExecutionException e) {
      log.warning("Alert queue full");
    }
  }

  void stop() {
    queue.shutdownNow();
  }
}
