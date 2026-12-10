package com.wxcount.common.document.parse.html;

import com.wxcount.common.document.parse.ParseMode;
import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("HtmlParser（jsoup，FLAT/HIERARCHICAL 两模式）")
class HtmlParserTest {

  private ParseIR parse(String html, ParseMode mode) throws Exception {
    InputStream in = new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8));
    return new HtmlParser(mode).parse(in, "html");
  }

  @Test
  @DisplayName("mode() accessor 返回构造器注入的 ParseMode")
  void shouldExposeMode() {
    assertSame(ParseMode.FLAT, new HtmlParser(ParseMode.FLAT).mode());
    assertSame(ParseMode.HIERARCHICAL, new HtmlParser(ParseMode.HIERARCHICAL).mode());
  }

  @Test
  @DisplayName("FLAT：strip tags，p/div 边界切扁平 TEXT（parentId=-1），pathInfo 空")
  void flatShouldStripTagsToFlatText() throws Exception {
    String html = "<html><body><p>第一段</p><div>第二段</div><p>第三段</p></body></html>";
    ParseIR ir = parse(html, ParseMode.FLAT);

    assertEquals(3, ir.nodes().size(), "3 个块级元素 → 3 个扁平 TEXT");
    for (Node n : ir.nodes()) {
      assertEquals(BlockType.TEXT, n.blockType(), "FLAT 全为 TEXT");
      assertEquals(-1, n.parentId(), "FLAT 平铺 parentId=-1");
      assertEquals("", n.pathInfo().pathContext(), "FLAT pathInfo 空");
      assertTrue(n.pathInfo().path().isEmpty(), "FLAT path 空");
    }
    assertEquals("第一段", ir.nodes().get(0).text());
    assertEquals("第二段", ir.nodes().get(1).text());
    assertEquals("第三段", ir.nodes().get(2).text());
  }

  @Test
  @DisplayName("FLAT：h1/table/li 不抽结构，统一 strip 为扁平 TEXT")
  void flatShouldNotExtractStructure() throws Exception {
    String html = "<html><body><h1>标题</h1><p>正文</p></body></html>";
    ParseIR ir = parse(html, ParseMode.FLAT);

    for (Node n : ir.nodes()) {
      assertEquals(BlockType.TEXT, n.blockType(), "FLAT 不抽 TITLE，全 TEXT");
      assertEquals(-1, n.parentId());
    }
  }

  @Test
  @DisplayName("HIERARCHICAL：h1/h2/h1 → TITLE 嵌套，parentId 链 + pathInfo 标题栈")
  void hierarchicalShouldNestHeadings() throws Exception {
    String html = "<html><body><h1>A</h1><h2>B</h2><h1>C</h1></body></html>";
    ParseIR ir = parse(html, ParseMode.HIERARCHICAL);

    assertEquals(3, ir.nodes().size());
    Node a = ir.nodes().get(0);
    Node b = ir.nodes().get(1);
    Node c = ir.nodes().get(2);

    assertEquals(BlockType.TITLE, a.blockType());
    assertEquals("A", a.text());
    assertEquals(-1, a.parentId(), "h1 A 为根");
    assertEquals("", a.pathInfo().pathContext());

    assertEquals(BlockType.TITLE, b.blockType());
    assertEquals("B", b.text());
    assertEquals(a.id(), b.parentId(), "h2 B 是 h1 A 的子级");
    assertEquals("A", b.pathInfo().pathContext());

    assertEquals(BlockType.TITLE, c.blockType());
    assertEquals(-1, c.parentId(), "h1 C 与 h1 A 同级 → 根");
    assertEquals("", c.pathInfo().pathContext());
  }

  @Test
  @DisplayName("HIERARCHICAL：p → TEXT 挂当前标题下，pathInfo 含标题栈")
  void hierarchicalShouldAttachParagraph() throws Exception {
    String html = "<html><body><h1>指南</h1><h2>部署</h2><p>部署段落。</p></body></html>";
    ParseIR ir = parse(html, ParseMode.HIERARCHICAL);

    Node guide = ir.nodes().get(0);
    Node deploy = ir.nodes().get(1);
    Node para = ir.nodes().get(2);

    assertEquals(BlockType.TEXT, para.blockType());
    assertEquals("部署段落。", para.text());
    assertEquals(deploy.id(), para.parentId(), "段落挂 h2 部署 下");
    assertEquals("指南//部署", para.pathInfo().pathContext());
    assertEquals(2, para.pathInfo().path().size());
    assertEquals(guide.id(), para.pathInfo().path().get(0).nodeId());
    assertEquals(deploy.id(), para.pathInfo().path().get(1).nodeId());
  }

  @Test
  @DisplayName("HIERARCHICAL：table → TABLE，text 保留 HTML")
  void hierarchicalShouldParseTable() throws Exception {
    String html =
        "<html><body><h1>配置</h1><table><tr><th>名</th></tr><tr><td>a</td></tr></table></body></html>";
    ParseIR ir = parse(html, ParseMode.HIERARCHICAL);

    Node title = ir.nodes().get(0);
    Node table = ir.nodes().get(1);
    assertEquals(BlockType.TABLE, table.blockType());
    assertTrue(table.text().contains("<table>"), "TABLE text 保留 HTML");
    assertTrue(table.text().contains("a"), "TABLE text 含数据");
    assertEquals(title.id(), table.parentId(), "表格挂标题下");
  }

  @Test
  @DisplayName("HIERARCHICAL：ul/li → LIST_ITEM，挂当前标题下")
  void hierarchicalShouldParseListItems() throws Exception {
    String html = "<html><body><h1>步骤</h1><ul><li>第一项</li><li>第二项</li></ul></body></html>";
    ParseIR ir = parse(html, ParseMode.HIERARCHICAL);

    Node title = ir.nodes().get(0);
    assertEquals(3, ir.nodes().size(), "1 标题 + 2 列表项");
    for (int i = 1; i <= 2; i++) {
      Node item = ir.nodes().get(i);
      assertEquals(BlockType.LIST_ITEM, item.blockType());
      assertEquals(title.id(), item.parentId(), "列表项挂标题下");
    }
    assertEquals("第一项", ir.nodes().get(1).text());
    assertEquals("第二项", ir.nodes().get(2).text());
  }

  @Test
  @DisplayName("node id 全局唯一")
  void shouldAssignUniqueIds() throws Exception {
    String html = "<html><body><h1>A</h1><p>段落</p><ul><li>项</li></ul></body></html>";
    ParseIR ir = parse(html, ParseMode.HIERARCHICAL);
    long distinct = ir.nodes().stream().map(Node::id).distinct().count();
    assertEquals(ir.nodes().size(), distinct, "node id 全局唯一");
  }
}
