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

@DisplayName("TxtParser（txt → 扁平 ParseIR）")
class TxtParserTest {

  private final TxtParser parser = new TxtParser();

  private ParseIR parse(String txt) throws Exception {
    InputStream in = new ByteArrayInputStream(txt.getBytes(StandardCharsets.UTF_8));
    return parser.parse(in, "txt");
  }

  @Test
  @DisplayName("空行分隔：两段 → 两个扁平 TEXT node（parentId=-1，pathInfo/layoutBlocks 空）")
  void shouldSplitByBlankLine() throws Exception {
    ParseIR ir = parse("第一段文字。\n\n第二段文字。\n");

    assertEquals(2, ir.nodes().size(), "空行分隔出 2 段");
    Node first = ir.nodes().get(0);
    Node second = ir.nodes().get(1);

    assertEquals(BlockType.TEXT, first.blockType());
    assertEquals("第一段文字。", first.text());
    assertEquals(-1, first.parentId(), "扁平平铺 parentId=-1");
    assertEquals("", first.pathInfo().pathContext(), "txt 无层级，pathContext 空");
    assertTrue(first.pathInfo().path().isEmpty(), "txt 无层级，path 空");
    assertTrue(first.layoutBlocks().isEmpty(), "txt 无页概念，layoutBlocks 空");

    assertEquals(BlockType.TEXT, second.blockType());
    assertEquals("第二段文字。", second.text());
    assertEquals(-1, second.parentId());
    assertTrue(second.layoutBlocks().isEmpty());

    assertTrue(second.id() > first.id(), "id 自增");
  }

  @Test
  @DisplayName("单换行不切段：连续单换行聚为一段，仅空行切段")
  void shouldNotSplitOnSingleNewline() throws Exception {
    ParseIR ir = parse("行一\n行二\n\n行三\n");

    assertEquals(2, ir.nodes().size(), "单换行不切段，空行才切");
    assertEquals("行一\n行二", ir.nodes().get(0).text(), "段内单换行保留");
    assertEquals("行三", ir.nodes().get(1).text());
  }

  @Test
  @DisplayName("fileName=null，markdown=全文")
  void shouldSetFileNameNullAndMarkdownFullText() throws Exception {
    String txt = "第一段。\n\n第二段。\n";
    ParseIR ir = parse(txt);

    assertNull(ir.fileName(), "txt 流无文件名");
    assertEquals(txt, ir.markdown(), "markdown=全文原文");
  }

  @Test
  @DisplayName("全空白输入 → nodes 空列表")
  void shouldReturnEmptyNodesForBlankInput() throws Exception {
    ParseIR ir = parse("   \n\n  \t \n");

    assertTrue(ir.nodes().isEmpty(), "全空白 → 无段落 node");
    assertNull(ir.fileName());
  }

  @Test
  @DisplayName("空输入 → nodes 空列表")
  void shouldReturnEmptyNodesForEmptyInput() throws Exception {
    ParseIR ir = parse("");

    assertTrue(ir.nodes().isEmpty(), "空输入 → 无段落 node");
  }
}
