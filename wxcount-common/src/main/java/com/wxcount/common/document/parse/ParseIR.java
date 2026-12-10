package com.wxcount.common.document.parse;

import com.fasterxml.jackson.annotation.JsonProperty;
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

  public record TreeNode(Node node, List<TreeNode> children) {}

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
            "[parse-ir] toTree 发现孤儿 node id={}, parentId={} 不存在，挂到根列表末尾",
            node.id(),
            node.parentId());
      } else {
        parent.children.add(current);
      }
    }
    roots.addAll(orphans);

    List<TreeNode> result = new ArrayList<>(roots.size());
    for (MutableTreeNode root : roots) {
      result.add(root.freeze());
    }
    return result;
  }

  private static final class MutableTreeNode {
    private final Node node;
    private final List<MutableTreeNode> children = new ArrayList<>();

    private MutableTreeNode(Node node) {
      this.node = node;
    }

    private TreeNode freeze() {
      List<TreeNode> frozenChildren = new ArrayList<>(children.size());
      for (MutableTreeNode child : children) {
        frozenChildren.add(child.freeze());
      }
      return new TreeNode(node, List.copyOf(frozenChildren));
    }
  }
}
