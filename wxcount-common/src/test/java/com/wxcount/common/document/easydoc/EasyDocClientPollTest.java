package com.wxcount.common.document.easydoc;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("EasyDocClient.poll")
class EasyDocClientPollTest {

  private EasyDocClientSubmitTest.FakeHttpClient httpClient;
  private EasyDocClient client;

  @BeforeEach
  void setUp() {
    httpClient = new EasyDocClientSubmitTest.FakeHttpClient();
    EasyDocProperties props = new EasyDocProperties();
    props.setBaseUrl("https://api.easylink-ai.com");
    props.setApiKey("test-api-key");
    client = new EasyDocClient(httpClient, props);
  }

  @Test
  @DisplayName("poll PROCESSING：GET 路径/header 正确，status=PROCESSING，results=null")
  void poll_processing() {
    httpClient.setResponse(
        200, "{\"success\":true,\"data\":{\"task_id\":\"t1\",\"status\":\"PROCESSING\"}}");

    EasyDocClient.EasyDocPollResult result = client.poll("t1");

    assertEquals("PROCESSING", result.status());
    assertNull(result.results(), "PROCESSING 无 results");

    ClassicHttpRequest req = httpClient.lastRequest;
    assertEquals("GET", req.getMethod());
    assertTrue(
        req.getRequestUri().endsWith("/v1/easydoc/parse/t1"), "路径应为 /v1/easydoc/parse/{taskId}");
    assertEquals("test-api-key", req.getFirstHeader("api-key").getValue(), "应带 api-key header");
  }

  @Test
  @DisplayName("poll SUCCESS：status=SUCCESS，带 results 原始 JSON（JsonNode）")
  void poll_success_withResults() {
    httpClient.setResponse(
        200,
        "{\"success\":true,\"data\":{\"task_id\":\"t1\",\"status\":\"SUCCESS\","
            + "\"results\":[{\"file_name\":\"env_cookbook.pdf\",\"nodes\":[],\"markdown\":\"# x\"}]}}");

    EasyDocClient.EasyDocPollResult result = client.poll("t1");

    assertEquals("SUCCESS", result.status());
    assertNotNull(result.results(), "SUCCESS 应带 results");
    assertTrue(result.results().isArray(), "results 应为数组");
    assertEquals(1, result.results().size());
    assertEquals("env_cookbook.pdf", result.results().get(0).path("file_name").asString());
  }

  @Test
  @DisplayName("poll FAILED：status=FAILED（由 EasyDocParser 转永久异常；client 层如实返回状态）")
  void poll_failed() {
    httpClient.setResponse(
        200, "{\"success\":true,\"data\":{\"task_id\":\"t1\",\"status\":\"FAILED\"}}");

    EasyDocClient.EasyDocPollResult result = client.poll("t1");

    assertEquals("FAILED", result.status(), "client 层如实返回 FAILED 状态");
    assertNull(result.results(), "FAILED 无 results");
  }

  @Test
  @DisplayName("poll SUCCESS 真实 165KiB 样本：results 完整解析（101 nodes、markdown 10798 字符），不被 8KiB 截断")
  void poll_success_realSample_fullResults() throws IOException {
    String body = readResource("/parse/easydoc-sample-output.json");
    assertTrue(body.length() > 8 * 1024, "样本应大于 8 KiB 才能暴露截断缺陷，实际=" + body.length());
    httpClient.setResponse(200, body);

    EasyDocClient.EasyDocPollResult result = client.poll("t1");

    assertEquals("SUCCESS", result.status());
    assertNotNull(result.results(), "SUCCESS 应带 results");
    assertTrue(result.results().isArray(), "results 应为数组");
    assertEquals(1, result.results().size());
    assertEquals("env_cookbook.pdf", result.results().get(0).path("file_name").asString());
    assertEquals(
        101, result.results().get(0).path("nodes").size(), "results[0].nodes 应完整解析出 101 个");
    assertEquals(
        10798,
        result.results().get(0).path("markdown").asString().length(),
        "results[0].markdown 应完整解析出 10798 字符");
  }

  private static String readResource(String path) throws IOException {
    try (InputStream in = EasyDocClientPollTest.class.getResourceAsStream(path)) {
      assertNotNull(in, "测试资源不存在: " + path);
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
