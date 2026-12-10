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
  @DisplayName("submit 成功：POST multipart 带 files/mode + api-key header，解析 data.task_id")
  void submit_success() throws Exception {
    httpClient.setResponse(200, "{\"success\":true,\"data\":{\"task_id\":\"b_parse_abc-123\"}}");

    byte[] pdf = "%PDF-1.4 fake".getBytes(StandardCharsets.UTF_8);
    String taskId = client.submit(pdf, "env_cookbook.pdf", "pro");

    assertEquals("b_parse_abc-123", taskId, "应解析 data.task_id");

    ClassicHttpRequest req = httpClient.lastRequest;
    assertEquals("POST", req.getMethod());
    assertTrue(req.getRequestUri().endsWith("/v1/easydoc/parse"), "路径应为 /v1/easydoc/parse");
    assertEquals("test-api-key", req.getFirstHeader("api-key").getValue(), "应带 api-key header");

    String body = new String(httpClient.lastRequestBody, StandardCharsets.UTF_8);
    assertTrue(body.contains("name=\"files\""), "multipart 应含 files 字段");
    assertTrue(body.contains("filename=\"env_cookbook.pdf\""), "files 字段应带文件名");
    assertTrue(body.contains("name=\"mode\""), "multipart 应含 mode 字段");
    assertTrue(body.contains("pro"), "mode 字段值应为 pro");
  }

  @Test
  @DisplayName("submit 401：api-key 失效 → 永久 EasyDocPermanentException")
  void submit_401_permanent() {
    httpClient.setResponse(401, "{\"success\":false,\"error\":\"unauthorized\"}");
    byte[] pdf = "x".getBytes(StandardCharsets.UTF_8);

    EasyDocPermanentException e =
        assertThrows(EasyDocPermanentException.class, () -> client.submit(pdf, "a.pdf", "pro"));
    assertTrue(e.isPermanent(), "401 应分类为永久错误");
  }

  @Test
  @DisplayName("submit 400：不支持格式/参数错 → 永久 EasyDocPermanentException")
  void submit_400_permanent() {
    httpClient.setResponse(400, "{\"success\":false,\"error\":\"bad request\"}");
    byte[] pdf = "x".getBytes(StandardCharsets.UTF_8);

    EasyDocPermanentException e =
        assertThrows(EasyDocPermanentException.class, () -> client.submit(pdf, "a.pdf", "pro"));
    assertTrue(e.isPermanent(), "400 应分类为永久错误");
  }

  @Test
  @DisplayName("submit 429：限流 → 瞬时 EasyDocException（非永久）")
  void submit_429_transient() {
    httpClient.setResponse(429, "{\"success\":false,\"error\":\"rate limited\"}");
    byte[] pdf = "x".getBytes(StandardCharsets.UTF_8);

    EasyDocException e =
        assertThrows(EasyDocException.class, () -> client.submit(pdf, "a.pdf", "pro"));
    assertTrue(!(e instanceof EasyDocPermanentException) && !e.isPermanent(), "429 应分类为瞬时错误");
  }

  @Test
  @DisplayName("submit 5xx：服务端故障 → 瞬时 EasyDocException")
  void submit_5xx_transient() {
    httpClient.setResponse(503, "{\"success\":false,\"error\":\"upstream\"}");
    byte[] pdf = "x".getBytes(StandardCharsets.UTF_8);

    EasyDocException e =
        assertThrows(EasyDocException.class, () -> client.submit(pdf, "a.pdf", "pro"));
    assertTrue(!(e instanceof EasyDocPermanentException) && !e.isPermanent(), "5xx 应分类为瞬时错误");
  }

  @Test
  @DisplayName("submit 网络 IOException：→ 瞬时 EasyDocException")
  void submit_ioError_transient() {
    httpClient.setError(new IOException("connection reset"));
    byte[] pdf = "x".getBytes(StandardCharsets.UTF_8);

    EasyDocException e =
        assertThrows(EasyDocException.class, () -> client.submit(pdf, "a.pdf", "pro"));
    assertTrue(!(e instanceof EasyDocPermanentException) && !e.isPermanent(), "网络错误应分类为瞬时错误");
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
