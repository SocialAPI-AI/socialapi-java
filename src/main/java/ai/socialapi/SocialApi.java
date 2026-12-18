package ai.socialapi;

// Hand-written: survives regeneration.

import java.time.Duration;
import java.util.Objects;

/** Creates an {@link ApiClient} that is ready to pass to any class of {@code ai.socialapi.api}. */
public final class SocialApi {
  public static final String DEFAULT_BASE_URL = "https://api.social-api.ai/v1";

  /** How long to wait for a response to start. Change it with {@link ApiClient#setReadTimeout}. */
  public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(60);

  private SocialApi() {}

  /** Returns a client for {@link #DEFAULT_BASE_URL}. */
  public static ApiClient client(String apiKey) {
    return client(apiKey, DEFAULT_BASE_URL);
  }

  /** Returns a client for another base URL, given without a trailing slash. */
  public static ApiClient client(String apiKey, String baseUrl) {
    String authorization = "Bearer " + Objects.requireNonNull(apiKey, "apiKey");
    ApiClient client = new ApiClient();
    client.updateBaseUri(baseUrl);
    client.setRequestInterceptor(request -> request.setHeader("Authorization", authorization));
    client.setReadTimeout(DEFAULT_TIMEOUT);
    client.setConnectTimeout(Duration.ofSeconds(10));
    return client;
  }
}
