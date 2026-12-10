/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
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
  @DisplayName("poll PROCESSING: GET path/header correct, status=PROCESSING, results=null")
  void poll_processing() {
    httpClient.setResponse(
        200, "{\"success\":true,\"data\":{\"task_id\":\"t1\",\"status\":\"PROCESSING\"}}");

    EasyDocPollResult result = client.poll("t1");

    assertEquals("PROCESSING", result.status());
    assertNull(result.results(), "PROCESSING has no results");

    ClassicHttpRequest req = httpClient.lastRequest;
    assertEquals("GET", req.getMethod());
    assertTrue(
        req.getRequestUri().endsWith("/v1/easydoc/parse/t1"),
        "path should be /v1/easydoc/parse/{taskId}");
    assertEquals(
        "test-api-key", req.getFirstHeader("api-key").getValue(), "should have api-key header");
  }

  @Test
  @DisplayName("poll SUCCESS: status=SUCCESS, with results raw JSON (JsonNode)")
  void poll_success_withResults() {
    httpClient.setResponse(
        200,
        "{\"success\":true,\"data\":{\"task_id\":\"t1\",\"status\":\"SUCCESS\","
            + "\"results\":[{\"file_name\":\"env_cookbook.pdf\",\"nodes\":[],\"markdown\":\"# x\"}]}}");

    EasyDocPollResult result = client.poll("t1");

    assertEquals("SUCCESS", result.status());
    assertNotNull(result.results(), "SUCCESS should have results");
    assertTrue(result.results().isArray(), "results should be an array");
    assertEquals(1, result.results().size());
    assertEquals("env_cookbook.pdf", result.results().get(0).path("file_name").asString());
  }

  @Test
  @DisplayName(
      "poll FAILED: status=FAILED (converted to permanent exception by EasyDocParser; client layer returns status as-is)")
  void poll_failed() {
    httpClient.setResponse(
        200, "{\"success\":true,\"data\":{\"task_id\":\"t1\",\"status\":\"FAILED\"}}");

    EasyDocPollResult result = client.poll("t1");

    assertEquals("FAILED", result.status(), "client layer returns FAILED status as-is");
    assertNull(result.results(), "FAILED has no results");
  }

  @Test
  @DisplayName(
      "poll SUCCESS with real 165KiB sample: results fully parsed (101 nodes, markdown 14087 chars), not truncated at 8KiB")
  void poll_success_realSample_fullResults() throws IOException {
    String body = readResource("/parse/easydoc-sample-output.json");
    assertTrue(
        body.length() > 8 * 1024,
        "sample must be larger than 8 KiB to expose the truncation defect, actual="
            + body.length());
    httpClient.setResponse(200, body);

    EasyDocPollResult result = client.poll("t1");

    assertEquals("SUCCESS", result.status());
    assertNotNull(result.results(), "SUCCESS should have results");
    assertTrue(result.results().isArray(), "results should be an array");
    assertEquals(1, result.results().size());
    assertEquals("env_cookbook.pdf", result.results().get(0).path("file_name").asString());
    assertEquals(
        101,
        result.results().get(0).path("nodes").size(),
        "results[0].nodes should fully parse 101 entries");
    assertEquals(
        14087,
        result.results().get(0).path("markdown").asString().length(),
        "results[0].markdown should fully parse 14087 chars");
  }

  private static String readResource(String path) throws IOException {
    try (InputStream in = EasyDocClientPollTest.class.getResourceAsStream(path)) {
      assertNotNull(in, "test resource not found: " + path);
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
