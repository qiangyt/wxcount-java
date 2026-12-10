/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse.ir;

import com.wxcount.common.json.JacksonHelper;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Node field mapping (D3 field-by-field, real EasyDoc sample)")
class NodeTest {

  private static JsonNode nodes;

  @BeforeAll
  static void loadFixture() throws Exception {
    String json;
    try (InputStream in = NodeTest.class.getResourceAsStream("/parse/easydoc-sample-output.json")) {
      assertNotNull(in, "test fixture should be on classpath: /parse/easydoc-sample-output.json");
      json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
    nodes = JacksonHelper.readTree(json).path("data").path("results").path(0).path("nodes");
    assertEquals(101, nodes.size(), "sample should have 101 nodes");
  }

  private static JsonNode nodeJsonById(int id) {
    for (JsonNode n : nodes) {
      if (n.path("id").asInt() == id) {
        return n;
      }
    }
    throw new IllegalStateException("node with id=" + id + " not found in sample");
  }

  private static Node nodeById(int id) {
    return JacksonHelper.DEFAULT.mapper.treeToValue(nodeJsonById(id), Node.class);
  }

  @Test
  @DisplayName("root Title node (id=1): blockType/text/layoutBlocks/id/parentId=-1/pathInfo empty")
  void rootTitleNode() {
    Node node = nodeById(1);

    assertEquals(BlockType.TITLE, node.blockType());
    assertEquals("环境部署指南", node.text());
    assertEquals(1, node.id());
    assertEquals(-1, node.parentId(), "parent_id=-1 means root");

    assertNotNull(node.layoutBlocks());
    assertEquals(1, node.layoutBlocks().size());
    LayoutBlock lb = node.layoutBlocks().get(0);
    assertEquals(1, lb.pageNumber());
    assertEquals("PixelSpace", lb.system());

    assertNotNull(node.pathInfo());
    assertEquals("", node.pathInfo().pathContext());
    assertTrue(node.pathInfo().path().isEmpty());

    assertNull(node.image(), "Title node has no image");
    assertNull(node.vlmUnderstanding(), "Title node has no vlm_understanding");
    assertNull(node.formula(), "formula is a reserved field, EasyDoc does not produce it");
  }

  @Test
  @DisplayName("Text node (id=4): body text + parentId points to parent Title + pathInfo hierarchy")
  void textNode() {
    Node node = nodeById(4);

    assertEquals(BlockType.TEXT, node.blockType());
    assertTrue(node.text().startsWith("系统采用三节点分布式部署架构"), "text should be a body paragraph");
    assertEquals(4, node.id());
    assertEquals(2, node.parentId());

    assertNotNull(node.pathInfo());
    assertEquals("部署拓扑", node.pathInfo().pathContext());
    assertEquals(1, node.pathInfo().path().size());
    assertEquals(new PathEntry(2, "Title", "部署拓扑"), node.pathInfo().path().get(0));

    assertNull(node.image());
    assertNull(node.vlmUnderstanding());
    assertNull(node.formula());
  }

  @Test
  @DisplayName("Table node (id=75): text stores HTML, no image/vlm")
  void tableNode() {
    Node node = nodeById(75);

    assertEquals(BlockType.TABLE, node.blockType());
    assertTrue(node.text().startsWith("<table>"), "Table text should store HTML");
    assertTrue(node.text().contains("<thead>"), "Table HTML should contain thead");
    assertEquals(75, node.id());
    assertEquals(68, node.parentId());

    assertNotNull(node.layoutBlocks());
    assertEquals(8, node.layoutBlocks().get(0).pageNumber());

    assertNull(node.image(), "Table node has no image");
    assertNull(node.vlmUnderstanding(), "Table node has no vlm_understanding");
    assertNull(node.formula());
  }

  @Test
  @DisplayName("Figure node (id=3): image + vlmUnderstanding non-null (D3 key fields)")
  void figureNode() {
    Node node = nodeById(3);

    assertEquals(BlockType.FIGURE, node.blockType());
    assertEquals("", node.text(), "Figure text is empty string");
    assertEquals(3, node.id());
    assertEquals(2, node.parentId());

    assertNotNull(node.image(), "Figure node should have image");
    assertEquals(1, node.image().size());
    ImageRef img = node.image().get(0);
    assertEquals("png", img.format());
    assertTrue(img.url().startsWith("https://"), "image url should be a direct https link");

    assertNotNull(node.vlmUnderstanding(), "Figure node should have vlm_understanding");
    assertTrue(
        node.vlmUnderstanding().contains("整图解读"), "vlm_understanding should be VLM semantic text");

    assertNull(node.formula(), "formula is a reserved field");
  }

  @Test
  @DisplayName(
      "all 101 nodes deserialize: 9 core fields (blockType/text/layoutBlocks/id/pathInfo) all non-null")
  void allNodes_deserializeCoreFieldsNonNull() {
    for (JsonNode n : nodes) {
      Node node = JacksonHelper.DEFAULT.mapper.treeToValue(n, Node.class);
      assertNotNull(node.blockType(), "id=" + node.id() + " blockType should not be null");
      assertNotNull(node.text(), "id=" + node.id() + " text should not be null");
      assertNotNull(node.layoutBlocks(), "id=" + node.id() + " layoutBlocks should not be null");
      assertNotNull(node.pathInfo(), "id=" + node.id() + " pathInfo should not be null");

    }
  }
}
