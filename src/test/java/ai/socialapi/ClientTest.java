package ai.socialapi;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ai.socialapi.api.AccountsApi;
import ai.socialapi.api.MediaApi;
import ai.socialapi.api.PostsApi;
import ai.socialapi.model.ConnectRequest;
import ai.socialapi.model.Platform;
import ai.socialapi.model.PostResponse;
import ai.socialapi.model.UpdatePostRequest;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Release gate for the generated client: base URL, bearer auth, decoding, error mapping, and
 * tolerance of values the spec does not list yet. Runs against a stub server.
 */
class ClientTest {
  private static final String POST =
      "{\"id\":\"p_1\",\"status\":\"published\",\"text\":null,\"hidden\":false,\"retry_count\":0,"
          + "\"queue_id\":null,\"created_at\":\"2026-03-14T09:00:00Z\","
          + "\"updated_at\":\"2026-03-14T09:00:00Z\",\"field_from_the_future\":1,"
          + "\"targets\":[{\"platform\":\"platform_from_the_future\",\"status\":\"published\"}]}";

  private static final class Request {
    String line;
    String authorization;
    String contentType;
    String body;
  }

  private final List<Request> requests = new CopyOnWriteArrayList<>();
  private HttpServer server;
  private ApiClient client;
  private int status = 200;
  private String response = "{}";
  private boolean readsBody = true;

