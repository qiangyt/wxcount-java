/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.io.HttpClientResponseHandler;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.http.message.BasicClassicHttpResponse;
import org.apache.hc.core5.http.message.BasicHeader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HatchetManagementClientTest {

  private static final String BASE = "http://hatchet:8888";
  private static final String ADMIN_EMAIL = "admin@example.com";
  private static final String ADMIN_PASSWORD = "Admin123!!secret";
  private static final String SESSION_JWT = "session.jwt.cookie-value";
  private static final String MINTED_TOKEN = "minted.tenant.token-jwt";

  private CloseableHttpClient http;
  private HatchetManagementClient client;
  private ListAppender<ILoggingEvent> logEvents;
  private Logger clientLogger;

  @BeforeEach
  void setUp() {
    http = mock(CloseableHttpClient.class);
    HatchetProperties props = new HatchetProperties();
    props.setRestApiUrl(BASE);
    props.setAdminEmail(ADMIN_EMAIL);
    props.setAdminPassword(ADMIN_PASSWORD);
    client = new HatchetManagementClient(props, http);
    clientLogger = (Logger) LoggerFactory.getLogger(HatchetManagementClient.class);
    logEvents = new ListAppender<>();
    logEvents.start();
    clientLogger.addAppender(logEvents);
  }

  @AfterEach
  void tearDown() {
    clientLogger.detachAppender(logEvents);
  }

  private static CloseableHttpResponse response(int status, String body) {
    BasicClassicHttpResponse basic = new BasicClassicHttpResponse(status);
    basic.setEntity(new StringEntity(body, StandardCharsets.UTF_8));
    return CloseableHttpResponse.adapt(basic);
  }

  private static CloseableHttpResponse loginOkResponse() {
    BasicClassicHttpResponse basic = new BasicClassicHttpResponse(200);
    basic.addHeader(new BasicHeader("Set-Cookie", "hatchet=" + SESSION_JWT + "; Path=/; HttpOnly"));
    basic.setEntity(new StringEntity("{\"metadata\":{\"id\":\"user-1\"}}", StandardCharsets.UTF_8));
    return CloseableHttpResponse.adapt(basic);
  }

  @SafeVarargs
  private final void stubSequence(ResponseStub... stubs) throws IOException {
    List<ResponseStub> queue = new ArrayList<>(List.of(stubs));

    when(http.execute(any(ClassicHttpRequest.class), any(HttpClientResponseHandler.class)))
        .thenAnswer(
            inv -> {
              ClassicHttpRequest req = inv.getArgument(0);
              HttpClientResponseHandler<Object> handler = inv.getArgument(1);
              assertThat(queue)
                  .as("unexpected request: %s %s", req.getMethod(), req.getPath())
                  .isNotEmpty();
              ResponseStub stub = queue.remove(0);
              assertThat(req.getPath()).endsWith(stub.pathSuffix);
              return handler.handleResponse(stub.response);
            });

    when(http.execute(any(ClassicHttpRequest.class)))
        .thenAnswer(
            inv -> {
              ClassicHttpRequest req = inv.getArgument(0);
              assertThat(queue)
                  .as("unexpected request: %s %s", req.getMethod(), req.getPath())
                  .isNotEmpty();
              ResponseStub stub = queue.remove(0);
              assertThat(req.getPath()).endsWith(stub.pathSuffix);
              return stub.response;
            });
  }

  private record ResponseStub(String pathSuffix, CloseableHttpResponse response) {}

  private static String cookieHeader(ClassicHttpRequest r) {
    try {
      return r.getHeader("Cookie") == null ? null : r.getHeader("Cookie").getValue();
    } catch (Exception e) {
      return null;
    }
  }

  private static String requestBody(ClassicHttpRequest r) {
    try {
      StringEntity entity = (StringEntity) r.getEntity();
      return entity == null
          ? ""
          : new String(entity.getContent().readAllBytes(), StandardCharsets.UTF_8);
    } catch (Exception e) {
      return "";
    }
  }

  @Test
  void autoLoginBeforeFirstCall_subsequentRequestsCarryCookie() throws Exception {
    stubSequence(
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub(
            "/api/v1/tenants",
            response(
                200, "{\"metadata\":{\"id\":\"uuid-1\"},\"slug\":\"tenant-abc\",\"name\":\"n\"}")));

    String id = client.createTenant("tenant-abc", "n");

    assertThat(id).isEqualTo("uuid-1");

    verify(http, times(1))
        .execute(argThat((ClassicHttpRequest r) -> r.getPath().endsWith("/api/v1/users/login")));

    verify(http, times(1))
        .execute(
            argThat(
                (ClassicHttpRequest r) ->
                    r.getPath().endsWith("/api/v1/tenants")
                        && cookieHeader(r) != null
                        && cookieHeader(r).contains("hatchet=" + SESSION_JWT)));
  }

  @Test
  void businessCall401_reloginOnce_retrySucceeds() throws Exception {
    stubSequence(
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub("/api/v1/tenants", response(401, "{\"errors\":[\"unauthorized\"]}")),
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub(
            "/api/v1/tenants",
            response(
                200, "{\"metadata\":{\"id\":\"uuid-2\"},\"slug\":\"tenant-abc\",\"name\":\"n\"}")));

    String id = client.createTenant("tenant-abc", "n");

    assertThat(id).isEqualTo("uuid-2");

    verify(http, times(2))
        .execute(argThat((ClassicHttpRequest r) -> r.getPath().endsWith("/api/v1/users/login")));
  }

  @Test
  void still401AfterRelogin_throwsHatchetManagementException() throws Exception {
    stubSequence(
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub("/api/v1/tenants", response(401, "{}")),
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub("/api/v1/tenants", response(401, "{}")));

    assertThatThrownBy(() -> client.createTenant("tenant-abc", "n"))
        .isInstanceOf(HatchetManagementException.class);

    verify(http, times(2))
        .execute(argThat((ClassicHttpRequest r) -> r.getPath().endsWith("/api/v1/users/login")));
    verify(http, times(2))
        .execute(argThat((ClassicHttpRequest r) -> r.getPath().endsWith("/api/v1/tenants")));
  }

  @Test
  void loginFailure403_failFastNoFallback() throws Exception {
    stubSequence(
        new ResponseStub("/api/v1/users/login", response(403, "{\"errors\":[\"forbidden\"]}")));

    assertThatThrownBy(() -> client.createTenant("tenant-abc", "n"))
        .isInstanceOf(HatchetManagementException.class);

    verify(http, times(1))
        .execute(argThat((ClassicHttpRequest r) -> r.getPath().endsWith("/api/v1/users/login")));
  }

  @Test
  void createTenant_requestBodyContainsSlugAndEngineVersionV1_parsesUuid() throws Exception {
    stubSequence(
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub(
            "/api/v1/tenants",
            response(
                200,
                "{\"metadata\":{\"id\":\"uuid-test-123\"},\"slug\":\"tenant-abc\",\"name\":\"n\"}")));

    String id = client.createTenant("tenant-abc", "n");

    assertThat(id).isEqualTo("uuid-test-123");

    verify(http, times(1))
        .execute(
            argThat(
                (ClassicHttpRequest r) ->
                    r.getPath().endsWith("/api/v1/tenants")
                        && requestBody(r).contains("\"name\":\"n\"")
                        && requestBody(r).contains("\"slug\":\"tenant-abc\"")
                        && requestBody(r).contains("\"engineVersion\":\"V1\"")));
  }

  @Test
  void findTenantIdBySlug_responseOver64KBNotTruncated_targetRowAfterBoundaryStillMatches()
      throws Exception {

    StringBuilder rows = new StringBuilder();
    String filler = "f".repeat(600);
    for (int i = 0; i < 130; i++) {
      if (i > 0) {
        rows.append(',');
      }
      rows.append("{\"metadata\":{\"id\":\"m-")
          .append(i)
          .append("\"},\"user\":{},\"role\":\"OWNER\",\"tenant\":{\"metadata\":{\"id\":\"uuid-")
          .append(i)
          .append("\"},\"slug\":\"filler-tenant-")
          .append(i)
          .append("\",\"name\":\"")
          .append(filler)
          .append("\"}}");
    }
    rows.append(",{\"metadata\":{\"id\":\"m-hit\"},\"user\":{},\"role\":\"OWNER\",")
        .append(
            "\"tenant\":{\"metadata\":{\"id\":\"uuid-hit\"},\"slug\":\"tenant-abc\",\"name\":\"n\"}}");
    stubSequence(
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub("/api/v1/users/memberships", response(200, "{\"rows\":[" + rows + "]}")));

    assertThat(client.findTenantIdBySlug("tenant-abc")).contains("uuid-hit");
  }

  @Test
  void mintToken_returnsJwt() throws Exception {
    stubSequence(
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub(
            "/api/v1/tenants/uuid-1/api-tokens",
            response(200, "{\"token\":\"" + MINTED_TOKEN + "\"}")));

    String token = client.mintToken("uuid-1", "tenant-token");

    assertThat(token).isEqualTo(MINTED_TOKEN);
  }

  @Test
  void deleteTenant_deleteRequestHasNoBody_carriesCookie() throws Exception {
    stubSequence(
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub("/api/v1/tenants/uuid-1", response(200, "{}")));

    client.deleteTenant("uuid-1");

    verify(http, times(1))
        .execute(
            argThat(
                (ClassicHttpRequest r) ->
                    "DELETE".equals(r.getMethod())
                        && r.getPath().endsWith("/api/v1/tenants/uuid-1")
                        && requestBody(r).isEmpty()));

    verify(http, times(1))
        .execute(
            argThat(
                (ClassicHttpRequest r) ->
                    r.getPath().endsWith("/api/v1/tenants/uuid-1")
                        && cookieHeader(r) != null
                        && cookieHeader(r).contains(SESSION_JWT)));
  }

  @Test
  void deleteTenant_404_throwsHatchetManagementExceptionWithStatus() throws Exception {
    stubSequence(
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub("/api/v1/tenants/uuid-gone", response(404, "{\"code\":\"not_found\"}")));

    assertThatThrownBy(() -> client.deleteTenant("uuid-gone"))
        .isInstanceOf(HatchetManagementException.class)
        .hasMessageContaining("status=404");
  }

  @Test
  void password_token_notInLogs() throws Exception {
    stubSequence(
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub(
            "/api/v1/tenants",
            response(
                200, "{\"metadata\":{\"id\":\"uuid-1\"},\"slug\":\"tenant-abc\",\"name\":\"n\"}")),
        new ResponseStub(
            "/api/v1/tenants/uuid-1/api-tokens",
            response(200, "{\"token\":\"" + MINTED_TOKEN + "\"}")));

    client.createTenant("tenant-abc", "n");
    String token = client.mintToken("uuid-1", "tenant-token");
    assertThat(token).isEqualTo(MINTED_TOKEN);

    for (ILoggingEvent e : logEvents.list) {
      String msg = e.getFormattedMessage();
      assertThat(msg).doesNotContain(ADMIN_PASSWORD);
      assertThat(msg).doesNotContain(SESSION_JWT);
      assertThat(msg).doesNotContain(MINTED_TOKEN);
    }
  }

  @Test
  void close_issuesLogoutWithSessionCookie_thenClosesHttp() throws Exception {
    stubSequence(
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub(
            "/api/v1/tenants",
            response(
                200, "{\"metadata\":{\"id\":\"uuid-1\"},\"slug\":\"tenant-abc\",\"name\":\"n\"}")),
        new ResponseStub(
            "/api/v1/users/logout", response(200, "{\"metadata\":{\"id\":\"user-1\"}}")));

    client.createTenant("tenant-abc", "n");
    client.close();

    verify(http, times(1))
        .execute(
            argThat(
                (ClassicHttpRequest r) ->
                    "POST".equals(r.getMethod())
                        && r.getPath().endsWith("/api/v1/users/logout")
                        && cookieHeader(r) != null
                        && cookieHeader(r).contains("hatchet=" + SESSION_JWT)));
    verify(http).close();
  }

  @Test
  void close_logoutIoFailure_swallowed_stillClosesHttp() throws Exception {
    java.util.concurrent.atomic.AtomicBoolean loggedIn =
        new java.util.concurrent.atomic.AtomicBoolean();
    when(http.execute(any(ClassicHttpRequest.class)))
        .thenAnswer(
            inv -> {
              ClassicHttpRequest req = inv.getArgument(0);
              if (req.getPath().endsWith("/api/v1/users/login")) {
                loggedIn.set(true);
                return loginOkResponse();
              }
              if (req.getPath().endsWith("/api/v1/tenants")) {
                return response(
                    200,
                    "{\"metadata\":{\"id\":\"uuid-1\"},\"slug\":\"tenant-abc\",\"name\":\"n\"}");
              }
              assertThat(req.getPath()).endsWith("/api/v1/users/logout");
              throw new IOException("connection reset by peer");
            });

    client.createTenant("tenant-abc", "n");
    assertThatCode(client::close).doesNotThrowAnyException();

    assertThat(
            logEvents.list.stream()
                .filter(e -> e.getLevel() == Level.WARN)
                .anyMatch(e -> e.getFormattedMessage().contains("logout failed")))
        .as("logout IO failure should leave a warn log")
        .isTrue();
    verify(http).close();
  }

  @Test
  void close_logout403_skippedWithInfoLog_withoutRelogin() throws Exception {
    stubSequence(
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub(
            "/api/v1/tenants",
            response(
                200, "{\"metadata\":{\"id\":\"uuid-1\"},\"slug\":\"tenant-abc\",\"name\":\"n\"}")),
        new ResponseStub("/api/v1/users/logout", response(403, "{\"errors\":[\"forbidden\"]}")));

    client.createTenant("tenant-abc", "n");
    assertThatCode(client::close).doesNotThrowAnyException();

    assertThat(
            logEvents.list.stream()
                .filter(e -> e.getLevel() == Level.INFO)
                .anyMatch(e -> e.getFormattedMessage().contains("already invalid")))
        .as("logout 403 should leave an info log (session already invalid)")
        .isTrue();

    verify(http, times(1))
        .execute(argThat((ClassicHttpRequest r) -> r.getPath().endsWith("/api/v1/users/login")));
  }

  @Test
  void close_logout500_rejectedWithWarnLog() throws Exception {
    stubSequence(
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub(
            "/api/v1/tenants",
            response(
                200, "{\"metadata\":{\"id\":\"uuid-1\"},\"slug\":\"tenant-abc\",\"name\":\"n\"}")),
        new ResponseStub("/api/v1/users/logout", response(500, "{\"errors\":[\"boom\"]}")));

    client.createTenant("tenant-abc", "n");
    assertThatCode(client::close).doesNotThrowAnyException();

    assertThat(
            logEvents.list.stream()
                .filter(e -> e.getLevel() == Level.WARN)
                .anyMatch(e -> e.getFormattedMessage().contains("status=500")))
        .as("logout 500 should leave a warn log with status")
        .isTrue();
  }

  @Test
  void close_withoutAnyLogin_skipsLogout() throws Exception {
    assertThatCode(client::close).doesNotThrowAnyException();

    assertThat(logEvents.list.stream().anyMatch(e -> e.getFormattedMessage().contains("logout")))
        .as("no login happened, close should not log anything logout-related")
        .isFalse();
    verify(http).close();
  }

  @Test
  void close_clearsCookie_nextBusinessCallRelogins() throws Exception {
    stubSequence(
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub(
            "/api/v1/tenants",
            response(
                200, "{\"metadata\":{\"id\":\"uuid-1\"},\"slug\":\"tenant-abc\",\"name\":\"n\"}")),
        new ResponseStub("/api/v1/users/logout", response(200, "{}")),
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub(
            "/api/v1/tenants",
            response(
                200, "{\"metadata\":{\"id\":\"uuid-2\"},\"slug\":\"tenant-abc\",\"name\":\"n\"}")));

    client.createTenant("tenant-abc", "n");
    client.close();
    String id = client.createTenant("tenant-abc", "n");

    assertThat(id).isEqualTo("uuid-2");

    verify(http, times(2))
        .execute(argThat((ClassicHttpRequest r) -> r.getPath().endsWith("/api/v1/users/login")));
  }

  @Test
  void closeTwice_noSecondLogout() throws Exception {
    stubSequence(
        new ResponseStub("/api/v1/users/login", loginOkResponse()),
        new ResponseStub(
            "/api/v1/tenants",
            response(
                200, "{\"metadata\":{\"id\":\"uuid-1\"},\"slug\":\"tenant-abc\",\"name\":\"n\"}")),
        new ResponseStub("/api/v1/users/logout", response(200, "{}")));

    client.createTenant("tenant-abc", "n");
    client.close();
    assertThatCode(client::close).doesNotThrowAnyException();

    verify(http, times(1))
        .execute(argThat((ClassicHttpRequest r) -> r.getPath().endsWith("/api/v1/users/logout")));
  }

  @Test
  void logoutLogs_neverContainCookie() throws Exception {
    for (ResponseStub logoutStub :
        new ResponseStub[] {
          new ResponseStub("/api/v1/users/logout", response(200, "{}")),
          new ResponseStub("/api/v1/users/logout", response(403, "{}")),
          new ResponseStub("/api/v1/users/logout", response(500, "{}")),
        }) {
      logEvents.list.clear();
      stubSequence(
          new ResponseStub("/api/v1/users/login", loginOkResponse()),
          new ResponseStub(
              "/api/v1/tenants",
              response(
                  200,
                  "{\"metadata\":{\"id\":\"uuid-1\"},\"slug\":\"tenant-abc\",\"name\":\"n\"}")),
          logoutStub);
      client.createTenant("tenant-abc", "n");
      client.close();

      assertThat(logEvents.list.stream().anyMatch(e -> e.getFormattedMessage().contains("logout")))
          .as("logout stub=%s should leave a log", logoutStub.pathSuffix)
          .isTrue();
      for (ILoggingEvent e : logEvents.list) {
        assertThat(e.getFormattedMessage()).doesNotContain(SESSION_JWT);
      }
    }

    logEvents.list.clear();
    when(http.execute(any(ClassicHttpRequest.class)))
        .thenAnswer(
            inv -> {
              ClassicHttpRequest req = inv.getArgument(0);
              if (req.getPath().endsWith("/api/v1/users/login")) {
                return loginOkResponse();
              }
              if (req.getPath().endsWith("/api/v1/tenants")) {
                return response(
                    200,
                    "{\"metadata\":{\"id\":\"uuid-1\"},\"slug\":\"tenant-abc\",\"name\":\"n\"}");
              }
              throw new IOException("connection reset by peer");
            });
    client.createTenant("tenant-abc", "n");
    client.close();
    for (ILoggingEvent e : logEvents.list) {
      String text =
          e.getFormattedMessage()
              + (e.getThrowableProxy() == null ? "" : e.getThrowableProxy().getMessage());
      assertThat(text).doesNotContain(SESSION_JWT);
    }
  }
}
