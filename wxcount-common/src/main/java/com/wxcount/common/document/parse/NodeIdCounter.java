/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.parse;

import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;

public class NodeIdCounter {

  private int next = 1;

  public int next() {
    int id = next;
    next += 1;
    return id;
  }
}
