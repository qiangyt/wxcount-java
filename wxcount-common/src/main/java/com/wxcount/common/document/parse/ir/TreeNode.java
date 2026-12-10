package com.wxcount.common.document.parse.ir;

import java.util.List;

public record TreeNode(Node node, List<TreeNode> children) {}
