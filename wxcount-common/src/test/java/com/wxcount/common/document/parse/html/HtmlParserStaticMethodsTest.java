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

@DisplayName("HtmlParser 静态工具方法")
class HtmlParserStaticMethodsTest {

  @Nested
  @DisplayName("appendMarkdown：段间 '\\\\n\\\\n' 分隔；空段跳过")
  class AppendMarkdown {

    @Test
    @DisplayName("空 markdown 起始 + 非空 text → 仅追加 text（无前置分隔符）")
    void firstAppend() {
      StringBuilder sb = new StringBuilder();

      HtmlParser.appendMarkdown(sb, "hello");
      assertEquals("hello", sb.toString());
    }

    @Test
    @DisplayName("已有内容 + 非空 text → 前置 '\\\\n\\\\n'")
    void subsequentAppend() {
      StringBuilder sb = new StringBuilder("hello");

      HtmlParser.appendMarkdown(sb, "world");
      assertEquals("hello\n\nworld", sb.toString());
    }

    @Test
    @DisplayName("已有内容 + 空 text → 不变（不添加额外分隔符）")
    void subsequentAppendEmpty() {
      StringBuilder sb = new StringBuilder("hello");

      HtmlParser.appendMarkdown(sb, "");
      assertEquals("hello", sb.toString());
    }

    @Test
    @DisplayName("空 markdown + 空 text → 不变")
    void bothEmpty() {
      StringBuilder sb = new StringBuilder();

      HtmlParser.appendMarkdown(sb, "");
      assertEquals("", sb.toString());
    }

    @Test
    @DisplayName("连续三段 → 'first\\\\n\\\\nsecond\\\\n\\\\nthird'")
    void threeSegments() {
      StringBuilder sb = new StringBuilder();

      HtmlParser.appendMarkdown(sb, "first");
      HtmlParser.appendMarkdown(sb, "second");
      HtmlParser.appendMarkdown(sb, "third");
      assertEquals("first\n\nsecond\n\nthird", sb.toString());
    }
  }

  @Nested
  @DisplayName("parseFlat/collectFlatBlocks：按块级标签边界切扁平 TEXT（parentId=-1）")
  class FlatMode {

    @Test
    @DisplayName("空 body → 空 nodes（不 NPE）")
    void parseFlat_emptyBody() {
      ParseIR ir = HtmlParser.parseFlat(Jsoup.parse("<html></html>").body());

      assertTrue(ir.nodes().isEmpty());
      assertEquals("", ir.markdown());
    }

    @Test
    @DisplayName("多 p 边界切多段：每个 p 一条 TEXT，parentId=-1，pathInfo 空，id 自增唯一")
    void parseFlat_multipleParagraphs() {
      Element body = Jsoup.parse("<body><p>一</p><p>二</p><p>三</p></body>").body();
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
      assertEquals("一\n\n二\n\n三", ir.markdown(), "markdown 段间 \\n\\n");
    }

    @Test
    @DisplayName("嵌套块级不重复计数：内层 div 文本被外层整体吞一次（不再下钻）")
    void parseFlat_nestedBlock_notDuplicated() {
      Element body = Jsoup.parse("<body><div>外<p>内</p>外末</div></body>").body();
      ParseIR ir = HtmlParser.parseFlat(body);

      assertEquals(1, ir.nodes().size(), "仅外层 div 一段");
      String text = ir.nodes().get(0).text();
      assertTrue(text.contains("外") && text.contains("内"));
    }

    @Test
    @DisplayName("空白块级被跳过（text.isEmpty → continue）")
    void parseFlat_skipsEmpty() {
      Element body = Jsoup.parse("<body><p></p><p>有内容</p><p>  </p></body>").body();
      ParseIR ir = HtmlParser.parseFlat(body);

      assertEquals(1, ir.nodes().size());
      assertEquals("有内容", ir.nodes().get(0).text());
    }

    @Test
    @DisplayName("非块级容器 span 包裹的 p 仍被收集（递归下钻到块级边界）")
    void parseFlat_unwrapsNonBlockContainers() {
      Element body = Jsoup.parse("<body><span><p>段落</p></span></body>").body();
      ParseIR ir = HtmlParser.parseFlat(body);

      assertEquals(1, ir.nodes().size(), "span 不算块级，应下钻到 p");
      assertEquals("段落", ir.nodes().get(0).text());
    }
  }

