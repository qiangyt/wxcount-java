/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.CronDto;
import com.wxcount.hatchet.sdk.HatchetRpcException;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("HatchetRestTransport")
class HatchetRestTransportTest {

  private FakeHttpClient client;
  private String baseUrl;
  private String bearerToken;

  @BeforeEach
  void setUp() {
    client = new FakeHttpClient();
    baseUrl = "http://localhost:8080";
    bearerToken = "test-token-abc123";
  }

  @Test
  @DisplayName("get request should inject Bearer token")
  void get_shouldInjectBearerToken() throws Exception {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(200, "{\"id\":\"run-123\",\"status\":\"RUNNING\"}");

    transport.get("/api/v1/runs/run-123", RunDetailDto.class);

    assertThat(client.lastRequest).isNotNull();
    assertThat(client.lastRequest.getFirstHeader("Authorization").getValue())
        .isEqualTo("Bearer " + bearerToken);
  }

  @Test
  @DisplayName("post request should inject Bearer token")
  void post_shouldInjectBearerToken() throws Exception {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(200, "{\"id\":\"cron-456\",\"name\":\"daily-job\"}");

    transport.post("/api/v1/crons", new CronCreateDto("daily-job"), CronDto.class);

    assertThat(client.lastRequest.getFirstHeader("Authorization").getValue())
        .isEqualTo("Bearer " + bearerToken);
  }

  @Test
  @DisplayName("404 response should throw HatchetRpcException with status code and error message")
  void get_404_shouldThrowHatchetRpcExceptionWithStatusAndMessage() {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(404, "{\"error\":\"run not found\"}");

    assertThatThrownBy(() -> transport.get("/api/v1/runs/nonexistent", RunDetailDto.class))
        .isInstanceOf(HatchetRpcException.class)
        .hasMessageContaining("404")
        .hasMessageContaining("run not found");
  }

  @Test
  @DisplayName("400 response should throw HatchetRpcException with status code and error message")
  void get_400_shouldThrowHatchetRpcException() {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(400, "{\"error\":\"invalid argument\"}");

    assertThatThrownBy(() -> transport.get("/api/v1/runs/bad", RunDetailDto.class))
        .isInstanceOf(HatchetRpcException.class)
        .hasMessageContaining("400")
        .hasMessageContaining("invalid argument");
  }

  @Test
  @DisplayName("401 response should throw HatchetRpcException with status code and error message")
  void get_401_shouldThrowHatchetRpcException() {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(401, "{\"error\":\"unauthorized\"}");

    assertThatThrownBy(() -> transport.get("/api/v1/runs/protected", RunDetailDto.class))
        .isInstanceOf(HatchetRpcException.class)
        .hasMessageContaining("401")
        .hasMessageContaining("unauthorized");
  }

  @Test
  @DisplayName("500 response should throw HatchetRpcException with status code and error message")
  void get_500_shouldThrowHatchetRpcException() {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(500, "{\"error\":\"internal server error\"}");

    assertThatThrownBy(() -> transport.get("/api/v1/runs/fail", RunDetailDto.class))
        .isInstanceOf(HatchetRpcException.class)
        .hasMessageContaining("500")
        .hasMessageContaining("internal server error");
  }

  @Test
  @DisplayName("502 response should throw HatchetRpcException with status code and error message")
  void get_502_shouldThrowHatchetRpcException() {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(502, "{\"error\":\"bad gateway\"}");

    assertThatThrownBy(() -> transport.get("/api/v1/runs/gateway-error", RunDetailDto.class))
        .isInstanceOf(HatchetRpcException.class)
        .hasMessageContaining("502")
        .hasMessageContaining("bad gateway");
  }

  @Test
  @DisplayName("503 response should throw HatchetRpcException with status code and error message")
  void get_503_shouldThrowHatchetRpcException() {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(503, "{\"error\":\"service unavailable\"}");

    assertThatThrownBy(() -> transport.get("/api/v1/runs/unavailable", RunDetailDto.class))
        .isInstanceOf(HatchetRpcException.class)
        .hasMessageContaining("503")
        .hasMessageContaining("service unavailable");
  }

  @Test
  @DisplayName("IO error should throw HatchetRpcException")
  void get_ioError_shouldThrowHatchetRpcException() {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setError(new IOException("connection reset"));

    assertThatThrownBy(() -> transport.get("/api/v1/runs/timeout", RunDetailDto.class))
        .isInstanceOf(HatchetRpcException.class);
  }

  @Test
  @DisplayName("200 response should return the deserialized object")
  void get_200_shouldReturnDeserializedObject() throws Exception {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(200, "{\"id\":\"run-789\",\"status\":\"COMPLETED\"}");

    RunDetailDto result = transport.get("/api/v1/runs/run-789", RunDetailDto.class);

    assertThat(result).isNotNull();
    assertThat(result.id).isEqualTo("run-789");
    assertThat(result.status).isEqualTo("COMPLETED");
  }

  @Test
  @DisplayName("request path should be joined with baseUrl")
  void requestPath_shouldCombineBaseUrl() throws Exception {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(200, "{}");

    transport.get("/api/v1/runs/test", RunDetailDto.class);

    assertThat(client.lastRequest.getUri().toString())
        .isEqualTo("http://localhost:8080/api/v1/runs/test");
  }

  @Test
  @DisplayName("encodeQueryParam - plain string should not change")
  void encodeQueryParam_plainString_shouldNotChange() {
    assertThat(HatchetRestTransport.encodeQueryParam("hello")).isEqualTo("hello");
  }

  @Test
  @DisplayName("encodeQueryParam - space should be encoded as +")
  void encodeQueryParam_space_shouldEncodeToPlus() {
    assertThat(HatchetRestTransport.encodeQueryParam("hello world")).isEqualTo("hello+world");
  }

  @Test
  @DisplayName("encodeQueryParam - accented characters should be encoded to %XX form")
  void encodeQueryParam_accentedChars_shouldEncodeToPercent() {
    assertThat(HatchetRestTransport.encodeQueryParam("héllo")).isEqualTo("h%C3%A9llo");
  }

  @Test
  @DisplayName("encodeQueryParam - special characters should be encoded correctly")
  void encodeQueryParam_specialChars_shouldEncodeCorrectly() {
    assertThat(HatchetRestTransport.encodeQueryParam("a&b=c")).isEqualTo("a%26b%3Dc");
  }

  @Test
  @DisplayName("encodeQueryParam - null should return empty string")
  void encodeQueryParam_null_shouldReturnEmptyString() {
    assertThat(HatchetRestTransport.encodeQueryParam(null)).isEmpty();
  }

  record RunDetailDto(String id, String status) {}

  record CronCreateDto(String name) {}

  record CronDto(String id, String name) {}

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
