/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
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
    ParseIR ir = parse("First paragraph of text.\n\nSecond paragraph of text.\n");

    assertEquals(2, ir.nodes().size(), "blank line separates into 2 paragraphs");
    Node first = ir.nodes().get(0);
    Node second = ir.nodes().get(1);

    assertEquals(BlockType.TEXT, first.blockType());
    assertEquals("First paragraph of text.", first.text());
    assertEquals(-1, first.parentId(), "flat layout parentId=-1");
    assertEquals("", first.pathInfo().pathContext(), "txt has no hierarchy, pathContext empty");
    assertTrue(first.pathInfo().path().isEmpty(), "txt has no hierarchy, path empty");
    assertTrue(first.layoutBlocks().isEmpty(), "txt has no page concept, layoutBlocks empty");

    assertEquals(BlockType.TEXT, second.blockType());
    assertEquals("Second paragraph of text.", second.text());
    assertEquals(-1, second.parentId());
    assertTrue(second.layoutBlocks().isEmpty());

    assertTrue(second.id() > first.id(), "id auto-increments");
  }

  @Test
  @DisplayName(
      "single newline does not split: consecutive single newlines aggregate into one paragraph, only blank lines split")
  void shouldNotSplitOnSingleNewline() throws Exception {
    ParseIR ir = parse("Line one\nLine two\n\nLine three\n");

    assertEquals(2, ir.nodes().size(), "single newline does not split, only blank line splits");
    assertEquals(
        "Line one\nLine two", ir.nodes().get(0).text(), "in-paragraph single newline preserved");
    assertEquals("Line three", ir.nodes().get(1).text());
  }

  @Test
  @DisplayName("fileName=null, markdown=full text")
  void shouldSetFileNameNullAndMarkdownFullText() throws Exception {
    String txt = "First paragraph.\n\nSecond paragraph.\n";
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