  @Nested
  @DisplayName("parseHierarchical/collectHierarchical：抽 h1~h6/table/ul/p 结构树 + 标题栈")
  class HierarchicalMode {

    @Test
    @DisplayName("空 body → 空 nodes")
    void parseHierarchical_empty() {
      ParseIR ir = HtmlParser.parseHierarchical(Jsoup.parse("<html></html>").body());

      assertTrue(ir.nodes().isEmpty());
    }

    @Test
    @DisplayName("同级标题替换栈顶：h1/h2/h1 → 第二个 h1 与第一个 h1 同级（都挂根，pathInfo 都为空）")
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

      assertEquals(-1, a.parentId(), "h1 A 根");
      assertEquals(a.id(), b.parentId(), "h2 B 是 h1 A 的子级");

      assertEquals(-1, c.parentId(), "h1 C 同级还原（root），pathInfo 空栈 → 空");
      assertEquals("", c.pathInfo().pathContext());
    }

    @Test
    @DisplayName("同级 h2 出栈：h2 child 被 h2 sibling 替换；后续 p 挂 sibling 下，pathInfo 含 root+sibling")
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
          "h2 sibling 同级替换栈顶后 parent 回到 h1root");
      assertEquals("root", h2sibling.pathInfo().pathContext(), "栈 = [root, sibling] → root");

      assertEquals(BlockType.TEXT, pX.blockType());
      assertEquals(h2sibling.id(), pX.parentId());
      assertEquals(
          "root//sibling",
          pX.pathInfo().pathContext(),
          "p 路径只含 root→sibling（child 已出栈，不在路径上）");

      List<Integer> pathNodeIds =
          pX.pathInfo().path().stream().map(e -> e.nodeId()).toList();
      assertTrue(
          !pathNodeIds.contains(h2child.id()),
          "p.path 不应含已出栈的 h2 child");
    }

    @Test
    @DisplayName("table 抽 TABLE，text 保留 HTML")
    void parseHierarchical_tablePreservesHtml() {
      Element body =
          Jsoup.parse("<body><h1>T</h1><table><tr><td>v</td></tr></table></body>").body();
      ParseIR ir = HtmlParser.parseHierarchical(body);

      Node title = ir.nodes().get(0);
      Node table = ir.nodes().get(1);
      assertEquals(BlockType.TABLE, table.blockType());
      assertTrue(table.text().startsWith("<table>"), "TABLE.text 保留 outer HTML");
      assertEquals(title.id(), table.parentId());
    }

    @Test
    @DisplayName("ul/ol/li → LIST_ITEM，父 = 当前标题；嵌套 li 内其它标签不影响")
    void parseHierarchical_listItems() {
      Element body =
          Jsoup.parse(
                  "<body><h1>H</h1><ul><li>一</li><li>二</li></ul><ol><li>三</li></ol></body>")
              .body();
      ParseIR ir = HtmlParser.parseHierarchical(body);

      Node h = ir.nodes().get(0);
      assertEquals(4, ir.nodes().size(), "1 标题 + 3 列表项");
      for (int i = 1; i <= 3; i++) {
        Node item = ir.nodes().get(i);
        assertEquals(BlockType.LIST_ITEM, item.blockType());
        assertEquals(h.id(), item.parentId(), "item 挂 h 下");
      }
    }

    @Test
    @DisplayName("未识别容器（span）下钻到结构元素（title/p）")
    void parseHierarchical_descendsIntoSpan() {
      Element body =
          Jsoup.parse("<body><span><h1>深</h1><p>段落</p></span></body>").body();
      ParseIR ir = HtmlParser.parseHierarchical(body);

      assertEquals(2, ir.nodes().size(), "span 不算结构元素，下钻到 h1 + p");
      assertEquals(BlockType.TITLE, ir.nodes().get(0).blockType());
      assertEquals(BlockType.TEXT, ir.nodes().get(1).blockType());
    }

    @Test
    @DisplayName("未识别自定义标签（custom）走 default 分支下钻到子级结构元素")
    void parseHierarchical_unknownTagFallsThroughToDescend() {

      Element body =
          Jsoup.parse("<body><custom><h1>深</h1></custom></body>").body();
      ParseIR ir = HtmlParser.parseHierarchical(body);

      assertEquals(1, ir.nodes().size());
      assertEquals(BlockType.TITLE, ir.nodes().get(0).blockType());
    }
  }
}
