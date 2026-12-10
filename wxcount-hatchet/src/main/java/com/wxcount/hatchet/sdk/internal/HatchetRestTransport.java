/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.common.json.JacksonHelper;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.classic.methods.HttpDelete;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPatch;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.classic.methods.HttpPut;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;

@SuppressWarnings({"PMD.CouplingBetweenObjects", "PMD.GodClass", "PMD.CloseResource"})
@Slf4j
public final class HatchetRestTransport {

  private static final int MAX_BODY_BYTES = 64 * 1024;

  private static final ObjectMapper HATCHET_RESPONSE_MAPPER = buildHatchetResponseMapper();

  private final String baseUrl;
  private final String bearerToken;
  private final CloseableHttpClient httpClient;

  public HatchetRestTransport(String baseUrl, String bearerToken, CloseableHttpClient httpClient) {
    if (baseUrl == null || baseUrl.isBlank()) {
      throw new HatchetArgumentException("baseUrl must not be blank");
    }
    if (bearerToken == null || bearerToken.isBlank()) {
      throw new HatchetArgumentException("bearerToken must not be blank");
    }
    if (httpClient == null) {
      throw new HatchetArgumentException("httpClient must not be null");
    }
    this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    this.bearerToken = bearerToken;
    this.httpClient = httpClient;
  }

  public <T> T get(String path, Class<T> responseType) {
    HttpGet httpGet = new HttpGet(buildUrl(path));
    httpGet.setHeader("Authorization", "Bearer " + bearerToken);
    return execute(httpGet, responseType);
  }

  public <T> T get(String path, TypeReference<T> typeReference) {
    HttpGet httpGet = new HttpGet(buildUrl(path));
    httpGet.setHeader("Authorization", "Bearer " + bearerToken);
    return executeWithTypeRef(httpGet, typeReference);
  }

  public <T> T post(String path, Object requestBody, Class<T> responseType) {
    HttpPost httpPost = new HttpPost(buildUrl(path));
    setJsonBody(httpPost, requestBody);
    httpPost.setHeader("Authorization", "Bearer " + bearerToken);
    return execute(httpPost, responseType);
  }

  public <T> T put(String path, Object requestBody, Class<T> responseType) {
    HttpPut httpPut = new HttpPut(buildUrl(path));
    setJsonBody(httpPut, requestBody);
    httpPut.setHeader("Authorization", "Bearer " + bearerToken);
    return execute(httpPut, responseType);
  }

  public <T> T patch(String path, Object requestBody, Class<T> responseType) {
    HttpPatch httpPatch = new HttpPatch(buildUrl(path));
    setJsonBody(httpPatch, requestBody);
    httpPatch.setHeader("Authorization", "Bearer " + bearerToken);
    return execute(httpPatch, responseType);
  }

  public <T> T delete(String path, Class<T> responseType) {
    HttpDelete httpDelete = new HttpDelete(buildUrl(path));
    httpDelete.setHeader("Authorization", "Bearer " + bearerToken);
    return execute(httpDelete, responseType);
  }

  private String buildUrl(String path) {
    if (path == null || path.isBlank()) {
      throw new HatchetArgumentException("path must not be blank");
    }
    if (path.startsWith("http://") || path.startsWith("https://")) {
      return path;
    }
    return baseUrl + path;
  }

  static String encodeQueryParam(String value) {
    if (value == null) {
      return "";
    }
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  static void requireTenantId(String tenantId, String forWhat) {
    if (tenantId == null || tenantId.isBlank()) {
      throw new HatchetArgumentException(
          "tenantId must not be null or blank for " + forWhat + " (tenant-scoped endpoint)");
    }
  }

  private void setJsonBody(
      org.apache.hc.client5.http.classic.methods.HttpUriRequestBase req, Object body) {
    String json = JacksonHelper.str(body);
    if (json == null) {
      json = "null";
    }
    req.setEntity(new StringEntity(json, ContentType.APPLICATION_JSON));
  }

  private <T> T execute(
      org.apache.hc.client5.http.classic.methods.HttpUriRequestBase req, Class<T> responseType) {
    try {
      return httpClient.execute(req, response -> handleResponse(response, req, responseType));
    } catch (IOException e) {
      throw new HatchetRpcException(
          "HTTP call failed: " + req.getMethod() + " " + safeGetUri(req), e);
    }
  }

  private <T> T executeWithTypeRef(
      org.apache.hc.client5.http.classic.methods.HttpUriRequestBase req,
      TypeReference<T> typeReference) {
    try {
      return httpClient.execute(
          req, response -> handleResponseWithTypeRef(response, req, typeReference));
    } catch (IOException e) {
      throw new HatchetRpcException(
          "HTTP call failed: " + req.getMethod() + " " + safeGetUri(req), e);
    }
  }

  private <T> T handleResponse(
      org.apache.hc.core5.http.ClassicHttpResponse response,
      org.apache.hc.client5.http.classic.methods.HttpUriRequestBase req,
      Class<T> responseType)
      throws IOException {
    int status = response.getCode();
    HttpEntity entity = response.getEntity();
    String body = readBody(entity);
    if (status >= 400) {

      String message = "HTTP " + status + " from " + safeGetUri(req);
      if (body != null && !body.isBlank()) {
        message += ": " + body;
      }
      throw new HatchetRpcException(message, null);
    }
    if (responseType == Void.class || responseType == void.class) {
      return null;
    }

    return HATCHET_RESPONSE_MAPPER.readValue(body, responseType);
  }

  private <T> T handleResponseWithTypeRef(
      org.apache.hc.core5.http.ClassicHttpResponse response,
      org.apache.hc.client5.http.classic.methods.HttpUriRequestBase req,
      TypeReference<T> typeReference)
      throws IOException {
    int status = response.getCode();
    HttpEntity entity = response.getEntity();
    String body = readBody(entity);
    if (status >= 400) {

      String message = "HTTP " + status + " from " + safeGetUri(req);
      if (body != null && !body.isBlank()) {
        message += ": " + body;
      }
      throw new HatchetRpcException(message, null);
    }

    log.info("[hatchet-rest] response body: {}", body);
    return HATCHET_RESPONSE_MAPPER.readValue(body, typeReference);
  }

  private static String safeGetUri(
      org.apache.hc.client5.http.classic.methods.HttpUriRequestBase req) {
    try {
      return req.getUri().toString();
    } catch (java.net.URISyntaxException e) {
      return req.getRequestUri();
    }
  }

  private static ObjectMapper buildHatchetResponseMapper() {
    return new ObjectMapper()
        .rebuild()
        .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
        .build();
  }

  static String readBody(HttpEntity entity) throws IOException {
    if (entity == null) {
      return "";
    }
    byte[] bytes = EntityUtils.toByteArray(entity);
    int len = Math.min(bytes.length, MAX_BODY_BYTES);
    return new String(bytes, 0, len, StandardCharsets.UTF_8)
        + (bytes.length > MAX_BODY_BYTES ? "...[truncated]" : "");
  }
}
