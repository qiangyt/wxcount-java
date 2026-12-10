/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.parse.ir;

import java.util.List;

public record TreeNode(Node node, List<TreeNode> children) {}
