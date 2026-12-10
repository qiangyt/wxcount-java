/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse.txt;

import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("TxtParser (txt -> flat ParseIR)")
class TxtParserTest {

  private final TxtParser parser = new TxtParser();

  private ParseIR parse(String txt) throws Exception {
    InputStream in = new ByteArrayInputStream(txt.getBytes(StandardCharsets.UTF_8));
    return parser.parse(in, "txt");
  }

  @Test
  @DisplayName(
      "blank line separation: two paragraphs -> two flat TEXT nodes (parentId=-1, pathInfo/layoutBlocks empty)")
  void shouldSplitByBlankLine() throws Exception {
    ParseIR ir = parse("第一段文字。\n\n第二段文字。\n");

    assertEquals(2, ir.nodes().size(), "blank line separates into 2 paragraphs");
    Node first = ir.nodes().get(0);
    Node second = ir.nodes().get(1);

    assertEquals(BlockType.TEXT, first.blockType());
    assertEquals("第一段文字。", first.text());
    assertEquals(-1, first.parentId(), "flat layout parentId=-1");
    assertEquals("", first.pathInfo().pathContext(), "txt has no hierarchy, pathContext empty");
    assertTrue(first.pathInfo().path().isEmpty(), "txt has no hierarchy, path empty");
    assertTrue(first.layoutBlocks().isEmpty(), "txt has no page concept, layoutBlocks empty");

    assertEquals(BlockType.TEXT, second.blockType());
    assertEquals("第二段文字。", second.text());
    assertEquals(-1, second.parentId());
    assertTrue(second.layoutBlocks().isEmpty());

    assertTrue(second.id() > first.id(), "id auto-increments");
  }

  @Test
  @DisplayName(
      "single newline does not split: consecutive single newlines aggregate into one paragraph, only blank lines split")
  void shouldNotSplitOnSingleNewline() throws Exception {
    ParseIR ir = parse("行一\n行二\n\n行三\n");

    assertEquals(2, ir.nodes().size(), "single newline does not split, only blank line splits");
    assertEquals("行一\n行二", ir.nodes().get(0).text(), "in-paragraph single newline preserved");
    assertEquals("行三", ir.nodes().get(1).text());
  }

  @Test
  @DisplayName("fileName=null, markdown=full text")
  void shouldSetFileNameNullAndMarkdownFullText() throws Exception {
    String txt = "第一段。\n\n第二段。\n";
    ParseIR ir = parse(txt);

    assertNull(ir.fileName(), "txt stream has no file name");
    assertEquals(txt, ir.markdown(), "markdown=full original text");
  }

  @Test
  @DisplayName("all-whitespace input -> nodes empty list")
  void shouldReturnEmptyNodesForBlankInput() throws Exception {
    ParseIR ir = parse("   \n\n  \t \n");

    assertTrue(ir.nodes().isEmpty(), "all whitespace -> no paragraph node");
    assertNull(ir.fileName());
  }

  @Test
  @DisplayName("empty input -> nodes empty list")
  void shouldReturnEmptyNodesForEmptyInput() throws Exception {
    ParseIR ir = parse("");

    assertTrue(ir.nodes().isEmpty(), "empty input -> no paragraph node");
  }
}
