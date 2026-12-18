package ai.socialapi;

// Hand-written: survives regeneration.

import static java.nio.charset.StandardCharsets.UTF_8;

import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.function.Function;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Checks that a webhook delivery comes from SocialAPI. */
public final class Webhooks {
  /** How far a delivery's timestamp may be from now. */
  public static final Duration DEFAULT_TOLERANCE = Duration.ofMinutes(5);

  private Webhooks() {}

  /** Same as {@link #verify(String, byte[], Function, Duration)} with {@link #DEFAULT_TOLERANCE}. */
  public static boolean verify(String secret, byte[] body, Function<String, String> header) {
    return verify(secret, body, header, DEFAULT_TOLERANCE);
  }

  /**
   * Checks the X-SocialAPI-Signature-V2 and X-SocialAPI-Timestamp headers of a delivery against your
   * endpoint secret.
   *
   * @param secret the endpoint secret
   * @param body the raw request body, before any JSON decoding
   * @param header returns the value of the named request header, or null; the name's case must not matter
   * @param tolerance how far the timestamp may be from now
   * @return true when the delivery is authentic and recent
   */
  public static boolean verify(
      String secret, byte[] body, Function<String, String> header, Duration tolerance) {
    return verifyAt(secret, body, header, tolerance, Instant.now());
  }

  static boolean verifyAt(
      String secret, byte[] body, Function<String, String> header, Duration tolerance, Instant now) {
    String timestamp = header.apply("X-SocialAPI-Timestamp");
    String signature = header.apply("X-SocialAPI-Signature-V2");
    if (timestamp == null || signature == null) {
      return false;
    }
    double ageMillis;
    try {
      ageMillis = now.toEpochMilli() - Long.parseLong(timestamp) * 1000.0;
    } catch (NumberFormatException e) {
      return false;
    }
    if (Math.abs(ageMillis) > tolerance.toMillis()) {
      return false;
    }
    String expected = "sha256=" + hmacSha256(secret, timestamp + ".", body);
    return MessageDigest.isEqual(expected.getBytes(UTF_8), signature.getBytes(UTF_8));
  }

  private static String hmacSha256(String secret, String prefix, byte[] body) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(UTF_8), "HmacSHA256"));
      mac.update(prefix.getBytes(UTF_8));
      return String.format("%064x", new BigInteger(1, mac.doFinal(body)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e); // every Java runtime has HmacSHA256
    }
  }
}
