/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.classic.methods.HttpDelete;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Slf4j
public final class HatchetManagementClient implements AutoCloseable {

  private static final String LOGIN_PATH = "/api/v1/users/login";
  private static final String LOGOUT_PATH = "/api/v1/users/logout";
  private static final String TENANTS_PATH = "/api/v1/tenants";

  private static final String MEMBERSHIPS_PATH = "/api/v1/users/memberships";

  private static final String COOKIE_NAME = "hatchet";

  private final HatchetProperties props;
  private final CloseableHttpClient http;
  private final ObjectMapper mapper = new ObjectMapper();
  private final String baseUrl;

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile String sessionCookie;

  public HatchetManagementClient(HatchetProperties props, CloseableHttpClient http) {
    this.props = props;
    this.http = http;
    String url = props.getRestApiUrl();
    if (url == null || url.isBlank()) {
      throw new HatchetArgumentException("hatchet restApiUrl must not be empty");
    }
    this.baseUrl = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
  }

  public static HatchetManagementClient create(HatchetProperties props) {
    return new HatchetManagementClient(props, newHttpClient());
  }

  static CloseableHttpClient newHttpClient() {
    return HttpClients.custom()
        .setDefaultRequestConfig(
            RequestConfig.custom()
                .setConnectTimeout(Timeout.ofSeconds(5))
                .setResponseTimeout(Timeout.ofSeconds(10))
                .build())
        .build();
  }

  public String createTenant(String slug, String name) {
    JsonNode body =
        postWithAuth(TENANTS_PATH, Map.of("name", name, "slug", slug, "engineVersion", "V1"));
    return body.at("/metadata/id").asText();
  }

  public String createTenantOrGetExisting(String slug, String name) {
    try {
      return createTenant(slug, name);
    } catch (HatchetManagementException e) {

      if (Integer.valueOf(400).equals(e.getStatus())) {
        return findTenantIdBySlug(slug)
            .orElseThrow(
                () ->
                    new HatchetManagementException(
                        "tenant slug conflicts but no existing membership found: " + slug, e));
      }
      throw e;
    }
  }

  public java.util.Optional<String> findTenantIdBySlug(String slug) {
    JsonNode body = getWithAuth(MEMBERSHIPS_PATH);
    for (JsonNode row : body.path("rows")) {
      JsonNode tenant = row.path("tenant");
      if (slug.equals(tenant.path("slug").asText(null))) {

        return java.util.Optional.of(tenant.path("metadata").path("id").asText());
      }
    }
    return java.util.Optional.empty();
  }

  public String mintToken(String tenantId, String name) {
    log.info("[hatchet-mgmt] mintToken: tenantId={}, name={}", tenantId, name);
    JsonNode body =
        postWithAuth(TENANTS_PATH + "/" + tenantId + "/api-tokens", Map.of("name", name));
    return body.get("token").asText();
  }

  public void deleteTenant(String tenantId) {
    log.info("[hatchet-mgmt] deleteTenant: tenantId={}", tenantId);
    deleteWithAuth(TENANTS_PATH + "/" + tenantId);
  }

  @Override
  public void close() throws IOException {
    logoutQuiet();
    http.close();
  }

  @SuppressWarnings("PMD.NullAssignment")
  private void logoutQuiet() {
    String cookie = sessionCookie;
    if (cookie == null) {
      return;
    }
    HttpPost req = new HttpPost(baseUrl + LOGOUT_PATH);
    req.addHeader("Cookie", COOKIE_NAME + "=" + cookie);
    try {
      ClassicHttpResponse resp = http.execute(req);
      try {
        int status = resp.getCode();
        if (status == 401 || status == 403) {
          sessionCookie = null;
          log.info(
              "[hatchet-mgmt] logout skipped: session already invalid on engine, no row to delete:"
                  + " status={} path={}",
              status,
              LOGOUT_PATH);
        } else if (status >= 400) {
          log.warn(
              "[hatchet-mgmt] logout rejected, session row stays until engine expiry cleanup:"
                  + " status={} path={}",
              status,
              LOGOUT_PATH);
        } else {
          sessionCookie = null;
          if (log.isDebugEnabled()) {
            log.debug("[hatchet-mgmt] {} ok: status={}", LOGOUT_PATH, status);
          }
        }
      } finally {
        resp.close();
      }
    } catch (IOException | RuntimeException e) {
      log.warn(
          "[hatchet-mgmt] logout failed, session row stays until engine expiry cleanup: path="
              + LOGOUT_PATH,
          e);
    }
  }

  private JsonNode postWithAuth(String path, Map<String, Object> payload) {
    return withAuth(path, () -> doPost(path, payload));
  }

  private void deleteWithAuth(String path) {
    withAuth(
        path,
        () -> {
          doDelete(path);
          return null;
        });
  }

