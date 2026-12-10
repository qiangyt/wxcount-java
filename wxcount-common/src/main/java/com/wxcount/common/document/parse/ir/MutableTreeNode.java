/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.parse.ir;

import java.util.ArrayList;
import java.util.List;

public class MutableTreeNode {
  private final Node node;
  private final List<MutableTreeNode> children = new ArrayList<>();

  public MutableTreeNode(Node node) {
    this.node = node;
  }

  public void addChild(MutableTreeNode child) {
    children.add(child);
  }

  public TreeNode freeze() {
    List<TreeNode> frozenChildren = new ArrayList<>(children.size());
    for (MutableTreeNode child : children) {
      frozenChildren.add(child.freeze());
    }
    return new TreeNode(node, List.copyOf(frozenChildren));
  }
}
