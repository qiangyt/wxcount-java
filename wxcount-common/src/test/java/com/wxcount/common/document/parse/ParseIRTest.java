package com.wxcount.common.document.parse;

import com.wxcount.common.json.JacksonHelper;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("ParseIR + toTree()（真实 EasyDoc 样本）")
class ParseIRTest {

  private static ParseIR ir;

  @BeforeAll
  static void loadFixture() throws Exception {
    String json;
    try (InputStream in =
        ParseIRTest.class.getResourceAsStream("/parse/easydoc-sample-output.json")) {
      assertNotNull(in, "测试 fixture 应在 classpath: /parse/easydoc-sample-output.json");
      json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
    JsonNode result0 = JacksonHelper.readTree(json).path("data").path("results").path(0);
    ir = JacksonHelper.DEFAULT.mapper.treeToValue(result0, ParseIR.class);
    assertNotNull(ir);
  }

  @Test
  @DisplayName("字段映射: fileName/nodes(101)/markdown")
  void fieldMapping() {
    assertEquals("env_cookbook.pdf", ir.fileName());
    assertNotNull(ir.nodes());
    assertEquals(101, ir.nodes().size());
    assertNotNull(ir.markdown());
    assertEquals(10798, ir.markdown().length(), "markdown 全文应为 10798 字符");
  }

  @Test
  @DisplayName("toTree(): 101 节点全落树（无损，无遗漏无重复）")
  void toTree_allNodesPresent() {
    List<ParseIR.TreeNode> roots = ir.toTree();
    Set<Integer> idsInTree = new HashSet<>();
    collectIds(roots, idsInTree);

    assertEquals(101, idsInTree.size(), "树中应恰好 101 个节点（无损）");
    for (Node n : ir.nodes()) {
      assertTrue(idsInTree.contains(n.id()), "node id=" + n.id() + " 应落在树中");
    }
  }

  @Test
  @DisplayName("toTree(): 8 个根 Title（parent_id=-1）按 nodes 顺序")
  void toTree_roots() {
    List<ParseIR.TreeNode> roots = ir.toTree();

    assertEquals(8, roots.size());
    List<Integer> expectedRootIds = List.of(1, 2, 16, 18, 35, 40, 66, 97);
    List<Integer> actualRootIds = roots.stream().map(t -> t.node().id()).toList();
    assertEquals(expectedRootIds, actualRootIds, "多根应按 nodes 顺序");
    for (ParseIR.TreeNode root : roots) {
      assertEquals(BlockType.TITLE, root.node().blockType(), "根节点应全为 Title");
      assertEquals(-1, root.node().parentId());
    }
  }

  @Test
  @DisplayName("toTree(): 父子关系正确（id=2 的子节点含 id=3 Figure 与 id=4 Text）")
  void toTree_parentChild() {
    List<ParseIR.TreeNode> roots = ir.toTree();
    ParseIR.TreeNode root2 =
        roots.stream().filter(t -> t.node().id() == 2).findFirst().orElseThrow();

    List<Integer> childIds = root2.children().stream().map(t -> t.node().id()).toList();
    assertTrue(childIds.contains(3), "id=2 应含子节点 id=3（Figure）");
    assertTrue(childIds.contains(4), "id=2 应含子节点 id=4（Text）");

    for (ParseIR.TreeNode child : root2.children()) {
      assertEquals(2, child.node().parentId());
    }
  }

  @Test
  @DisplayName("toTree(): 深层嵌套（id=91 在 id=90 下，id=90 在 id=68 下，id=68 在 id=66 下）")
  void toTree_deepNesting() {
    List<ParseIR.TreeNode> roots = ir.toTree();
    ParseIR.TreeNode node66 = findById(roots, 66);
    ParseIR.TreeNode node68 = findById(node66.children(), 68);
    ParseIR.TreeNode node90 = findById(node68.children(), 90);
    ParseIR.TreeNode node91 = findById(node90.children(), 91);

    assertEquals("更新失败时的处理", node90.node().text());
    assertEquals(3, node91.node().pathInfo().path().size(), "id=91 应有 3 级 path");
  }

  @Test
  @DisplayName("toTree(): 孤儿 node（parent 找不到）挂到根列表末尾，不静默丢弃")
  void toTree_orphanAppendedToRoots() {

    Node orphan =
        new Node(
            BlockType.TEXT,
            "孤儿",
            List.of(),
            999,
            888,
            new PathInfo("", List.of()),
            null,
            null,
            null);
    Node normal =
        new Node(
            BlockType.TITLE, "根", List.of(), 1, -1, new PathInfo("", List.of()), null, null, null);
    ParseIR irWithOrphan = new ParseIR("f.pdf", List.of(normal, orphan), "md");

    List<ParseIR.TreeNode> roots = irWithOrphan.toTree();

    assertEquals(2, roots.size());
    assertEquals(1, roots.get(0).node().id());
    assertEquals(999, roots.get(1).node().id(), "孤儿 node 应挂到根列表末尾，不静默丢弃");
  }

  private static void collectIds(List<ParseIR.TreeNode> tree, Set<Integer> acc) {
    for (ParseIR.TreeNode t : tree) {
      acc.add(t.node().id());
      collectIds(t.children(), acc);
    }
  }

  private static ParseIR.TreeNode findById(List<ParseIR.TreeNode> tree, int id) {
    List<ParseIR.TreeNode> stack = new ArrayList<>(tree);
    while (!stack.isEmpty()) {
      ParseIR.TreeNode t = stack.remove(0);
      if (t.node().id() == id) {
        return t;
      }
      stack.addAll(t.children());
    }
    throw new IllegalStateException("树中找不到 id=" + id);
  }
}
