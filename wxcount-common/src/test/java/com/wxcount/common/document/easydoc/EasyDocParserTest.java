package com.wxcount.common.document.easydoc;

import com.wxcount.common.document.parse.BlockType;
import com.wxcount.common.document.parse.Node;
import com.wxcount.common.document.parse.ParseIR;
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

@DisplayName("EasyDocParser.parse（D3 映射，真实样本）")
class EasyDocParserTest {

  private static JsonNode sampleResults;

  private FakeEasyDocClient client;
  private EasyDocParser parser;

  @BeforeEach
  void setUp() throws Exception {
    if (sampleResults == null) {
      try (InputStream in =
          EasyDocParserTest.class.getResourceAsStream("/parse/easydoc-sample-output.json")) {
        assertNotNull(in, "测试 fixture 应在 classpath");
        String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        sampleResults = JacksonHelper.readTree(json).path("data").path("results");
      }
    }
    client = new FakeEasyDocClient();
    EasyDocProperties props = new EasyDocProperties();
    props.setParseMode("pro");
    props.setTimeoutSeconds(300);

    parser = new EasyDocParser(client, props, 0L);
  }

  @Test
  @DisplayName("parse：submit→poll(PROCESSING→SUCCESS)→D3 映射，ParseIR.fileName/nodes/markdown 1:1")
  void parse_mapsSampleToParseIR() throws Exception {
    byte[] pdf = "%PDF fake".getBytes(StandardCharsets.UTF_8);
    ParseIR ir = parser.parse(new ByteArrayInputStream(pdf), "pdf");

    assertEquals(2, client.pollCount, "应轮询 2 次（第一次 PROCESSING）");
    assertEquals("pro", client.lastSubmitMode, "submit 应用 props.mode");

    assertEquals("env_cookbook.pdf", ir.fileName());
    assertEquals(101, ir.nodes().size(), "应有 101 个 node");
    assertNotNull(ir.markdown());
    assertTrue(ir.markdown().startsWith("# 环境部署指南"), "markdown 应为全文");

    Node figure = nodeById(ir, 3);
    assertEquals(BlockType.FIGURE, figure.blockType());
    assertNotNull(figure.image(), "Figure 应有 image");
    assertEquals("png", figure.image().get(0).format());
    assertTrue(figure.image().get(0).url().startsWith("https://"));
    assertNotNull(figure.vlmUnderstanding(), "Figure 应有 vlmUnderstanding");
    assertTrue(figure.vlmUnderstanding().contains("整图解读"));

    Node table = nodeById(ir, 75);
    assertEquals(BlockType.TABLE, table.blockType());
    assertTrue(table.text().startsWith("<table>"), "Table 的 text 应存 HTML");
    assertNull(table.image(), "Table 无 image");
    assertNull(table.vlmUnderstanding(), "Table 无 vlmUnderstanding");

    Node root = nodeById(ir, 1);
    assertEquals(BlockType.TITLE, root.blockType());
    assertEquals("环境部署指南", root.text());
    assertEquals(-1, root.parentId());
  }

  private static Node nodeById(ParseIR ir, int id) {
    for (Node n : ir.nodes()) {
      if (n.id() == id) {
        return n;
      }
    }
    throw new IllegalStateException("ParseIR 中找不到 id=" + id + " 的 node");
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
    public EasyDocClient.EasyDocPollResult poll(String taskId) {
      pollCount++;
      if (pollCount == 1) {
        return new EasyDocClient.EasyDocPollResult("PROCESSING", null);
      }
      return new EasyDocClient.EasyDocPollResult("SUCCESS", results);
    }
  }
}
