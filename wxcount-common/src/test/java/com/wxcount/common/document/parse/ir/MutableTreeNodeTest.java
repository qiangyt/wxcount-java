package com.wxcount.common.document.parse.ir;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("MutableTreeNode.freeze")
class MutableTreeNodeTest {

  private static Node node(int id, String text) {
    return new Node(
        BlockType.TITLE, text, List.of(), id, -1, new PathInfo("", List.of()), null, null, null);
  }

  @Test
  @DisplayName("单节点无 children：freeze 后 TreeNode.children 为空 list，原 node 引用保留")
  void freeze_leafNode() {
    Node n = node(1, "Root");
    MutableTreeNode mut = new MutableTreeNode(n);

    TreeNode frozen = mut.freeze();

    assertSame(n, frozen.node(), "frozen.node 应保留原引用（无损）");
    assertTrue(frozen.children().isEmpty(), "无 children → 空 list");
  }

  @Test
  @DisplayName("单层多 children：freeze 后 children 按 addChild 顺序排列")
  void freeze_singleLayerMultipleChildren() {
    Node root = node(1, "root");
    Node a = node(2, "a");
    Node b = node(3, "b");
    Node c = node(4, "c");

    MutableTreeNode mut = new MutableTreeNode(root);
    mut.addChild(new MutableTreeNode(a));
    mut.addChild(new MutableTreeNode(b));
    mut.addChild(new MutableTreeNode(c));

    TreeNode frozen = mut.freeze();

    assertEquals(3, frozen.children().size());
    assertSame(a, frozen.children().get(0).node());
    assertSame(b, frozen.children().get(1).node());
    assertSame(c, frozen.children().get(2).node(), "children 顺序 = addChild 顺序");
  }

  @Test
  @DisplayName("多层递归：孙子节点也被冻结（递归调用 freeze）")
  void freeze_recursiveGrandchildren() {
    Node root = node(1, "root");
    Node mid = node(2, "mid");
    Node leaf = node(3, "leaf");

    MutableTreeNode rootMut = new MutableTreeNode(root);
    MutableTreeNode midMut = new MutableTreeNode(mid);
    MutableTreeNode leafMut = new MutableTreeNode(leaf);

    rootMut.addChild(midMut);
    midMut.addChild(leafMut);

    TreeNode frozenRoot = rootMut.freeze();

    assertEquals(1, frozenRoot.children().size());
    TreeNode frozenMid = frozenRoot.children().get(0);
    assertSame(mid, frozenMid.node());
    assertEquals(1, frozenMid.children().size());
    TreeNode frozenLeaf = frozenMid.children().get(0);
    assertSame(leaf, frozenLeaf.node());
    assertTrue(frozenLeaf.children().isEmpty());
  }

  @Test
  @DisplayName("冻结后 children 不可修改（List.copyOf 返回不可变 list）")
  void freeze_childrenAreImmutable() {
    Node root = node(1, "root");
    Node child = node(2, "child");
    MutableTreeNode mut = new MutableTreeNode(root);
    mut.addChild(new MutableTreeNode(child));

    TreeNode frozen = mut.freeze();

    assertThrows(
        UnsupportedOperationException.class,
        () -> frozen.children().add(new TreeNode(node(99, "x"), List.of())),
        "frozen.children 应不可变（防调用方 push 突变）");
  }
}
