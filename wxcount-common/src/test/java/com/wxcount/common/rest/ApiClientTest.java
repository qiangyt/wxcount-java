/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.rest;

import com.sun.net.httpserver.HttpServer;
import com.wxcount.common.exception.ClientException;
import com.wxcount.common.exception.ConflictException;
import com.wxcount.common.exception.NotFoundException;
import com.wxcount.common.exception.SystemException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.apache.hc.core5.util.Timeout;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("ApiClient")
class ApiClientTest {

  private HttpServer server;
  private String baseUrl;

  private volatile int nextStatus;
  private volatile String nextBody;
  private volatile long sleepMillis;
  private volatile String lastMethod;
  private volatile String lastPath;
  private volatile String lastBody;
  private volatile String lastAuthorization;
  private volatile String lastTenantCode;
  private volatile String lastContentType;

  @BeforeEach
  void setUp() throws IOException {
    nextStatus = 200;
    nextBody = "{\"name\":\"foo\",\"age\":42}";
    sleepMillis = 0;
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", this::handle);
    server.start();
    baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
  }

  @AfterEach
  void tearDown() {
    server.stop(0);
  }

  private void handle(com.sun.net.httpserver.HttpExchange ex) throws IOException {
    lastMethod = ex.getRequestMethod();
    lastPath = ex.getRequestURI().getPath();
    lastBody = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    lastAuthorization = ex.getRequestHeaders().getFirst("Authorization");
    lastTenantCode = ex.getRequestHeaders().getFirst("X-Tenant-Code");
    lastContentType = ex.getRequestHeaders().getFirst("Content-Type");
    if (sleepMillis > 0) {
      try {
        Thread.sleep(sleepMillis);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
    byte[] bytes = nextBody.getBytes(StandardCharsets.UTF_8);
    ex.getResponseHeaders().set("Content-Type", "application/json");
    ex.sendResponseHeaders(nextStatus, bytes.length);
    try (OutputStream os = ex.getResponseBody()) {
      os.write(bytes);
    }
  }

  @Test
  @DisplayName("get 200 via baseUrl + relative path: deserializes the response body")
  void get_200_viaBaseUrlRelativePath() throws Exception {
    try (ApiClient client = ApiClient.builder().baseUrl(baseUrl).build()) {
      SamplePojo result = client.exchange().get("/api/pojo", SamplePojo.class);
      assertEquals("foo", result.name);
      assertEquals(42, result.age);
    }
    assertEquals("GET", lastMethod);
    assertEquals("/api/pojo", lastPath);
  }

  @Test
  @DisplayName("get: absolute URL passes through as-is (bogus baseUrl untouched)")
  void get_absoluteUrl_bypassesBaseUrl() throws Exception {

    try (ApiClient client = ApiClient.builder().baseUrl("http://127.0.0.1:1").build()) {
      SamplePojo result = client.exchange().get(baseUrl + "/api/pojo", SamplePojo.class);
      assertEquals("foo", result.name);
    }
    assertEquals("/api/pojo", lastPath);
  }

  @Test
  @DisplayName("post 200: serializes the request body as JSON and deserializes the response")
  void post_200_roundTripsJson() throws Exception {
    try (ApiClient client = ApiClient.builder().baseUrl(baseUrl).build()) {
      SamplePojo result =
          client.exchange().post("/api/pojo", new SamplePojo("bar", 7), SamplePojo.class);
      assertEquals("foo", result.name);
    }
    assertEquals("POST", lastMethod);
    assertTrue(lastBody.contains("\"name\":\"bar\""), "request body: " + lastBody);
    assertTrue(lastBody.contains("\"age\":7"), "request body: " + lastBody);
    assertNotNull(lastContentType);
    assertTrue(lastContentType.startsWith("application/json"), "content-type: " + lastContentType);
  }

  @Test
  @DisplayName("basicAuth: server receives Authorization: Basic base64(user:password)")
  void basicAuth_sendsAuthorizationHeader() throws Exception {
    try (ApiClient client =
        ApiClient.builder().baseUrl(baseUrl).basicAuth("root", "secret").build()) {
      client.exchange().get("/api/pojo", SamplePojo.class);
    }
    String expected =
        "Basic "
            + Base64.getEncoder().encodeToString("root:secret".getBytes(StandardCharsets.UTF_8));
    assertEquals(expected, lastAuthorization);
  }

  @Test
  @DisplayName("bearerToken: server receives Authorization: Bearer <token>")
  void bearerToken_sendsAuthorizationHeader() throws Exception {
    try (ApiClient client = ApiClient.builder().baseUrl(baseUrl).bearerToken("tok-123").build()) {
      client.exchange().get("/api/pojo", SamplePojo.class);
    }
    assertEquals("Bearer tok-123", lastAuthorization);
  }

  @Test
  @DisplayName("defaultHeader: server receives the custom header")
  void defaultHeader_sendsCustomHeader() throws Exception {
    try (ApiClient client =
        ApiClient.builder().baseUrl(baseUrl).defaultHeader("X-Tenant-Code", "t1").build()) {
      client.exchange().get("/api/pojo", SamplePojo.class);
    }
    assertEquals("t1", lastTenantCode);
  }

  @Test
  @DisplayName("get 404 with remote ErrorResponse body: maps to NotFoundException with remote code")
  void get_404_mapsToNotFoundException() throws Exception {
    nextStatus = 404;
    nextBody =
        "{\"code\":\"KB-2006\",\"message\":\"doc missing\",\"messageKey\":\"kb.document.not_found\",\"args\":null}";
    try (ApiClient client = ApiClient.builder().baseUrl(baseUrl).build()) {
      NotFoundException ex =
          assertThrows(
              NotFoundException.class, () -> client.exchange().get("/api/pojo", SamplePojo.class));
      assertEquals("KB-2006", ex.getCode());
      assertEquals("kb.document.not_found", ex.getErrorCode().messageKey());
    }
  }

  @Test
  @DisplayName(
      "get 500 with non-ErrorResponse body: falls back to local SystemException(INTERNAL_ERROR)")
  void get_500_nonErrorResponse_fallsBackToSystemException() throws Exception {
    nextStatus = 500;
    nextBody = "<html>gateway exploded</html>";
    try (ApiClient client = ApiClient.builder().baseUrl(baseUrl).build()) {
      SystemException ex =
          assertThrows(
              SystemException.class, () -> client.exchange().get("/api/pojo", SamplePojo.class));
      assertEquals("SYS-3001", ex.getCode());
    }
  }

  @Test
  @DisplayName("timeout: server slower than responseTimeout -> ClientException(CLIENT_IO_ERROR)")
  void timeout_slowServer_throwsClientException() throws Exception {
    sleepMillis = 3000;
    try (ApiClient client =
        ApiClient.builder().baseUrl(baseUrl).timeout(Timeout.ofMilliseconds(500)).build()) {
      ClientException ex =
          assertThrows(
              ClientException.class, () -> client.exchange().get("/api/pojo", SamplePojo.class));
      assertEquals("SYS-3010", ex.getCode());
    }
  }

  @Test
  @DisplayName("custom errorMapper: overrides the default status->exception mapping")
  void customErrorMapper_overridesDefault() throws Exception {
    nextStatus = 400;
    nextBody = "{\"code\":\"X-0001\",\"message\":\"m\",\"messageKey\":\"x.m\",\"args\":null}";
    try (ApiClient client =
        ApiClient.builder()
            .baseUrl(baseUrl)
            .errorMapper(
                (status, body, reqUri) ->
                    new ConflictException(new RemoteErrorCode("CUST-0001", "cust.mapped", 409)))
            .build()) {
      ConflictException ex =
          assertThrows(
              ConflictException.class, () -> client.exchange().get("/api/pojo", SamplePojo.class));
      assertEquals("CUST-0001", ex.getCode());
    }
  }

  @Test
  @DisplayName("custom serializer: deserialize path takes over response handling")
  void customSerializer_takesOverDeserialization() throws Exception {
    HttpMessageSerializer fixed =
        new HttpMessageSerializer() {
          private final JacksonHttpMessageSerializer delegate = new JacksonHttpMessageSerializer();

          @Override
          public String serialize(Object body) {
            return delegate.serialize(body);
          }

          @Override
          public <T> T deserialize(String body, Class<T> type) {
            @SuppressWarnings("unchecked")
            T fixed1 = (T) new SamplePojo("fixed", -1);
            return fixed1;
          }

          @Override
          public <T> T deserialize(String body, tools.jackson.core.type.TypeReference<T> type) {
            return delegate.deserialize(body, type);
          }
        };
    try (ApiClient client = ApiClient.builder().baseUrl(baseUrl).serializer(fixed).build()) {
      SamplePojo result = client.exchange().get("/api/pojo", SamplePojo.class);
      assertEquals("fixed", result.name);
      assertEquals(-1, result.age);
    }
  }

  @Test
  @DisplayName("copy constructor: subclass inherits baseUrl/auth config and works")
  void copyConstructor_subclassInheritsConfig() throws Exception {
    ApiClient base = ApiClient.builder().baseUrl(baseUrl).bearerToken("tok-copied").build();
    try (ApiClient copied = new SubclassedApiClient(base)) {
      SamplePojo result = copied.exchange().get("/api/pojo", SamplePojo.class);
      assertEquals("foo", result.name);
    } finally {
      base.close();
    }
    assertEquals("Bearer tok-copied", lastAuthorization);
  }

  @Test
  @DisplayName("close: idempotent (double close does not throw)")
  void close_idempotent() throws Exception {
    ApiClient client = ApiClient.builder().baseUrl(baseUrl).build();
    client.close();

    assertDoesNotThrow(client::close);
  }

  private static final class SubclassedApiClient extends ApiClient {
    SubclassedApiClient(ApiClient other) {
      super(other);
    }
  }
}
