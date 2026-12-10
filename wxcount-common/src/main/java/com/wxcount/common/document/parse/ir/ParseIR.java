/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.parse.ir;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.wxcount.common.document.parse.ParseMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public record ParseIR(
    @JsonProperty("file_name") String fileName,
    @JsonProperty("nodes") List<Node> nodes,
    @JsonProperty("markdown") String markdown) {

  @SuppressWarnings("PMD.UseConcurrentHashMap")
  public List<TreeNode> toTree() {
    Map<Integer, MutableTreeNode> byId = new HashMap<>();

    for (Node node : nodes) {
      byId.put(node.id(), new MutableTreeNode(node));
    }

    List<MutableTreeNode> roots = new ArrayList<>();
    List<MutableTreeNode> orphans = new ArrayList<>();

    for (Node node : nodes) {
      MutableTreeNode current = byId.get(node.id());
      if (node.parentId() == -1) {
        roots.add(current);
        continue;
      }
      MutableTreeNode parent = byId.get(node.parentId());
      if (parent == null) {

        orphans.add(current);
        log.warn(
            "[parse-ir] toTree found orphan node id={}, parentId={} does not exist, appended to root list",
            node.id(),
            node.parentId());
      } else {
        parent.addChild(current);
      }
    }
    roots.addAll(orphans);

    List<TreeNode> result = new ArrayList<>(roots.size());
    for (MutableTreeNode root : roots) {
      result.add(root.freeze());
    }
    return result;
  }
}
