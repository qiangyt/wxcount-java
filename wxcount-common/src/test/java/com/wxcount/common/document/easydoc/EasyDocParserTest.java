/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.easydoc;

import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;
import com.wxcount.common.json.JacksonHelper;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("EasyDocParser.parse (D3 mapping, real sample)")
class EasyDocParserTest {

  private static JsonNode sampleResults;

  private FakeEasyDocClient client;
  private EasyDocParser parser;

  @BeforeEach
  void setUp() throws Exception {
    if (sampleResults == null) {
      try (InputStream in =
          EasyDocParserTest.class.getResourceAsStream("/parse/easydoc-sample-output.json")) {
        assertNotNull(in, "test fixture should be on the classpath");
        String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        sampleResults = JacksonHelper.readTree(json).path("data").path("results");
      }
    }
    client = new FakeEasyDocClient();
    EasyDocProperties props = new EasyDocProperties();
    props.setParseMode("pro");
    props.setTimeoutSeconds(300);

    parser = new EasyDocParser(client, JacksonHelper.DEFAULT, props, 0L);
  }

  @Test
  @DisplayName(
      "parse: submit->poll(PROCESSING->SUCCESS)->D3 mapping, ParseIR.fileName/nodes/markdown 1:1")
  void parse_mapsSampleToParseIR() throws Exception {
    byte[] pdf = "%PDF fake".getBytes(StandardCharsets.UTF_8);
    ParseIR ir = parser.parse(new ByteArrayInputStream(pdf), "pdf");

    assertEquals(2, client.pollCount, "should poll twice (first time PROCESSING)");
    assertEquals("pro", client.lastSubmitMode, "submit should use props.mode");

    assertEquals("env_cookbook.pdf", ir.fileName());
    assertEquals(101, ir.nodes().size(), "should have 101 nodes");
    assertNotNull(ir.markdown());
    assertTrue(
        ir.markdown().startsWith("# Environment Deployment Guide"),
        "markdown should be the full text");

    Node figure = nodeById(ir, 3);
    assertEquals(BlockType.FIGURE, figure.blockType());
    assertNotNull(figure.image(), "Figure should have image");
    assertEquals("png", figure.image().get(0).format());
    assertTrue(figure.image().get(0).url().startsWith("https://"));
    assertNotNull(figure.vlmUnderstanding(), "Figure should have vlmUnderstanding");
    assertTrue(figure.vlmUnderstanding().contains("Whole-image interpretation"));

    Node table = nodeById(ir, 75);
    assertEquals(BlockType.TABLE, table.blockType());
    assertTrue(table.text().startsWith("<table>"), "Table text should hold HTML");
    assertNull(table.image(), "Table has no image");
    assertNull(table.vlmUnderstanding(), "Table has no vlmUnderstanding");

    Node root = nodeById(ir, 1);
    assertEquals(BlockType.TITLE, root.blockType());
    assertEquals("Environment Deployment Guide", root.text());
    assertEquals(-1, root.parentId());
  }

  private static Node nodeById(ParseIR ir, int id) {
    for (Node n : ir.nodes()) {
      if (n.id() == id) {
        return n;
      }
    }
    throw new IllegalStateException("node with id=" + id + " not found in ParseIR");
  }

  static class FakeEasyDocClient extends EasyDocClient {

    int pollCount;
    String lastSubmitMode;
    private final JsonNode results;

    FakeEasyDocClient() {
      this(sampleResults);
    }

    FakeEasyDocClient(JsonNode results) {

      super(null, new EasyDocProperties());
      this.results = results;
    }

    @Override
    public String submit(byte[] fileBytes, String fileName, String mode) {
      this.lastSubmitMode = mode;
      return "fake-task-id";
    }

    JsonNode successResults() {
      return results;
    }

    @Override
    public EasyDocPollResult poll(String taskId) {
      pollCount++;
      if (pollCount == 1) {
        return new EasyDocPollResult("PROCESSING", null);
      }
      return new EasyDocPollResult("SUCCESS", results);
    }
  }
}
