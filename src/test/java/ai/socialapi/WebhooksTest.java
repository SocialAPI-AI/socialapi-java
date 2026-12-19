package ai.socialapi;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class WebhooksTest {
  // Reference vector shared by every SDK: HMAC-SHA256("whsec_test", "1700000000." + body).
  private static final String SECRET = "whsec_test";
  private static final byte[] BODY = "{\"event\":\"comment.received\"}".getBytes(UTF_8);
  private static final String SIGNATURE =
      "sha256=a1c084394bcdc1743e02d34447378108cde7b6ac0c963bd211e97ba76bb3f3bf";
  private static final Instant SENT = Instant.ofEpochSecond(1700000000);

  private static final Function<String, String> HEADERS = headers("1700000000", SIGNATURE);

  private static Function<String, String> headers(String timestamp, String signature) {
    return Map.of("X-SocialAPI-Timestamp", timestamp, "X-SocialAPI-Signature-V2", signature)::get;
  }

  private static boolean verifyAt(
      String secret, byte[] body, Function<String, String> headers, Instant now) {
    return Webhooks.verifyAt(secret, body, headers, Webhooks.DEFAULT_TOLERANCE, now);
  }

  @Test
  void acceptsAValidDelivery() {
    assertTrue(verifyAt(SECRET, BODY, HEADERS, SENT.plusSeconds(60)));
    assertTrue(verifyAt(SECRET, BODY, HEADERS, SENT.plusSeconds(300)));
  }

  @Test
  void rejectsAWrongSecret() {
    assertFalse(verifyAt("wrong", BODY, HEADERS, SENT));
  }

  @Test
  void rejectsATamperedBody() {
    assertFalse(verifyAt(SECRET, "{}".getBytes(UTF_8), HEADERS, SENT));
  }

  @Test
  void rejectsATimestampOutsideTheTolerance() {
    assertFalse(verifyAt(SECRET, BODY, HEADERS, SENT.plusSeconds(360)));
    assertFalse(verifyAt(SECRET, BODY, HEADERS, SENT.minusSeconds(360)));
  }

  @Test
  void rejectsAMissingOrMalformedHeader() {
    assertFalse(verifyAt(SECRET, BODY, Map.of("X-SocialAPI-Signature-V2", SIGNATURE)::get, SENT));
    assertFalse(verifyAt(SECRET, BODY, Map.of("X-SocialAPI-Timestamp", "1700000000")::get, SENT));
    assertFalse(verifyAt(SECRET, BODY, headers("yesterday", SIGNATURE), SENT));
  }

  @Test
  void publicMethodsUseTheClockAndTheGivenTolerance() {
    assertFalse(Webhooks.verify(SECRET, BODY, HEADERS));
    assertTrue(Webhooks.verify(SECRET, BODY, HEADERS, Duration.ofDays(36500)));
  }
}
