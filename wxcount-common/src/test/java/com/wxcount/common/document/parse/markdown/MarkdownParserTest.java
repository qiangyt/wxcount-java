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

@DisplayName("MarkdownParser（md → 结构树 ParseIR）")
class MarkdownParserTest {

  private final MarkdownParser parser = new MarkdownParser();

  private ParseIR parse(String md) throws Exception {
    InputStream in = new ByteArrayInputStream(md.getBytes(StandardCharsets.UTF_8));
    return parser.parse(in, "md");
  }

  @Test
  @DisplayName("多级标题：# A / ## B / # C → TITLE 嵌套，parentId 链 + pathInfo 标题栈")
  void shouldNestHeadings() throws Exception {
    String md = "# A\n\n## B\n\n# C\n";
    ParseIR ir = parse(md);

    assertEquals(3, ir.nodes().size(), "3 个标题 node");
    Node a = ir.nodes().get(0);
    Node b = ir.nodes().get(1);
    Node c = ir.nodes().get(2);

    assertEquals(BlockType.TITLE, a.blockType());
    assertEquals("A", a.text());
    assertEquals(-1, a.parentId(), "# A 为根");
    assertEquals("", a.pathInfo().pathContext(), "# A pathContext 空");
    assertTrue(a.pathInfo().path().isEmpty(), "# A path 空");

    assertEquals(BlockType.TITLE, b.blockType());
    assertEquals("B", b.text());
    assertEquals(a.id(), b.parentId(), "## B 是 # A 的子级");
    assertEquals("A", b.pathInfo().pathContext(), "## B pathContext=A");
    assertEquals(1, b.pathInfo().path().size(), "## B path 含 1 祖先");
    assertEquals("A", b.pathInfo().path().get(0).title());
    assertEquals(a.id(), b.pathInfo().path().get(0).nodeId());

    assertEquals(BlockType.TITLE, c.blockType());
    assertEquals("C", c.text());
    assertEquals(-1, c.parentId(), "# C 与 # A 同级 → 根");
    assertEquals("", c.pathInfo().pathContext(), "# C pathContext 空");
  }

  @Test
  @DisplayName("段落：TEXT 挂当前标题下，pathInfo 含标题栈")
  void shouldAttachParagraphToCurrentHeading() throws Exception {
    String md = "# 指南\n\n## 部署\n\n这是部署段落。\n";
    ParseIR ir = parse(md);

    assertEquals(3, ir.nodes().size());
    Node guide = ir.nodes().get(0);
    Node deploy = ir.nodes().get(1);
    Node para = ir.nodes().get(2);

    assertEquals(BlockType.TEXT, para.blockType());
    assertEquals("这是部署段落。", para.text());
    assertEquals(deploy.id(), para.parentId(), "段落挂 ## 部署 下");
    assertEquals("指南//部署", para.pathInfo().pathContext(), "段落 pathContext=指南//部署");
    assertEquals(2, para.pathInfo().path().size(), "段落 path 含 2 祖先");
    assertEquals("指南", para.pathInfo().path().get(0).title());
    assertEquals("部署", para.pathInfo().path().get(1).title());
    assertEquals(guide.id(), para.pathInfo().path().get(0).nodeId());
    assertEquals(deploy.id(), para.pathInfo().path().get(1).nodeId());
  }

  @Test
  @DisplayName("GFM 表格：TABLE，text 保留原始 md 表格文本")
  void shouldParseTable() throws Exception {
    String md = "# 配置\n\n| 名 | 值 |\n| --- | --- |\n| a | 1 |\n";
    ParseIR ir = parse(md);

    Node title = ir.nodes().get(0);
    Node table = ir.nodes().get(1);
    assertEquals(BlockType.TABLE, table.blockType());
    assertTrue(table.text().contains("| 名 | 值 |"), "TABLE text 保留原始 md 表格");
    assertTrue(table.text().contains("| a | 1 |"), "TABLE text 含数据行");
    assertEquals(title.id(), table.parentId(), "表格挂标题下");
  }

  @Test
  @DisplayName("列表项：- / * / 1. → LIST_ITEM，挂当前标题下")
  void shouldParseListItems() throws Exception {
    String md = "# 步骤\n\n- 第一项\n* 第二项\n1. 第三项\n";
    ParseIR ir = parse(md);

    Node title = ir.nodes().get(0);
    assertEquals(4, ir.nodes().size(), "1 标题 + 3 列表项");
    for (int i = 1; i <= 3; i++) {
      Node item = ir.nodes().get(i);
      assertEquals(BlockType.LIST_ITEM, item.blockType(), "列表项 blockType=LIST_ITEM");
      assertEquals(title.id(), item.parentId(), "列表项挂标题下");
    }
    assertEquals("第一项", ir.nodes().get(1).text());
    assertEquals("第二项", ir.nodes().get(2).text());
    assertEquals("第三项", ir.nodes().get(3).text());
  }

  @Test
  @DisplayName("标题前内容：parentId=-1（挂根），pathInfo 空")
  void shouldAttachPreambleToRoot() throws Exception {
    String md = "前言段落。\n\n# 标题\n";
    ParseIR ir = parse(md);

    Node preamble = ir.nodes().get(0);
    assertEquals(BlockType.TEXT, preamble.blockType());
    assertEquals("前言段落。", preamble.text());
    assertEquals(-1, preamble.parentId(), "标题前内容挂根");
    assertEquals("", preamble.pathInfo().pathContext(), "前言 pathInfo 空");
  }

  @Test
  @DisplayName("代码块：fenced 块内 # 不误判为标题，整体按文本处理")
  void shouldNotTreatCodeFenceContentAsHeading() throws Exception {
    String md = "# 标题\n\n```\n# 不是标题\n- 不是列表\n```\n";
    ParseIR ir = parse(md);

    long titleCount = ir.nodes().stream().filter(n -> n.blockType() == BlockType.TITLE).count();
    assertEquals(1, titleCount, "fenced 内 # 不误判为标题");
  }

  @Test
  @DisplayName("markdown 字段 = 原文")
  void shouldKeepMarkdownAsSource() throws Exception {
    String md = "# A\n\n段落。\n";
    ParseIR ir = parse(md);
    assertEquals(md, ir.markdown(), "markdown 字段保留原文");
  }

  @Test
  @DisplayName("node id 全局唯一")
  void shouldAssignUniqueIds() throws Exception {
    String md = "# A\n\n## B\n\n段落。\n\n- 项\n";
    ParseIR ir = parse(md);
    long distinct = ir.nodes().stream().map(Node::id).distinct().count();
    assertEquals(ir.nodes().size(), distinct, "node id 全局唯一");
  }
}
