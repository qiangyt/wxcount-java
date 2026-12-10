package com.wxcount.common.document.parse.ir;

import com.wxcount.common.json.JacksonHelper;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Node 字段映射（D3 逐字段，真实 EasyDoc 样本）")
class NodeTest {

  private static JsonNode nodes;

  @BeforeAll
  static void loadFixture() throws Exception {
    String json;
    try (InputStream in = NodeTest.class.getResourceAsStream("/parse/easydoc-sample-output.json")) {
      assertNotNull(in, "测试 fixture 应在 classpath: /parse/easydoc-sample-output.json");
      json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
    nodes = JacksonHelper.readTree(json).path("data").path("results").path(0).path("nodes");
    assertEquals(101, nodes.size(), "样本应有 101 个 node");
  }

  private static JsonNode nodeJsonById(int id) {
    for (JsonNode n : nodes) {
      if (n.path("id").asInt() == id) {
        return n;
      }
    }
    throw new IllegalStateException("样本中找不到 id=" + id + " 的 node");
  }

  private static Node nodeById(int id) {
    return JacksonHelper.DEFAULT.mapper.treeToValue(nodeJsonById(id), Node.class);
  }

  @Test
  @DisplayName("根 Title node（id=1）: blockType/text/layoutBlocks/id/parentId=-1/pathInfo 空")
  void rootTitleNode() {
    Node node = nodeById(1);

    assertEquals(BlockType.TITLE, node.blockType());
    assertEquals("环境部署指南", node.text());
    assertEquals(1, node.id());
    assertEquals(-1, node.parentId(), "parent_id=-1 表根");

    assertNotNull(node.layoutBlocks());
    assertEquals(1, node.layoutBlocks().size());
    LayoutBlock lb = node.layoutBlocks().get(0);
    assertEquals(1, lb.pageNumber());
    assertEquals("PixelSpace", lb.system());

    assertNotNull(node.pathInfo());
    assertEquals("", node.pathInfo().pathContext());
    assertTrue(node.pathInfo().path().isEmpty());

    assertNull(node.image(), "Title node 无 image");
    assertNull(node.vlmUnderstanding(), "Title node 无 vlm_understanding");
    assertNull(node.formula(), "formula 为预留字段，EasyDoc 不产出");
  }

  @Test
  @DisplayName("Text node（id=4）: 正文 + parentId 指向父 Title + pathInfo 层级")
  void textNode() {
    Node node = nodeById(4);

    assertEquals(BlockType.TEXT, node.blockType());
    assertTrue(node.text().startsWith("系统采用三节点分布式部署架构"), "text 应为正文段落");
    assertEquals(4, node.id());
    assertEquals(2, node.parentId());

    assertNotNull(node.pathInfo());
    assertEquals("部署拓扑", node.pathInfo().pathContext());
    assertEquals(1, node.pathInfo().path().size());
    assertEquals(new PathEntry(2, "Title", "部署拓扑"), node.pathInfo().path().get(0));

    assertNull(node.image());
    assertNull(node.vlmUnderstanding());
    assertNull(node.formula());
  }

  @Test
  @DisplayName("Table node（id=75）: text 存 HTML，无 image/vlm")
  void tableNode() {
    Node node = nodeById(75);

    assertEquals(BlockType.TABLE, node.blockType());
    assertTrue(node.text().startsWith("<table>"), "Table 的 text 应存 HTML");
    assertTrue(node.text().contains("<thead>"), "Table HTML 应含 thead");
    assertEquals(75, node.id());
    assertEquals(68, node.parentId());

    assertNotNull(node.layoutBlocks());
    assertEquals(8, node.layoutBlocks().get(0).pageNumber());

    assertNull(node.image(), "Table node 无 image");
    assertNull(node.vlmUnderstanding(), "Table node 无 vlm_understanding");
    assertNull(node.formula());
  }

  @Test
  @DisplayName("Figure node（id=3）: image + vlmUnderstanding 非空（D3 关键字段）")
  void figureNode() {
    Node node = nodeById(3);

    assertEquals(BlockType.FIGURE, node.blockType());
    assertEquals("", node.text(), "Figure 的 text 为空串");
    assertEquals(3, node.id());
    assertEquals(2, node.parentId());

    assertNotNull(node.image(), "Figure node 应有 image");
    assertEquals(1, node.image().size());
    ImageRef img = node.image().get(0);
    assertEquals("png", img.format());
    assertTrue(img.url().startsWith("https://"), "image url 应为 https 直链");

    assertNotNull(node.vlmUnderstanding(), "Figure node 应有 vlm_understanding");
    assertTrue(node.vlmUnderstanding().contains("整图解读"), "vlm_understanding 应为 VLM 语义文本");

    assertNull(node.formula(), "formula 为预留字段");
  }

  @Test
  @DisplayName("全部 101 个 node 反序列化：9 字段核心（blockType/text/layoutBlocks/id/pathInfo）均非 null")
  void allNodes_deserializeCoreFieldsNonNull() {
    for (JsonNode n : nodes) {
      Node node = JacksonHelper.DEFAULT.mapper.treeToValue(n, Node.class);
      assertNotNull(node.blockType(), "id=" + node.id() + " blockType 不应为 null");
      assertNotNull(node.text(), "id=" + node.id() + " text 不应为 null");
      assertNotNull(node.layoutBlocks(), "id=" + node.id() + " layoutBlocks 不应为 null");
      assertNotNull(node.pathInfo(), "id=" + node.id() + " pathInfo 不应为 null");

    }
  }
}
