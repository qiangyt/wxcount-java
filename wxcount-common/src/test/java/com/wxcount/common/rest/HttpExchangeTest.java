/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.rest;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.common.exception.ClientException;
import com.wxcount.common.exception.NotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.http.message.BasicClassicHttpResponse;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("HttpExchange")
class HttpExchangeTest {

  private FakeHttpClient client;
  private HttpExchange exchange;

  @BeforeEach
  void setUp() {
    client = new FakeHttpClient();
    JacksonHttpMessageSerializer serializer = new JacksonHttpMessageSerializer();
    exchange =
        new HttpExchange(
            client,
            serializer,
            new MapHeaderProvider(java.util.Map.of()),
            new DefaultRemoteErrorMapper(serializer));
  }

  @Test
  @DisplayName("get 200: deserializes the response body")
  void get_200_deserializesBody() throws Exception {
    client.setResponse(200, "{\"name\":\"foo\",\"age\":42}");
    SamplePojo result = exchange.get("http://x/y", SamplePojo.class);
    assertEquals("foo", result.name);
    assertEquals(42, result.age);
  }

  @Test
  @DisplayName("get 404: errorMapper maps to NotFoundException")
  void get_404_mapsToNotFoundException() throws Exception {
    client.setResponse(404, "{\"code\":\"IAM-1001\",\"messageKey\":\"iam.not_found\"}");
    assertThrows(NotFoundException.class, () -> exchange.get("http://x/y", SamplePojo.class));
  }

  @Test
  @DisplayName("execute IO failure: converts to ClientException")
  void execute_ioFailure_throwsClientException() {
    client.setError(new IOException("connection reset"));
    assertThrows(ClientException.class, () -> exchange.get("http://x/y", SamplePojo.class));
  }

  @Test
  @DisplayName("post: the request injects the headerProvider headers")
  void post_injectsHeaders() throws Exception {
    JacksonHttpMessageSerializer serializer = new JacksonHttpMessageSerializer();
    MapHeaderProvider headerProvider = new MapHeaderProvider(java.util.Map.of());
    headerProvider.withHeader("X-Tenant-Code", "t1");
    HttpExchange withHeader =
        new HttpExchange(
            client, serializer, headerProvider, new DefaultRemoteErrorMapper(serializer));
    client.setResponse(200, "null");
    withHeader.post("http://x/y", null, Void.class);
    assertEquals("t1", client.lastRequest.getFirstHeader("X-Tenant-Code").getValue());
  }

  @Test
  @DisplayName("resolveUrl: absolute URL passes through as-is (baseUrl ignored)")
  void resolveUrl_absoluteUrl_passthrough() {
    exchange.setBaseUrl("http://localhost:18080");
    assertEquals("http://x/y", exchange.resolveUrl("http://x/y"));
    assertEquals("https://x/y", exchange.resolveUrl("https://x/y"));
  }

  @Test
  @DisplayName(
      "resolveUrl: relative path is appended after baseUrl (base without trailing slash + path with leading slash)")
  void resolveUrl_relativePath_concatenates() {
    exchange.setBaseUrl("http://localhost:18080");
    assertEquals("http://localhost:18080/api/slots", exchange.resolveUrl("/api/slots"));
  }

  @Test
  @DisplayName("resolveUrl: base trailing slash + path leading slash -> dedup the double slash")
  void resolveUrl_baseTrailingSlash_dedupSlash() {
    exchange.setBaseUrl("http://localhost:18080/");
    assertEquals("http://localhost:18080/api/slots", exchange.resolveUrl("/api/slots"));
  }

  @Test
  @DisplayName(
      "resolveUrl: base without trailing slash + path without leading slash -> insert a slash in between")
  void resolveUrl_pathNoLeadingSlash_insertSlash() {
    exchange.setBaseUrl("http://localhost:18080");
    assertEquals("http://localhost:18080/api/slots", exchange.resolveUrl("api/slots"));
  }

  @Test
  @DisplayName("resolveUrl: relative path + blank baseUrl -> fail-fast throws BadRequestException")
  void resolveUrl_relativePathBlankBase_throws() {
    exchange.setBaseUrl(null);
    assertThrows(BadRequestException.class, () -> exchange.resolveUrl("/api/slots"));
    exchange.setBaseUrl("  ");
    assertThrows(BadRequestException.class, () -> exchange.resolveUrl("/api/slots"));
  }

  @Test
  @DisplayName("resolveUrl: blank url -> fail-fast throws BadRequestException")
  void resolveUrl_blankUrl_throws() {
    assertThrows(BadRequestException.class, () -> exchange.resolveUrl(""));
    assertThrows(BadRequestException.class, () -> exchange.resolveUrl(null));
  }

  static final class FakeHttpClient extends CloseableHttpClient {

    private CloseableHttpResponse response;
    private IOException error;
    ClassicHttpRequest lastRequest;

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