  @BeforeEach
  void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext(
        "/",
        exchange -> {
          Request request = new Request();
          request.line = exchange.getRequestMethod() + " " + exchange.getRequestURI();
          request.authorization = exchange.getRequestHeaders().getFirst("Authorization");
          request.contentType = exchange.getRequestHeaders().getFirst("Content-Type");
          if (readsBody) {
            request.body = new String(exchange.getRequestBody().readAllBytes(), UTF_8);
          }
          requests.add(request);
          byte[] bytes = response.getBytes(UTF_8);
          exchange.getResponseHeaders().set("Content-Type", "application/json");
          exchange.sendResponseHeaders(status, bytes.length);
          exchange.getResponseBody().write(bytes);
          exchange.close();
        });
    server.start();
    String baseUrl =
        "http://" + server.getAddress().getHostString() + ":" + server.getAddress().getPort();
    client = SocialApi.client("sapi_key_test", baseUrl + "/v1");
  }

  @AfterEach
  void stopServer() {
    server.stop(0);
  }

  private void respond(int status, String body) {
    this.status = status;
    this.response = body;
  }

  private Request onlyRequest() {
    assertEquals(1, requests.size());
    return requests.get(0);
  }

  @Test
  void defaultsToTheProductionUrlAndATimeout() {
    ApiClient client = SocialApi.client("sapi_key_test");
    assertEquals("https://api.social-api.ai/v1", client.getBaseUri());
    assertNotNull(client.getReadTimeout());
    assertNotNull(client.getConnectTimeout());
  }

  @Test
  void sendsTheApiKeyToTheGivenBaseUrl() throws ApiException {
    respond(200, POST);
    new PostsApi(client).getPost("p_1");
    assertEquals("GET /v1/posts/p_1", onlyRequest().line);
    assertEquals("Bearer sapi_key_test", onlyRequest().authorization);
  }

  @Test
  void decodesUnknownEnumValuesUnknownFieldsAndNulls() throws ApiException {
    respond(200, POST);
    PostResponse post = new PostsApi(client).getPost("p_1");
    assertEquals("p_1", post.getId());
    assertNull(post.getText());
    assertNull(post.getQueueId());
    assertEquals(Platform.UNKNOWN_DEFAULT_OPEN_API, post.getTargets().get(0).getPlatform());
  }

  @Test
  void surfacesADocumentedError() {
    String body =
        "{\"error\":{\"code\":\"post.not_found\",\"message\":\"Post not found\"},\"request_id\":\"req_1\"}";
    respond(404, body);
    ApiException e =
        assertThrows(ApiException.class, () -> new PostsApi(client).getPost("p_1"));
    assertEquals(404, e.getCode());
    assertEquals(body, e.getResponseBody());
  }

  @Test
  void surfacesAnUndocumentedError() {
    respond(500, "{\"error\":{\"code\":\"internal\",\"message\":\"boom\"},\"request_id\":\"req_2\"}");
    ApiException e =
        assertThrows(ApiException.class, () -> new PostsApi(client).getPost("p_1"));
    assertEquals(500, e.getCode());
    assertTrue(e.getResponseBody().contains("boom"));
  }

  @Test
  void sendsOnlyTheFieldsThatAreSet() throws ApiException {
    respond(200, POST);
    new PostsApi(client).updatePost("p_1", new UpdatePostRequest().text("new"));
    assertEquals("PATCH /v1/posts/p_1", onlyRequest().line);
    assertEquals("{\"text\":\"new\"}", onlyRequest().body);
  }

  @Test
  void sendsAnExplicitNull() throws ApiException {
    respond(200, POST);
    new PostsApi(client).updatePost("p_1", new UpdatePostRequest().queueId(null));
    assertEquals("{\"queue_id\":null}", onlyRequest().body);
  }

  @Test
  void decodesASecondSuccessStatus() throws ApiException {
    respond(202, "{\"auth_url\":\"https://example.com/oauth\",\"message\":\"m\",\"state\":\"s\"}");
    String authUrl =
        new AccountsApi(client)
            .connectAccount(new ConnectRequest().platform(Platform.INSTAGRAM))
            .getAuthUrl();
    assertEquals("https://example.com/oauth", authUrl);
  }

  @Test
  void decodesIntegersAbove32Bits() throws ApiException {
    respond(200, "{\"count\":1,\"limit_bytes\":10737418240,\"used_bytes\":5368709120}");
    assertEquals(5368709120L, new MediaApi(client).getMediaStorage().getUsedBytes());
  }

  @Test
  void uploadsAFile(@TempDir Path dir) throws Exception {
    respond(201, "{\"media_id\":\"m_1\"}");
    Path file = Files.writeString(dir.resolve("photo.png"), "file content");
    assertEquals("m_1", new MediaApi(client).uploadMedia(file.toFile()).getMediaId());
    Request request = onlyRequest();
    assertEquals("POST /v1/media/upload", request.line);
    assertTrue(request.contentType.startsWith("multipart/form-data"), request.contentType);
    assertTrue(request.body.contains("name=\"file\"; filename=\"photo.png\""), request.body);
    assertTrue(request.body.contains("Content-Type: image/png"), request.body);
    assertTrue(request.body.contains("\r\n\r\nfile content\r\n"), request.body);
  }

  // Several MB, so that the body fits in no socket or pipe buffer.
  private static Path largeFile(Path dir) throws IOException {
    return Files.write(dir.resolve("video.mp4"), new byte[5_000_000]);
  }

  private static void assertNoThreadIsLeftInTheApiClasses() {
    Thread.getAllStackTraces()
        .forEach(
            (thread, stack) -> {
              for (StackTraceElement frame : stack) {
                assertFalse(
                    frame.getClassName().startsWith("ai.socialapi.api."), thread + " in " + frame);
              }
            });
  }

  @Test
  void leavesNoThreadBehindWhenAnUploadCannotConnect(@TempDir Path dir) throws IOException {
    Path file = largeFile(dir);
    ApiClient refused = SocialApi.client("sapi_key_test", "http://127.0.0.1:1/v1");
    ApiException e =
        assertThrows(
            ApiException.class, () -> new MediaApi(refused).uploadMedia(file.toFile()));
    assertEquals(0, e.getCode());
    assertNoThreadIsLeftInTheApiClasses();
  }

  @Test
  void leavesNoThreadBehindWhenTheServerRefusesAnUploadUnread(@TempDir Path dir)
      throws IOException {
    Path file = largeFile(dir);
    respond(401, "{}");
    readsBody = false;
    // No assertion on the code: the client can see the closed connection before the 401.
    assertThrows(ApiException.class, () -> new MediaApi(client).uploadMedia(file.toFile()));
    assertNoThreadIsLeftInTheApiClasses();
  }

  @Test
  void reportsAFileItCannotRead(@TempDir Path dir) {
    ApiException e =
        assertThrows(
            ApiException.class,
            () -> new MediaApi(client).uploadMedia(dir.resolve("missing.png").toFile()));
    assertInstanceOf(IOException.class, e.getCause());
    assertEquals(0, requests.size());
  }

  @Test
  void neverRetriesAWrite() {
    respond(503, "{}");
    ApiException e =
        assertThrows(
            ApiException.class,
            () -> new PostsApi(client).updatePost("p_1", new UpdatePostRequest().text("new")));
    assertEquals(503, e.getCode());
    assertEquals(1, requests.size());
  }
}