  private JsonNode withAuth(String path, Supplier<JsonNode> action) {
    loginIfAbsent();
    try {
      return action.get();
    } catch (HatchetUnauthorizedException e) {
      loginForce();
      try {
        return action.get();
      } catch (HatchetUnauthorizedException e2) {
        throw new HatchetManagementException(
            "hatchet management session expired and still 401 after re-login: " + path, e2);
      }
    }
  }

  private void loginIfAbsent() {
    if (sessionCookie == null) {
      loginForce();
    }
  }

  private void loginForce() {
    Map<String, Object> payload =
        Map.of("email", props.getAdminEmail(), "password", props.getAdminPassword());
    HttpPost req = new HttpPost(baseUrl + LOGIN_PATH);
    req.setEntity(new StringEntity(writeJson(payload), ContentType.APPLICATION_JSON));
    try {
      ClassicHttpResponse resp = http.execute(req);
      try {
        int status = resp.getCode();
        if (status == 401 || status == 403) {
          throw new HatchetManagementException(
              "hatchet management login rejected (invalid credentials): status="
                  + status
                  + " path="
                  + LOGIN_PATH,
              status);
        }
        if (status >= 400) {
          throw new HatchetManagementException(
              "hatchet management login failed: status=" + status + " path=" + LOGIN_PATH, status);
        }
        sessionCookie = extractSessionCookie(resp);
        readJson(resp.getEntity());
      } finally {
        resp.close();
      }
    } catch (IOException e) {
      throw new HatchetManagementException(
          "hatchet management login IO error: path=" + LOGIN_PATH, e);
    }
    log.info("[hatchet-mgmt] login ok: path={} status=200", LOGIN_PATH);
  }

  private static String extractSessionCookie(ClassicHttpResponse resp) {
    for (Header h : resp.getHeaders("Set-Cookie")) {
      String v = h.getValue();
      if (v != null && v.startsWith(COOKIE_NAME + "=")) {
        String pair = v.split(";", 2)[0];
        return pair.substring(COOKIE_NAME.length() + 1);
      }
    }
    throw new HatchetManagementException(
        "hatchet management login response missing Set-Cookie: "
            + COOKIE_NAME
            + " (engine behavior drift)");
  }

  private JsonNode doPost(String path, Map<String, Object> payload) {
    HttpPost req = new HttpPost(baseUrl + path);
    req.setEntity(new StringEntity(writeJson(payload), ContentType.APPLICATION_JSON));
    return executeAuthed(req, path);
  }

  private JsonNode doGet(String path) {
    HttpGet req = new HttpGet(baseUrl + path);
    return executeAuthed(req, path);
  }

  private void doDelete(String path) {
    HttpDelete req = new HttpDelete(baseUrl + path);
    executeAuthed(req, path);
  }

  private JsonNode getWithAuth(String path) {
    return withAuth(path, () -> doGet(path));
  }

  private JsonNode executeAuthed(HttpUriRequestBase req, String path) {
    req.addHeader("Cookie", COOKIE_NAME + "=" + sessionCookie);
    try {
      ClassicHttpResponse resp = http.execute(req);
      try {
        int status = resp.getCode();
        if (status == 401) {
          throw new HatchetUnauthorizedException(
              "hatchet management session expired: status=401 path=" + path);
        }
        if (status >= 400) {
          throw new HatchetManagementException(
              "hatchet management call failed: status=" + status + " path=" + path, status);
        }
        if (log.isDebugEnabled()) {
          log.debug("[hatchet-mgmt] {} ok: status={}", path, status);
        }
        return readJson(resp.getEntity());
      } finally {
        resp.close();
      }
    } catch (IOException e) {
      throw new HatchetManagementException("hatchet management call IO error: path=" + path, e);
    }
  }

  private String writeJson(Map<String, Object> payload) {
    try {
      return mapper.writeValueAsString(payload);
    } catch (Exception e) {
      throw new HatchetManagementException("JSON serialization failed", e);
    }
  }

  private JsonNode readJson(HttpEntity entity) {
    String body;
    try {
      body = readBody(entity);
    } catch (IOException e) {
      throw new HatchetManagementException("Failed to read response body", e);
    }
    if (body.isBlank()) {
      return mapper.createObjectNode();
    }
    try {
      return mapper.readTree(body);
    } catch (Exception e) {
      throw new HatchetManagementException("JSON deserialization failed: " + truncate(body), e);
    }
  }

  private static String readBody(HttpEntity entity) throws IOException {
    if (entity == null) {
      return "";
    }

    return new String(EntityUtils.toByteArray(entity), StandardCharsets.UTF_8);
  }

  private static String truncate(String s) {
    return s.length() > 200 ? s.substring(0, 200) + "..." : s;
  }
}
