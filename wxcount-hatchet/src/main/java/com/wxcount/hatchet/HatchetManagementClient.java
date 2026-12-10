/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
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
  private static final String TENANTS_PATH = "/api/v1/tenants";

  private static final String MEMBERSHIPS_PATH = "/api/v1/users/memberships";

  private static final String COOKIE_NAME = "hatchet";
  private static final int MAX_BODY_BYTES = 64 * 1024;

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
    String container = props.getExecContainerName();
    log.info(
        "[hatchet-mgmt] mintToken: tenantId={}, name={}, execContainerName='{}'",
        tenantId,
        name,
        container);
    if (container != null && !container.isBlank()) {
      log.info("[hatchet-mgmt] using CLI channel for mint");
      return mintTokenViaCli(container, tenantId, name);
    }
    log.warn(
        "[hatchet-mgmt] execContainerName is blank, falling back to REST endpoint (will get 403 in v0.89.0)");
    JsonNode body = postWithAuth(TENANTS_PATH + "/" + tenantId + "/tokens", Map.of("name", name));
    return body.get("token").asText();
  }

  private String mintTokenViaCli(String containerName, String tenantId, String name) {
    List<String> command =
        List.of(
            "docker",
            "exec",
            containerName,
            "/hatchet-admin",
            "--config",
            "/config",
            "token",
            "create",
            "--tenant-id",
            tenantId,
            "--name",
            name);
    Process process;
    try {
      process = new ProcessBuilder(command).start();
    } catch (IOException e) {
      throw new HatchetManagementException(
          "hatchet mint failed (CLI channel): docker exec IO error (docker not on PATH): container="
              + containerName,
          e);
    }
    String stdout;
    String stderr;
    int exitCode;
    try {
      stdout = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
      stderr = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
      exitCode = process.waitFor();
    } catch (IOException e) {
      process.destroyForcibly();
      throw new HatchetManagementException(
          "hatchet mint failed (CLI channel): IO error reading output", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      process.destroyForcibly();
      throw new HatchetManagementException(
          "hatchet mint failed (CLI channel): execution interrupted", e);
    }
    if (exitCode != 0) {
      throw new HatchetManagementException(
          "hatchet mint failed (CLI channel): container="
              + containerName
              + " exitCode="
              + exitCode
              + " stderr="
              + stderr.trim());
    }

    for (String line : stdout.split("\n")) {
      String trimmed = line.trim();
      if (trimmed.startsWith("Bearer ")) {
        return trimmed.substring("Bearer ".length());
      }
      if (trimmed.startsWith("eyJ")) {
        return trimmed;
      }
    }
    throw new HatchetManagementException(
        "hatchet mint failed (CLI channel): output contains no token (first line is not a JWT): container="
            + containerName);
  }

  @Override
  public void close() throws IOException {
    http.close();
  }

  private JsonNode postWithAuth(String path, Map<String, Object> payload) {
    return withAuth(path, () -> doPost(path, payload));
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
        log.debug("[hatchet-mgmt] {} ok: status={}", path, status);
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
    byte[] bytes = EntityUtils.toByteArray(entity);
    int len = Math.min(bytes.length, MAX_BODY_BYTES);
    return new String(bytes, 0, len, StandardCharsets.UTF_8);
  }

  private static String truncate(String s) {
    return s.length() > 200 ? s.substring(0, 200) + "..." : s;
  }
}
