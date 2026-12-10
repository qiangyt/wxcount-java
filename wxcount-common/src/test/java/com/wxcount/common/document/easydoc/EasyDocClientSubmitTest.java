/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.easydoc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.http.message.BasicClassicHttpResponse;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("EasyDocClient.submit")
class EasyDocClientSubmitTest {

  private FakeHttpClient httpClient;
  private EasyDocProperties props;
  private EasyDocClient client;

  @BeforeEach
  void setUp() {
    httpClient = new FakeHttpClient();
    props = new EasyDocProperties();
    props.setBaseUrl("https://api.easylink-ai.com");
    props.setApiKey("test-api-key");
    props.setParseMode("pro");
    client = new EasyDocClient(httpClient, props);
  }

  @Test
  @DisplayName(
      "submit success: POST multipart with files/mode + api-key header, parses data.task_id")
  void submit_success() throws Exception {
    httpClient.setResponse(200, "{\"success\":true,\"data\":{\"task_id\":\"b_parse_abc-123\"}}");

    byte[] pdf = "%PDF-1.4 fake".getBytes(StandardCharsets.UTF_8);
    String taskId = client.submit(pdf, "env_cookbook.pdf", "pro");

    assertEquals("b_parse_abc-123", taskId, "should parse data.task_id");

    ClassicHttpRequest req = httpClient.lastRequest;
    assertEquals("POST", req.getMethod());
    assertTrue(
        req.getRequestUri().endsWith("/v1/easydoc/parse"), "path should be /v1/easydoc/parse");
    assertEquals(
        "test-api-key", req.getFirstHeader("api-key").getValue(), "should have api-key header");

    String body = new String(httpClient.lastRequestBody, StandardCharsets.UTF_8);
    assertTrue(body.contains("name=\"files\""), "multipart should contain files field");
    assertTrue(
        body.contains("filename=\"env_cookbook.pdf\""), "files field should carry file name");
    assertTrue(body.contains("name=\"mode\""), "multipart should contain mode field");
    assertTrue(body.contains("pro"), "mode field value should be pro");
  }

  @Test
  @DisplayName("submit 401: api-key expired -> permanent EasyDocPermanentException")
  void submit_401_permanent() {
    httpClient.setResponse(401, "{\"success\":false,\"error\":\"unauthorized\"}");
    byte[] pdf = "x".getBytes(StandardCharsets.UTF_8);

    EasyDocPermanentException e =
        assertThrows(EasyDocPermanentException.class, () -> client.submit(pdf, "a.pdf", "pro"));
    assertTrue(e.isPermanent(), "401 should be classified as permanent error");
  }

  @Test
  @DisplayName("submit 400: unsupported format/bad params -> permanent EasyDocPermanentException")
  void submit_400_permanent() {
    httpClient.setResponse(400, "{\"success\":false,\"error\":\"bad request\"}");
    byte[] pdf = "x".getBytes(StandardCharsets.UTF_8);

    EasyDocPermanentException e =
        assertThrows(EasyDocPermanentException.class, () -> client.submit(pdf, "a.pdf", "pro"));
    assertTrue(e.isPermanent(), "400 should be classified as permanent error");
  }

  @Test
  @DisplayName("submit 429: rate limited -> transient EasyDocException (not permanent)")
  void submit_429_transient() {
    httpClient.setResponse(429, "{\"success\":false,\"error\":\"rate limited\"}");
    byte[] pdf = "x".getBytes(StandardCharsets.UTF_8);

    EasyDocException e =
        assertThrows(EasyDocException.class, () -> client.submit(pdf, "a.pdf", "pro"));
    assertTrue(
        !(e instanceof EasyDocPermanentException) && !e.isPermanent(),
        "429 should be classified as transient error");
  }

  @Test
  @DisplayName("submit 5xx: server-side failure -> transient EasyDocException")
  void submit_5xx_transient() {
    httpClient.setResponse(503, "{\"success\":false,\"error\":\"upstream\"}");
    byte[] pdf = "x".getBytes(StandardCharsets.UTF_8);

    EasyDocException e =
        assertThrows(EasyDocException.class, () -> client.submit(pdf, "a.pdf", "pro"));
    assertTrue(
        !(e instanceof EasyDocPermanentException) && !e.isPermanent(),
        "5xx should be classified as transient error");
  }

  @Test
  @DisplayName("submit network IOException: -> transient EasyDocException")
  void submit_ioError_transient() {
    httpClient.setError(new IOException("connection reset"));
    byte[] pdf = "x".getBytes(StandardCharsets.UTF_8);

    EasyDocException e =
        assertThrows(EasyDocException.class, () -> client.submit(pdf, "a.pdf", "pro"));
    assertTrue(
        !(e instanceof EasyDocPermanentException) && !e.isPermanent(),
        "network error should be classified as transient error");
  }

  static final class FakeHttpClient extends CloseableHttpClient {

    private CloseableHttpResponse response;
    private IOException error;
    ClassicHttpRequest lastRequest;
    byte[] lastRequestBody;

    void setResponse(int status, String body) {
      BasicClassicHttpResponse basic = new BasicClassicHttpResponse(status);
      basic.setEntity(new StringEntity(body, StandardCharsets.UTF_8));
      this.response = CloseableHttpResponse.adapt(basic);
    }

    void setError(IOException error) {
      this.error = error;
    }

    @Override
    protected CloseableHttpResponse doExecute(
        HttpHost target, ClassicHttpRequest request, HttpContext context) throws IOException {
      this.lastRequest = request;
      if (request.getEntity() != null) {
        this.lastRequestBody = EntityUtils.toByteArray(request.getEntity());
      }
      if (error != null) {
        throw error;
      }
      return response;
    }

    @Override
    public void close() throws IOException {

    }

    @Override
    public void close(org.apache.hc.core5.io.CloseMode closeMode) {

    }
  }
}
