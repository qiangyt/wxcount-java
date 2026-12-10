/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.easydoc;

import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;
import com.wxcount.common.document.parse.ir.PathEntry;
import com.wxcount.common.json.JacksonHelper;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@DisplayName("EasyDocParser D9 post-processing")
class EasyDocParserD9Test {

  private static JsonNode sampleResults;

  private EasyDocParser parser;

  @BeforeEach
  void setUp() throws Exception {
    if (sampleResults == null) {
      try (InputStream in =
          EasyDocParserD9Test.class.getResourceAsStream("/parse/easydoc-sample-output.json")) {
        assertNotNull(in, "test fixture should be on the classpath");
        sampleResults =
            JacksonHelper.readTree(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                .path("data")
                .path("results");
      }
    }
    EasyDocProperties props = new EasyDocProperties();
    props.setParseMode("pro");
    props.setTimeoutSeconds(300);
    parser =
        new EasyDocParser(new SuccessFakeClient(sampleResults), JacksonHelper.DEFAULT, props, 0L);
  }

  @Test
  @DisplayName(
      "real sample: root Title node (id=1) pathContext injected from empty string to \"env_cookbook\", root entry inserted at path head")
  void realSample_rootPathContextInjected() throws Exception {
    ParseIR ir =
        parser.parse(new ByteArrayInputStream("x".getBytes(StandardCharsets.UTF_8)), "pdf");

    Node root = nodeById(ir, 1);

    assertEquals(
        "env_cookbook",
        root.pathInfo().pathContext(),
        "root node pathContext should be injected with the document name");

    assertEquals(1, root.pathInfo().path().size());
    assertEquals(new PathEntry(-1, "Title", "env_cookbook"), root.pathInfo().path().get(0));
  }

  @Test
  @DisplayName(
      "real sample: nested node (id=4) gets root entry inserted at path head, pathContext prefixed with document name")
  void realSample_nestedNodePathPrefixed() throws Exception {
    ParseIR ir =
        parser.parse(new ByteArrayInputStream("x".getBytes(StandardCharsets.UTF_8)), "pdf");

    Node nested = nodeById(ir, 4);

    List<PathEntry> path = nested.pathInfo().path();
    assertEquals(
        2, path.size(), "after injection path should contain root entry + original parent chain");
    assertEquals(
        new PathEntry(-1, "Title", "env_cookbook"),
        path.get(0),
        "path[0] should be the document root");
    assertEquals(
        new PathEntry(2, "Title", "Deployment topology"),
        path.get(1),
        "path[1] should be the original parent Title");

    assertEquals("env_cookbook//Deployment topology", nested.pathInfo().pathContext());
  }

  @Test
  @DisplayName("real sample: path[0] of every retained node is the document root entry")
  void realSample_allNodesHaveRootEntry() throws Exception {
    ParseIR ir =
        parser.parse(new ByteArrayInputStream("x".getBytes(StandardCharsets.UTF_8)), "pdf");

    assertEquals(101, ir.nodes().size(), "real sample has no Header/Footer, nothing filtered");
    for (Node n : ir.nodes()) {
      assertNotNull(n.pathInfo(), "id=" + n.id() + " pathInfo should not be null");
      assertFalse(
          n.pathInfo().path().isEmpty(), "id=" + n.id() + " path should contain the root entry");
      assertEquals(
          new PathEntry(-1, "Title", "env_cookbook"),
          n.pathInfo().path().get(0),
          "id=" + n.id() + " path[0] should be the document root entry");
    }
  }

  @Test
  @DisplayName(
      "constructed sample: Header/Footer nodes filtered out, retained node gets root title injected normally")
  void constructed_headerFooterFiltered() throws Exception {
    String json =
        "{\"file_name\":\"doc.pdf\",\"markdown\":\"# d\",\"nodes\":["
            + "{\"type\":\"Header\",\"text\":\"Page header\",\"composing_blocks\":[],\"id\":1,\"parent_id\":-1,"
            + "\"path_info\":{\"path_context\":\"\",\"path\":[]}},"
            + "{\"type\":\"Title\",\"text\":\"Body title\",\"composing_blocks\":[],\"id\":2,\"parent_id\":-1,"
            + "\"path_info\":{\"path_context\":\"\",\"path\":[]}},"
            + "{\"type\":\"Footer\",\"text\":\"Page footer\",\"composing_blocks\":[],\"id\":3,\"parent_id\":-1,"
            + "\"path_info\":{\"path_context\":\"\",\"path\":[]}}"
            + "]}";
    JsonNode results = JacksonHelper.readTree("[" + json + "]");
    EasyDocProperties props = new EasyDocProperties();
    props.setParseMode("pro");
    EasyDocParser p =
        new EasyDocParser(new SuccessFakeClient(results), JacksonHelper.DEFAULT, props, 0L);

    ParseIR ir = p.parse(new ByteArrayInputStream("x".getBytes(StandardCharsets.UTF_8)), "pdf");

    assertEquals(1, ir.nodes().size(), "Header/Footer should be filtered");
    Node kept = ir.nodes().get(0);
    assertEquals(BlockType.TITLE, kept.blockType());
    assertEquals(2, kept.id());

    assertEquals(new PathEntry(-1, "Title", "doc"), kept.pathInfo().path().get(0));
    assertEquals("doc", kept.pathInfo().pathContext());
  }

  private static Node nodeById(ParseIR ir, int id) {
    for (Node n : ir.nodes()) {
      if (n.id() == id) {
        return n;
      }
    }
    throw new IllegalStateException("node with id=" + id + " not found in ParseIR");
  }

  static final class SuccessFakeClient extends EasyDocParserTest.FakeEasyDocClient {
    SuccessFakeClient(JsonNode results) {
      super(results);
    }

    @Override
    public EasyDocPollResult poll(String taskId) {
      return new EasyDocPollResult("SUCCESS", successResults());
    }
  }
}
