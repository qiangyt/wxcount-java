/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse.markdown;

import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("MarkdownParser (md -> structure tree ParseIR)")
class MarkdownParserTest {

  private final MarkdownParser parser = new MarkdownParser();

  private ParseIR parse(String md) throws Exception {
    InputStream in = new ByteArrayInputStream(md.getBytes(StandardCharsets.UTF_8));
    return parser.parse(in, "md");
  }

  @Test
  @DisplayName(
      "multi-level headings: # A / ## B / # C -> TITLE nesting, parentId chain + pathInfo title stack")
  void shouldNestHeadings() throws Exception {
    String md = "# A\n\n## B\n\n# C\n";
    ParseIR ir = parse(md);

    assertEquals(3, ir.nodes().size(), "3 heading nodes");
    Node a = ir.nodes().get(0);
    Node b = ir.nodes().get(1);
    Node c = ir.nodes().get(2);

    assertEquals(BlockType.TITLE, a.blockType());
    assertEquals("A", a.text());
    assertEquals(-1, a.parentId(), "# A is root");
    assertEquals("", a.pathInfo().pathContext(), "# A pathContext empty");
    assertTrue(a.pathInfo().path().isEmpty(), "# A path empty");

    assertEquals(BlockType.TITLE, b.blockType());
    assertEquals("B", b.text());
    assertEquals(a.id(), b.parentId(), "## B is a child of # A");
    assertEquals("A", b.pathInfo().pathContext(), "## B pathContext=A");
    assertEquals(1, b.pathInfo().path().size(), "## B path contains 1 ancestor");
    assertEquals("A", b.pathInfo().path().get(0).title());
    assertEquals(a.id(), b.pathInfo().path().get(0).nodeId());

    assertEquals(BlockType.TITLE, c.blockType());
    assertEquals("C", c.text());
    assertEquals(-1, c.parentId(), "# C is same level as # A -> root");
    assertEquals("", c.pathInfo().pathContext(), "# C pathContext empty");
  }

  @Test
  @DisplayName("paragraph: TEXT attached under current title, pathInfo contains title stack")
  void shouldAttachParagraphToCurrentHeading() throws Exception {
    String md = "# 指南\n\n## 部署\n\n这是部署段落。\n";
    ParseIR ir = parse(md);

    assertEquals(3, ir.nodes().size());
    Node guide = ir.nodes().get(0);
    Node deploy = ir.nodes().get(1);
    Node para = ir.nodes().get(2);

    assertEquals(BlockType.TEXT, para.blockType());
    assertEquals("这是部署段落。", para.text());
    assertEquals(deploy.id(), para.parentId(), "paragraph attached under ## deploy");
    assertEquals("指南//部署", para.pathInfo().pathContext(), "paragraph pathContext=guide//deploy");
    assertEquals(2, para.pathInfo().path().size(), "paragraph path contains 2 ancestors");
    assertEquals("指南", para.pathInfo().path().get(0).title());
    assertEquals("部署", para.pathInfo().path().get(1).title());
    assertEquals(guide.id(), para.pathInfo().path().get(0).nodeId());
    assertEquals(deploy.id(), para.pathInfo().path().get(1).nodeId());
  }

  @Test
  @DisplayName("GFM table: TABLE, text preserves original md table text")
  void shouldParseTable() throws Exception {
    String md = "# 配置\n\n| 名 | 值 |\n| --- | --- |\n| a | 1 |\n";
    ParseIR ir = parse(md);

    Node title = ir.nodes().get(0);
    Node table = ir.nodes().get(1);
    assertEquals(BlockType.TABLE, table.blockType());
    assertTrue(table.text().contains("| 名 | 值 |"), "TABLE text preserves original md table");
    assertTrue(table.text().contains("| a | 1 |"), "TABLE text contains data row");
    assertEquals(title.id(), table.parentId(), "table attached under title");
  }

  @Test
  @DisplayName("list items: - / * / 1. -> LIST_ITEM, attached under current title")
  void shouldParseListItems() throws Exception {
    String md = "# 步骤\n\n- 第一项\n* 第二项\n1. 第三项\n";
    ParseIR ir = parse(md);

    Node title = ir.nodes().get(0);
    assertEquals(4, ir.nodes().size(), "1 title + 3 list items");
    for (int i = 1; i <= 3; i++) {
      Node item = ir.nodes().get(i);
      assertEquals(BlockType.LIST_ITEM, item.blockType(), "list item blockType=LIST_ITEM");
      assertEquals(title.id(), item.parentId(), "list item attached under title");
    }
    assertEquals("第一项", ir.nodes().get(1).text());
    assertEquals("第二项", ir.nodes().get(2).text());
    assertEquals("第三项", ir.nodes().get(3).text());
  }

  @Test
  @DisplayName("content before heading: parentId=-1 (attached to root), pathInfo empty")
  void shouldAttachPreambleToRoot() throws Exception {
    String md = "前言段落。\n\n# 标题\n";
    ParseIR ir = parse(md);

    Node preamble = ir.nodes().get(0);
    assertEquals(BlockType.TEXT, preamble.blockType());
    assertEquals("前言段落。", preamble.text());
    assertEquals(-1, preamble.parentId(), "content before heading attached to root");
    assertEquals("", preamble.pathInfo().pathContext(), "preamble pathInfo empty");
  }

  @Test
  @DisplayName(
      "code block: # inside fenced block not misjudged as heading, treated as text as a whole")
  void shouldNotTreatCodeFenceContentAsHeading() throws Exception {
    String md = "# 标题\n\n```\n# 不是标题\n- 不是列表\n```\n";
    ParseIR ir = parse(md);

    long titleCount = ir.nodes().stream().filter(n -> n.blockType() == BlockType.TITLE).count();
    assertEquals(1, titleCount, "# inside fenced block not misjudged as heading");
  }

  @Test
  @DisplayName("markdown field = original text")
  void shouldKeepMarkdownAsSource() throws Exception {
    String md = "# A\n\n段落。\n";
    ParseIR ir = parse(md);
    assertEquals(md, ir.markdown(), "markdown field preserves original text");
  }

  @Test
  @DisplayName("node id globally unique")
  void shouldAssignUniqueIds() throws Exception {
    String md = "# A\n\n## B\n\n段落。\n\n- 项\n";
    ParseIR ir = parse(md);
    long distinct = ir.nodes().stream().map(Node::id).distinct().count();
    assertEquals(ir.nodes().size(), distinct, "node id globally unique");
  }
}
