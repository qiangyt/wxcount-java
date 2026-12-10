/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.parse.html;

import com.wxcount.common.document.parse.ParseMode;
import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;
import com.wxcount.common.exception.BadRequestException;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("HtmlParser (jsoup, FLAT/HIERARCHICAL two modes)")
class HtmlParserTest {

  private ParseIR parse(String html, ParseMode mode) throws Exception {
    InputStream in = new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8));
    return new HtmlParser(mode).parse(in, "html");
  }

  @Test
  @DisplayName("mode() accessor returns constructor-injected ParseMode")
  void shouldExposeMode() {
    assertSame(ParseMode.FLAT, new HtmlParser(ParseMode.FLAT).mode());
    assertSame(ParseMode.HIERARCHICAL, new HtmlParser(ParseMode.HIERARCHICAL).mode());
  }

  @Test
  @DisplayName("null ParseMode rejected at construction")
  void shouldRejectNullMode() {
    assertThrows(
        BadRequestException.class, () -> new HtmlParser(null), "ParseMode must not be null");
  }

  @Test
  @DisplayName(
      "FLAT: strip tags, p/div boundaries split into flat TEXT (parentId=-1), pathInfo empty")
  void flatShouldStripTagsToFlatText() throws Exception {
    String html =
        "<html><body><p>First paragraph</p><div>Second paragraph</div><p>Third paragraph</p></body></html>";
    ParseIR ir = parse(html, ParseMode.FLAT);

    assertEquals(3, ir.nodes().size(), "3 block-level elements -> 3 flat TEXT");
    for (Node n : ir.nodes()) {
      assertEquals(BlockType.TEXT, n.blockType(), "FLAT all TEXT");
      assertEquals(-1, n.parentId(), "FLAT flat parentId=-1");
      assertEquals("", n.pathInfo().pathContext(), "FLAT pathInfo empty");
      assertTrue(n.pathInfo().path().isEmpty(), "FLAT path empty");
    }
    assertEquals("First paragraph", ir.nodes().get(0).text());
    assertEquals("Second paragraph", ir.nodes().get(1).text());
    assertEquals("Third paragraph", ir.nodes().get(2).text());
  }

  @Test
  @DisplayName("FLAT: h1/table/li do not extract structure, uniformly stripped to flat TEXT")
  void flatShouldNotExtractStructure() throws Exception {
    String html = "<html><body><h1>Heading</h1><p>Body text</p></body></html>";
    ParseIR ir = parse(html, ParseMode.FLAT);

    for (Node n : ir.nodes()) {
      assertEquals(BlockType.TEXT, n.blockType(), "FLAT does not extract TITLE, all TEXT");
      assertEquals(-1, n.parentId());
    }
  }

  @Test
  @DisplayName("HIERARCHICAL: h1/h2/h1 -> TITLE nesting, parentId chain + pathInfo title stack")
  void hierarchicalShouldNestHeadings() throws Exception {
    String html = "<html><body><h1>A</h1><h2>B</h2><h1>C</h1></body></html>";
    ParseIR ir = parse(html, ParseMode.HIERARCHICAL);

    assertEquals(3, ir.nodes().size());
    Node a = ir.nodes().get(0);
    Node b = ir.nodes().get(1);
    Node c = ir.nodes().get(2);

    assertEquals(BlockType.TITLE, a.blockType());
    assertEquals("A", a.text());
    assertEquals(-1, a.parentId(), "h1 A is root");
    assertEquals("", a.pathInfo().pathContext());

    assertEquals(BlockType.TITLE, b.blockType());
    assertEquals("B", b.text());
    assertEquals(a.id(), b.parentId(), "h2 B is a child of h1 A");
    assertEquals("A", b.pathInfo().pathContext());

    assertEquals(BlockType.TITLE, c.blockType());
    assertEquals(-1, c.parentId(), "h1 C is same level as h1 A -> root");
    assertEquals("", c.pathInfo().pathContext());
  }

  @Test
  @DisplayName(
      "HIERARCHICAL: p -> TEXT attached under current title, pathInfo contains title stack")
  void hierarchicalShouldAttachParagraph() throws Exception {
    String html =
        "<html><body><h1>Guide</h1><h2>Deployment</h2><p>Deployment paragraph.</p></body></html>";
    ParseIR ir = parse(html, ParseMode.HIERARCHICAL);

    Node guide = ir.nodes().get(0);
    Node deploy = ir.nodes().get(1);
    Node para = ir.nodes().get(2);

    assertEquals(BlockType.TEXT, para.blockType());
    assertEquals("Deployment paragraph.", para.text());
    assertEquals(deploy.id(), para.parentId(), "paragraph attached under h2 deploy");
    assertEquals("Guide//Deployment", para.pathInfo().pathContext());
    assertEquals(2, para.pathInfo().path().size());
    assertEquals(guide.id(), para.pathInfo().path().get(0).nodeId());
    assertEquals(deploy.id(), para.pathInfo().path().get(1).nodeId());
  }

  @Test
  @DisplayName("HIERARCHICAL: table -> TABLE, text preserves HTML")
  void hierarchicalShouldParseTable() throws Exception {
    String html =
        "<html><body><h1>Configuration</h1><table><tr><th>name</th></tr><tr><td>a</td></tr></table></body></html>";
    ParseIR ir = parse(html, ParseMode.HIERARCHICAL);

    Node title = ir.nodes().get(0);
    Node table = ir.nodes().get(1);
    assertEquals(BlockType.TABLE, table.blockType());
    assertTrue(table.text().contains("<table>"), "TABLE text preserves HTML");
    assertTrue(table.text().contains("a"), "TABLE text contains data");
    assertEquals(title.id(), table.parentId(), "table attached under title");
  }

  @Test
  @DisplayName("HIERARCHICAL: ul/li -> LIST_ITEM, attached under current title")
  void hierarchicalShouldParseListItems() throws Exception {
    String html =
        "<html><body><h1>Steps</h1><ul><li>First item</li><li>Second item</li></ul></body></html>";
    ParseIR ir = parse(html, ParseMode.HIERARCHICAL);

    Node title = ir.nodes().get(0);
    assertEquals(3, ir.nodes().size(), "1 title + 2 list items");
    for (int i = 1; i <= 2; i++) {
      Node item = ir.nodes().get(i);
      assertEquals(BlockType.LIST_ITEM, item.blockType());
      assertEquals(title.id(), item.parentId(), "list item attached under title");
    }
    assertEquals("First item", ir.nodes().get(1).text());
    assertEquals("Second item", ir.nodes().get(2).text());
  }

  @Test
  @DisplayName("node id globally unique")
  void shouldAssignUniqueIds() throws Exception {
    String html = "<html><body><h1>A</h1><p>paragraph</p><ul><li>item</li></ul></body></html>";
    ParseIR ir = parse(html, ParseMode.HIERARCHICAL);
    long distinct = ir.nodes().stream().map(Node::id).distinct().count();
    assertEquals(ir.nodes().size(), distinct, "node id globally unique");
  }
}
