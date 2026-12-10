package com.wxcount.common.document.parse;

final class NodeIdCounter {

  private int next = 1;

  int next() {
    int id = next;
    next += 1;
    return id;
  }
}
