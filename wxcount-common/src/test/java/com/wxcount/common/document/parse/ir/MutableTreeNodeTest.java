/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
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
  @DisplayName(
      "single node without children: TreeNode.children is empty list after freeze, original node reference preserved")
  void freeze_leafNode() {
    Node n = node(1, "Root");
    MutableTreeNode mut = new MutableTreeNode(n);

    TreeNode frozen = mut.freeze();

    assertSame(n, frozen.node(), "frozen.node should preserve original reference (lossless)");
    assertTrue(frozen.children().isEmpty(), "no children -> empty list");
  }

  @Test
  @DisplayName("single layer multiple children: children ordered by addChild order after freeze")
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
    assertSame(c, frozen.children().get(2).node(), "children order = addChild order");
  }

  @Test
  @DisplayName("multi-layer recursion: grandchild nodes also frozen (recursive freeze call)")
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
  @DisplayName("children immutable after freeze (List.copyOf returns immutable list)")
  void freeze_childrenAreImmutable() {
    Node root = node(1, "root");
    Node child = node(2, "child");
    MutableTreeNode mut = new MutableTreeNode(root);
    mut.addChild(new MutableTreeNode(child));

    TreeNode frozen = mut.freeze();

    assertThrows(
        UnsupportedOperationException.class,
        () -> frozen.children().add(new TreeNode(node(99, "x"), List.of())),
        "frozen.children should be immutable (prevent caller push mutation)");
  }
}
