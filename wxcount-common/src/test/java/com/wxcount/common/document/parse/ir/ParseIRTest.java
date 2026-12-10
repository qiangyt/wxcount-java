/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse.ir;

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

@DisplayName("ParseIR + toTree() (real EasyDoc sample)")
class ParseIRTest {

  private static ParseIR ir;

  @BeforeAll
  static void loadFixture() throws Exception {
    String json;
    try (InputStream in =
        ParseIRTest.class.getResourceAsStream("/parse/easydoc-sample-output.json")) {
      assertNotNull(in, "test fixture should be on classpath: /parse/easydoc-sample-output.json");
      json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
    JsonNode result0 = JacksonHelper.readTree(json).path("data").path("results").path(0);
    ir = JacksonHelper.DEFAULT.mapper.treeToValue(result0, ParseIR.class);
    assertNotNull(ir);
  }

  @Test
  @DisplayName("field mapping: fileName/nodes(101)/markdown")
  void fieldMapping() {
    assertEquals("env_cookbook.pdf", ir.fileName());
    assertNotNull(ir.nodes());
    assertEquals(101, ir.nodes().size());
    assertNotNull(ir.markdown());
    assertEquals(10798, ir.markdown().length(), "full markdown should be 10798 characters");
  }

  @Test
  @DisplayName("toTree(): all 101 nodes land in tree (lossless, no omission no duplication)")
  void toTree_allNodesPresent() {
    List<TreeNode> roots = ir.toTree();
    Set<Integer> idsInTree = new HashSet<>();
    collectIds(roots, idsInTree);

    assertEquals(101, idsInTree.size(), "tree should contain exactly 101 nodes (lossless)");
    for (Node n : ir.nodes()) {
      assertTrue(idsInTree.contains(n.id()), "node id=" + n.id() + " should be in the tree");
    }
  }

  @Test
  @DisplayName("toTree(): 8 root Titles (parent_id=-1) in nodes order")
  void toTree_roots() {
    List<TreeNode> roots = ir.toTree();

    assertEquals(8, roots.size());
    List<Integer> expectedRootIds = List.of(1, 2, 16, 18, 35, 40, 66, 97);
    List<Integer> actualRootIds = roots.stream().map(t -> t.node().id()).toList();
    assertEquals(expectedRootIds, actualRootIds, "multiple roots should follow nodes order");
    for (TreeNode root : roots) {
      assertEquals(BlockType.TITLE, root.node().blockType(), "root nodes should all be Title");
      assertEquals(-1, root.node().parentId());
    }
  }

  @Test
  @DisplayName(
      "toTree(): parent-child relationship correct (children of id=2 include id=3 Figure and id=4 Text)")
  void toTree_parentChild() {
    List<TreeNode> roots = ir.toTree();
    TreeNode root2 = roots.stream().filter(t -> t.node().id() == 2).findFirst().orElseThrow();

    List<Integer> childIds = root2.children().stream().map(t -> t.node().id()).toList();
    assertTrue(childIds.contains(3), "id=2 should contain child id=3 (Figure)");
    assertTrue(childIds.contains(4), "id=2 should contain child id=4 (Text)");

    for (TreeNode child : root2.children()) {
      assertEquals(2, child.node().parentId());
    }
  }

  @Test
  @DisplayName("toTree(): deep nesting (id=91 under id=90, id=90 under id=68, id=68 under id=66)")
  void toTree_deepNesting() {
    List<TreeNode> roots = ir.toTree();
    TreeNode node66 = findById(roots, 66);
    TreeNode node68 = findById(node66.children(), 68);
    TreeNode node90 = findById(node68.children(), 90);
    TreeNode node91 = findById(node90.children(), 91);

    assertEquals("更新失败时的处理", node90.node().text());
    assertEquals(3, node91.node().pathInfo().path().size(), "id=91 should have 3-level path");
  }

  @Test
  @DisplayName(
      "toTree(): orphan node (parent not found) appended to end of root list, not silently dropped")
  void toTree_orphanAppendedToRoots() {

    Node orphan =
        new Node(
            BlockType.TEXT,
            "orphan",
            List.of(),
            999,
            888,
            new PathInfo("", List.of()),
            null,
            null,
            null);
    Node normal =
        new Node(
            BlockType.TITLE,
            "root",
            List.of(),
            1,
            -1,
            new PathInfo("", List.of()),
            null,
            null,
            null);
    ParseIR irWithOrphan = new ParseIR("f.pdf", List.of(normal, orphan), "md");

    List<TreeNode> roots = irWithOrphan.toTree();

    assertEquals(2, roots.size());
    assertEquals(1, roots.get(0).node().id());
    assertEquals(
        999,
        roots.get(1).node().id(),
        "orphan node should be appended to end of root list, not silently dropped");
  }

  private static void collectIds(List<TreeNode> tree, Set<Integer> acc) {
    for (TreeNode t : tree) {
      acc.add(t.node().id());
      collectIds(t.children(), acc);
    }
  }

  private static TreeNode findById(List<TreeNode> tree, int id) {
    List<TreeNode> stack = new ArrayList<>(tree);
    while (!stack.isEmpty()) {
      TreeNode t = stack.remove(0);
      if (t.node().id() == id) {
        return t;
      }
      stack.addAll(t.children());
    }
    throw new IllegalStateException("id=" + id + " not found in tree");
  }
}
