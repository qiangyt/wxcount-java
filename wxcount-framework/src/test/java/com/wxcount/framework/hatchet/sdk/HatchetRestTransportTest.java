package com.wxcount.framework.hatchet.sdk;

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
  @DisplayName("get 请求应注入 Bearer token")
  void get_shouldInjectBearerToken() throws Exception {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(200, "{\"id\":\"run-123\",\"status\":\"RUNNING\"}");

    transport.get("/api/v1/runs/run-123", RunDetailDto.class);

    assertThat(client.lastRequest).isNotNull();
    assertThat(client.lastRequest.getFirstHeader("Authorization").getValue())
        .isEqualTo("Bearer " + bearerToken);
  }

  @Test
  @DisplayName("post 请求应注入 Bearer token")
  void post_shouldInjectBearerToken() throws Exception {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(200, "{\"id\":\"cron-456\",\"name\":\"daily-job\"}");

    transport.post("/api/v1/crons", new CronCreateDto("daily-job"), CronDto.class);

    assertThat(client.lastRequest.getFirstHeader("Authorization").getValue())
        .isEqualTo("Bearer " + bearerToken);
  }

  @Test
  @DisplayName("404 响应应抛 HatchetRpcException 含状态码和错误信息")
  void get_404_shouldThrowHatchetRpcExceptionWithStatusAndMessage() {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(404, "{\"error\":\"run not found\"}");

    assertThatThrownBy(() -> transport.get("/api/v1/runs/nonexistent", RunDetailDto.class))
        .isInstanceOf(HatchetRpcException.class)
        .hasMessageContaining("404")
        .hasMessageContaining("run not found");
  }

  @Test
  @DisplayName("400 响应应抛 HatchetRpcException 含状态码和错误信息")
  void get_400_shouldThrowHatchetRpcException() {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(400, "{\"error\":\"invalid argument\"}");

    assertThatThrownBy(() -> transport.get("/api/v1/runs/bad", RunDetailDto.class))
        .isInstanceOf(HatchetRpcException.class)
        .hasMessageContaining("400")
        .hasMessageContaining("invalid argument");
  }

  @Test
  @DisplayName("401 响应应抛 HatchetRpcException 含状态码和错误信息")
  void get_401_shouldThrowHatchetRpcException() {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(401, "{\"error\":\"unauthorized\"}");

    assertThatThrownBy(() -> transport.get("/api/v1/runs/protected", RunDetailDto.class))
        .isInstanceOf(HatchetRpcException.class)
        .hasMessageContaining("401")
        .hasMessageContaining("unauthorized");
  }

  @Test
  @DisplayName("500 响应应抛 HatchetRpcException 含状态码和错误信息")
  void get_500_shouldThrowHatchetRpcException() {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(500, "{\"error\":\"internal server error\"}");

    assertThatThrownBy(() -> transport.get("/api/v1/runs/fail", RunDetailDto.class))
        .isInstanceOf(HatchetRpcException.class)
        .hasMessageContaining("500")
        .hasMessageContaining("internal server error");
  }

  @Test
  @DisplayName("502 响应应抛 HatchetRpcException 含状态码和错误信息")
  void get_502_shouldThrowHatchetRpcException() {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(502, "{\"error\":\"bad gateway\"}");

    assertThatThrownBy(() -> transport.get("/api/v1/runs/gateway-error", RunDetailDto.class))
        .isInstanceOf(HatchetRpcException.class)
        .hasMessageContaining("502")
        .hasMessageContaining("bad gateway");
  }

  @Test
  @DisplayName("503 响应应抛 HatchetRpcException 含状态码和错误信息")
  void get_503_shouldThrowHatchetRpcException() {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(503, "{\"error\":\"service unavailable\"}");

    assertThatThrownBy(() -> transport.get("/api/v1/runs/unavailable", RunDetailDto.class))
        .isInstanceOf(HatchetRpcException.class)
        .hasMessageContaining("503")
        .hasMessageContaining("service unavailable");
  }

  @Test
  @DisplayName("IO 异常应抛 HatchetRpcException")
  void get_ioError_shouldThrowHatchetRpcException() {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setError(new IOException("connection reset"));

    assertThatThrownBy(() -> transport.get("/api/v1/runs/timeout", RunDetailDto.class))
        .isInstanceOf(HatchetRpcException.class);
  }

  @Test
  @DisplayName("200 响应应返回反序列化对象")
  void get_200_shouldReturnDeserializedObject() throws Exception {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(200, "{\"id\":\"run-789\",\"status\":\"COMPLETED\"}");

    RunDetailDto result = transport.get("/api/v1/runs/run-789", RunDetailDto.class);

    assertThat(result).isNotNull();
    assertThat(result.id).isEqualTo("run-789");
    assertThat(result.status).isEqualTo("COMPLETED");
  }

  @Test
  @DisplayName("请求路径应拼接 baseUrl")
  void requestPath_shouldCombineBaseUrl() throws Exception {

    HatchetRestTransport transport = new HatchetRestTransport(baseUrl, bearerToken, client);
    client.setResponse(200, "{}");

    transport.get("/api/v1/runs/test", RunDetailDto.class);

    assertThat(client.lastRequest.getUri().toString())
        .isEqualTo("http://localhost:8080/api/v1/runs/test");
  }

  @Test
  @DisplayName("encodeQueryParam - 普通字符串不应改变")
  void encodeQueryParam_plainString_shouldNotChange() {
    assertThat(HatchetRestTransport.encodeQueryParam("hello")).isEqualTo("hello");
  }

  @Test
  @DisplayName("encodeQueryParam - 空格应编码为 +")
  void encodeQueryParam_space_shouldEncodeToPlus() {
    assertThat(HatchetRestTransport.encodeQueryParam("hello world")).isEqualTo("hello+world");
  }

  @Test
  @DisplayName("encodeQueryParam - 中文应编码为 %XX 形式")
  void encodeQueryParam_chinese_shouldEncodeToPercent() {
    assertThat(HatchetRestTransport.encodeQueryParam("你好")).isEqualTo("%E4%BD%A0%E5%A5%BD");
  }

  @Test
  @DisplayName("encodeQueryParam - 特殊字符应正确编码")
  void encodeQueryParam_specialChars_shouldEncodeCorrectly() {
    assertThat(HatchetRestTransport.encodeQueryParam("a&b=c")).isEqualTo("a%26b%3Dc");
  }

  @Test
  @DisplayName("encodeQueryParam - null 应返回空字符串")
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
