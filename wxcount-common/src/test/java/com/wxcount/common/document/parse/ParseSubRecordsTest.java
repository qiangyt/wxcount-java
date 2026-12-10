/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.parse;

import com.wxcount.common.document.parse.ir.ImageRef;
import com.wxcount.common.document.parse.ir.LayoutBlock;
import com.wxcount.common.document.parse.ir.PathEntry;
import com.wxcount.common.document.parse.ir.PathInfo;
import com.wxcount.common.json.JacksonHelper;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("parse sub-record field mapping (real EasyDoc sample)")
class ParseSubRecordsTest {

  private static JsonNode nodes;

  @BeforeAll
  static void loadFixture() throws Exception {
    String json;
    try (InputStream in =
        ParseSubRecordsTest.class.getResourceAsStream("/parse/easydoc-sample-output.json")) {
      assertNotNull(in, "test fixture should be on classpath: /parse/easydoc-sample-output.json");
      json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
    JsonNode root = JacksonHelper.readTree(json);
    nodes = root.path("data").path("results").path(0).path("nodes");
    assertEquals(101, nodes.size(), "sample should have 101 nodes");
  }

  private static JsonNode nodeById(int id) {
    for (JsonNode n : nodes) {
      if (n.path("id").asInt() == id) {
        return n;
      }
    }
    throw new IllegalStateException("node with id=" + id + " not found in sample");
  }

  @Test
  @DisplayName(
      "LayoutBlock: composing_blocks field mapping (page_number/coordinates/system/layout_width/layout_height)")
  void layoutBlock_mapping() {

    JsonNode cb = nodeById(1).path("composing_blocks").path(0);
    LayoutBlock lb = JacksonHelper.DEFAULT.mapper.treeToValue(cb, LayoutBlock.class);

    assertEquals(1, lb.pageNumber());
    assertEquals("PixelSpace", lb.system());
    assertEquals(1708, lb.layoutWidth());
    assertEquals(2212, lb.layoutHeight());

    assertEquals(4, lb.coordinates().length);
    assertEquals(137.0, lb.coordinates()[0]);
    assertEquals(170.0, lb.coordinates()[1]);
    assertEquals(468.0, lb.coordinates()[2]);
    assertEquals(238.0, lb.coordinates()[3]);
  }

  @Test
  @DisplayName("PathInfo: root node empty path (path_context=\"\" + path=[])")
  void pathInfo_rootEmpty() {
    JsonNode pi = nodeById(1).path("path_info");
    PathInfo pathInfo = JacksonHelper.DEFAULT.mapper.treeToValue(pi, PathInfo.class);

    assertEquals("", pathInfo.pathContext());
    assertNotNull(pathInfo.path());
    assertTrue(pathInfo.path().isEmpty());
  }

  @Test
  @DisplayName("PathInfo + PathEntry: 3-element array deserialization ([nodeId, type, title])")
  void pathEntry_threeElementArray() {

    JsonNode pi = nodeById(3).path("path_info");
    PathInfo pathInfo = JacksonHelper.DEFAULT.mapper.treeToValue(pi, PathInfo.class);

    assertEquals("Deployment topology", pathInfo.pathContext());
    assertEquals(1, pathInfo.path().size());

    PathEntry entry = pathInfo.path().get(0);
    assertEquals(2, entry.nodeId());
    assertEquals("Title", entry.blockType());
    assertEquals("Deployment topology", entry.title());
  }

  @Test
  @DisplayName(
      "PathInfo: multi-level hierarchy chain (path_context joined with \"//\", path from root to parent)")
  void pathInfo_multiLevel() {

    JsonNode pi = nodeById(91).path("path_info");
    PathInfo pathInfo = JacksonHelper.DEFAULT.mapper.treeToValue(pi, PathInfo.class);

    assertEquals(
        "Stop services//Update services//Handling update failures", pathInfo.pathContext());
    List<PathEntry> path = pathInfo.path();
    assertEquals(3, path.size());
    assertEquals(new PathEntry(66, "Title", "Stop services"), path.get(0));
    assertEquals(new PathEntry(68, "Title", "Update services"), path.get(1));
    assertEquals(new PathEntry(90, "Title", "Handling update failures"), path.get(2));
  }

  @Test
  @DisplayName("ImageRef: Figure node image field mapping (format/url)")
  void imageRef_mapping() {

    JsonNode img = nodeById(3).path("image").path(0);
    ImageRef ref = JacksonHelper.DEFAULT.mapper.treeToValue(img, ImageRef.class);

    assertEquals("png", ref.format());
    assertTrue(
        ref.url().startsWith("https://oss.easylink-ai.com/"), "image url should be an https link");
    assertTrue(ref.url().endsWith(".png"), "image url should end with .png");
  }

  @Test
  @DisplayName("PathEntry serializes back to 3-element array (lossless round-trip)")
  void pathEntry_serializeBackToArray() {
    PathEntry entry = new PathEntry(2, "Title", "Deployment topology");
    JsonNode node = JacksonHelper.DEFAULT.mapper.valueToTree(entry);
    assertTrue(node.isArray(), "PathEntry should serialize as an array, not an object");
    assertEquals(3, node.size());
    assertEquals(2, node.path(0).asInt());
    assertEquals("Title", node.path(1).asText());
    assertEquals("Deployment topology", node.path(2).asText());
  }

  @Test
  @DisplayName("non-Figure node has no image/vlm_understanding fields (keys missing in sample)")
  void nonFigure_noImage() {

    JsonNode table = nodeById(75);
    assertTrue(table.path("image").isMissingNode(), "Table node sample has no image key");
    assertTrue(
        table.path("vlm_understanding").isMissingNode(),
        "Table node sample has no vlm_understanding key");
  }
}
