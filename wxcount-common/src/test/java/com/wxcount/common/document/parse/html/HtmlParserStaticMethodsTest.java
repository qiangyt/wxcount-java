/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.parse.html;

import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;
import java.util.List;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("HtmlParser static utility methods")
class HtmlParserStaticMethodsTest {

  @Nested
  @DisplayName("appendMarkdown: segments separated by '\\\\n\\\\n'; empty segments skipped")
  class AppendMarkdown {

    @Test
    @DisplayName("empty markdown start + non-empty text -> append text only (no leading separator)")
    void firstAppend() {
      StringBuilder sb = new StringBuilder();

      HtmlParser.appendMarkdown(sb, "hello");
      assertEquals("hello", sb.toString());
    }

    @Test
    @DisplayName("existing content + non-empty text -> leading '\\\\n\\\\n'")
    void subsequentAppend() {
      StringBuilder sb = new StringBuilder("hello");

      HtmlParser.appendMarkdown(sb, "world");
      assertEquals("hello\n\nworld", sb.toString());
    }

    @Test
    @DisplayName("existing content + empty text -> unchanged (no extra separator added)")
    void subsequentAppendEmpty() {
      StringBuilder sb = new StringBuilder("hello");

      HtmlParser.appendMarkdown(sb, "");
      assertEquals("hello", sb.toString());
    }

    @Test
    @DisplayName("empty markdown + empty text -> unchanged")
    void bothEmpty() {
      StringBuilder sb = new StringBuilder();

      HtmlParser.appendMarkdown(sb, "");
      assertEquals("", sb.toString());
    }

    @Test
    @DisplayName("three consecutive segments -> 'first\\\\n\\\\nsecond\\\\n\\\\nthird'")
    void threeSegments() {
      StringBuilder sb = new StringBuilder();

      HtmlParser.appendMarkdown(sb, "first");
      HtmlParser.appendMarkdown(sb, "second");
      HtmlParser.appendMarkdown(sb, "third");
      assertEquals("first\n\nsecond\n\nthird", sb.toString());
    }
  }

  @Nested
  @DisplayName(
      "parseFlat/collectFlatBlocks: split flat TEXT by block-level tag boundaries (parentId=-1)")
  class FlatMode {

    @Test
    @DisplayName("empty body -> empty nodes (no NPE)")
    void parseFlat_emptyBody() {
      ParseIR ir = HtmlParser.parseFlat(Jsoup.parse("<html></html>").body());

      assertTrue(ir.nodes().isEmpty());
      assertEquals("", ir.markdown());
    }

    @Test
    @DisplayName(
        "multiple p boundaries split into multiple segments: each p one TEXT, parentId=-1, pathInfo empty, id auto-increment unique")
    void parseFlat_multipleParagraphs() {
      Element body = Jsoup.parse("<body><p>one</p><p>two</p><p>three</p></body>").body();
      ParseIR ir = HtmlParser.parseFlat(body);

      assertEquals(3, ir.nodes().size());
      for (Node n : ir.nodes()) {
        assertEquals(BlockType.TEXT, n.blockType());
        assertEquals(-1, n.parentId());
        assertEquals("", n.pathInfo().pathContext());
      }
      assertEquals(1, ir.nodes().get(0).id());
      assertEquals(2, ir.nodes().get(1).id());
      assertEquals(3, ir.nodes().get(2).id());
      assertEquals("one\n\ntwo\n\nthree", ir.markdown(), "markdown segments separated by \\n\\n");
    }

    @Test
    @DisplayName(
        "nested block-level not double-counted: inner div text swallowed once by outer as a whole (no further descent)")
    void parseFlat_nestedBlock_notDuplicated() {
      Element body = Jsoup.parse("<body><div>outer<p>inner</p>outer-end</div></body>").body();
      ParseIR ir = HtmlParser.parseFlat(body);

      assertEquals(1, ir.nodes().size(), "only the outer div is one segment");
      String text = ir.nodes().get(0).text();
      assertTrue(text.contains("outer") && text.contains("inner"));
    }

    @Test
    @DisplayName("blank block-level skipped (text.isEmpty -> continue)")
    void parseFlat_skipsEmpty() {
      Element body = Jsoup.parse("<body><p></p><p>has content</p><p>  </p></body>").body();
      ParseIR ir = HtmlParser.parseFlat(body);

      assertEquals(1, ir.nodes().size());
      assertEquals("has content", ir.nodes().get(0).text());
    }

    @Test
    @DisplayName(
        "p wrapped by non-block container span still collected (recursive descent to block-level boundary)")
    void parseFlat_unwrapsNonBlockContainers() {
      Element body = Jsoup.parse("<body><span><p>paragraph</p></span></body>").body();
      ParseIR ir = HtmlParser.parseFlat(body);

      assertEquals(1, ir.nodes().size(), "span is not block-level, should descend to p");
      assertEquals("paragraph", ir.nodes().get(0).text());
    }
  }

  @Nested
  @DisplayName(
      "parseHierarchical/collectHierarchical: extract h1~h6/table/ul/p structure tree + title stack")
  class HierarchicalMode {

    @Test
    @DisplayName("empty body -> empty nodes")
    void parseHierarchical_empty() {
      ParseIR ir = HtmlParser.parseHierarchical(Jsoup.parse("<html></html>").body());

      assertTrue(ir.nodes().isEmpty());
    }

