# SocialAPI Java SDK

Official Java client for the [SocialAPI](https://social-api.ai) REST API. Requires Java 11 or newer.

## Install

The package is not published yet. The two ways below work from the first release, v0.1.0.

With [JitPack](https://jitpack.io), in `pom.xml`:

```xml
<repositories>
  <repository>
    <id>jitpack.io</id>
    <url>https://jitpack.io</url>
  </repository>
</repositories>

<dependency>
  <groupId>com.github.SocialAPI-AI</groupId>
  <artifactId>socialapi-java</artifactId>
  <version>v0.1.0</version>
</dependency>
```

With the jar of a [GitHub Release](https://github.com/SocialAPI-AI/socialapi-java/releases): download it, add it to your local Maven repository, then depend on `ai.social-api:socialapi:0.1.0`.

```bash
mvn org.apache.maven.plugins:maven-install-plugin:3.1.4:install-file -Dfile=socialapi-0.1.0.jar
```

The SDK is not on Maven Central, which requires a paid plan.

## First call

```java
import ai.socialapi.ApiClient;
import ai.socialapi.ApiException;
import ai.socialapi.SocialApi;
import ai.socialapi.api.BrandsApi;

public class Example {
  public static void main(String[] args) {
    ApiClient client = SocialApi.client("sapi_key_...");
    try {
      new BrandsApi(client).listBrands().getData().forEach(brand -> System.out.println(brand.getName()));
    } catch (ApiException e) {
      System.err.println(e.getCode() + " " + e.getResponseBody());
    }
  }
}
```

Every group of endpoints is a class of `ai.socialapi.api` that takes the client. The API reference is at [docs.social-api.ai](https://docs.social-api.ai).

A request fails when no response starts within 60 seconds. Change that with `client.setReadTimeout(Duration.ofMinutes(5))` before you create the API classes. The SDK never repeats a failed write.

In a request body, an optional field you do not set is not sent, and a required one is sent as null. Where the API accepts null, setting a field to null sends null. An enum value that this version does not know reads as `UNKNOWN_DEFAULT_OPEN_API`.

## Errors

A response outside 2xx throws `ApiException`. `getCode()` is the HTTP status and `getResponseBody()` the JSON error body. When no response arrives, `getCode()` is 0 and `getCause()` says why.

## Verifying webhooks

```java
import ai.socialapi.Webhooks;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;

public class WebhookHandler implements HttpHandler {
  @Override
  public void handle(HttpExchange exchange) throws IOException {
    byte[] body = exchange.getRequestBody().readAllBytes();
    boolean valid = Webhooks.verify("whsec_...", body, exchange.getRequestHeaders()::getFirst);
    exchange.sendResponseHeaders(valid ? 200 : 401, -1);
    exchange.close();
  }
}
```

Pass the raw request body, before JSON decoding. The last argument looks up a request header by name: in a servlet it is `request::getHeader`. Deliveries older than 5 minutes are rejected.

## How this package is built

The code under `src/main/java` is generated from the API's OpenAPI spec by [OpenAPI Generator](https://github.com/OpenAPITools/openapi-generator), except `SocialApi.java` and `Webhooks.java`. Do not edit it: every release regenerates it with `scripts/generate.sh`. Releases are fully automated by `.github/workflows/release.yml`, and versions follow semver from the spec diff.