    @Test
    @DisplayName(
        "same-level title replaces stack top: h1/h2/h1 -> second h1 same level as first h1 (both attached to root, pathInfo both empty)")
    void parseHierarchical_sameLevelReplacesTop() {
      Element body = Jsoup.parse("<body><h1>A</h1><h2>B</h2><h1>C</h1></body>").body();
      ParseIR ir = HtmlParser.parseHierarchical(body);

      assertEquals(3, ir.nodes().size());
      Node a = ir.nodes().get(0);
      Node b = ir.nodes().get(1);
      Node c = ir.nodes().get(2);

      assertEquals(BlockType.TITLE, a.blockType());
      assertEquals(BlockType.TITLE, b.blockType());
      assertEquals(BlockType.TITLE, c.blockType());

      assertEquals(-1, a.parentId(), "h1 A root");
      assertEquals(a.id(), b.parentId(), "h2 B is a child of h1 A");

      assertEquals(
          -1, c.parentId(), "h1 C restored to same level (root), pathInfo empty stack -> empty");
      assertEquals("", c.pathInfo().pathContext());
    }

    @Test
    @DisplayName(
        "same-level h2 pops stack: h2 child replaced by h2 sibling; subsequent p attached under sibling, pathInfo contains root+sibling")
    void parseHierarchical_pathInfoRebuildAfterPop() {
      Element body =
          Jsoup.parse("<body><h1>root</h1><h2>child</h2><h2>sibling</h2><p>x</p></body>").body();
      ParseIR ir = HtmlParser.parseHierarchical(body);

      Node h1root = ir.nodes().get(0);
      Node h2child = ir.nodes().get(1);
      Node h2sibling = ir.nodes().get(2);
      Node pX = ir.nodes().get(3);

      assertEquals(-1, h1root.parentId());
      assertEquals("", h1root.pathInfo().pathContext());

      assertEquals(h1root.id(), h2child.parentId());
      assertEquals("root", h2child.pathInfo().pathContext());

      assertEquals(
          h1root.id(),
          h2sibling.parentId(),
          "h2 sibling replaces stack top at same level, parent returns to h1root");
      assertEquals("root", h2sibling.pathInfo().pathContext(), "stack = [root, sibling] -> root");

      assertEquals(BlockType.TEXT, pX.blockType());
      assertEquals(h2sibling.id(), pX.parentId());
      assertEquals(
          "root//sibling",
          pX.pathInfo().pathContext(),
          "p path only contains root->sibling (child already popped, not on path)");

      List<Integer> pathNodeIds = pX.pathInfo().path().stream().map(e -> e.nodeId()).toList();
      assertTrue(!pathNodeIds.contains(h2child.id()), "p.path should not contain popped h2 child");
    }

    @Test
    @DisplayName("table extracts TABLE, text preserves HTML")
    void parseHierarchical_tablePreservesHtml() {
      Element body =
          Jsoup.parse("<body><h1>T</h1><table><tr><td>v</td></tr></table></body>").body();
      ParseIR ir = HtmlParser.parseHierarchical(body);

      Node title = ir.nodes().get(0);
      Node table = ir.nodes().get(1);
      assertEquals(BlockType.TABLE, table.blockType());
      assertTrue(table.text().startsWith("<table>"), "TABLE.text preserves outer HTML");
      assertEquals(title.id(), table.parentId());
    }

    @Test
    @DisplayName(
        "ul/ol/li -> LIST_ITEM, parent = current title; other tags inside nested li do not affect")
    void parseHierarchical_listItems() {
      Element body =
          Jsoup.parse(
                  "<body><h1>H</h1><ul><li>one</li><li>two</li></ul><ol><li>three</li></ol></body>")
              .body();
      ParseIR ir = HtmlParser.parseHierarchical(body);

      Node h = ir.nodes().get(0);
      assertEquals(4, ir.nodes().size(), "1 title + 3 list items");
      for (int i = 1; i <= 3; i++) {
        Node item = ir.nodes().get(i);
        assertEquals(BlockType.LIST_ITEM, item.blockType());
        assertEquals(h.id(), item.parentId(), "item attached under h");
      }
    }

    @Test
    @DisplayName("unrecognized container (span) descends to structural elements (title/p)")
    void parseHierarchical_descendsIntoSpan() {
      Element body = Jsoup.parse("<body><span><h1>deep</h1><p>paragraph</p></span></body>").body();
      ParseIR ir = HtmlParser.parseHierarchical(body);

      assertEquals(2, ir.nodes().size(), "span is not a structural element, descends to h1 + p");
      assertEquals(BlockType.TITLE, ir.nodes().get(0).blockType());
      assertEquals(BlockType.TEXT, ir.nodes().get(1).blockType());
    }

    @Test
    @DisplayName(
        "unrecognized custom tag (custom) takes default branch descending to child structural elements")
    void parseHierarchical_unknownTagFallsThroughToDescend() {

      Element body = Jsoup.parse("<body><custom><h1>deep</h1></custom></body>").body();
      ParseIR ir = HtmlParser.parseHierarchical(body);

      assertEquals(1, ir.nodes().size());
      assertEquals(BlockType.TITLE, ir.nodes().get(0).blockType());
    }

    @Test
    @DisplayName(
        "ul containing non-li child: non-li skipped via continue (defensive), li items still extracted")
    void parseHierarchical_ulNonLiChildSkipped() {

      org.jsoup.nodes.Document doc = org.jsoup.Jsoup.parse("<body></body>");
      Element ul = doc.body().appendElement("ul");
      ul.appendElement("div").text("bad");
      ul.appendElement("li").text("item1");
      ul.appendElement("li").text("item2");

      ParseIR ir = HtmlParser.parseHierarchical(doc.body());

      assertEquals(2, ir.nodes().size());
      ir.nodes().forEach(n -> assertEquals(BlockType.LIST_ITEM, n.blockType()));
    }
  }
}
