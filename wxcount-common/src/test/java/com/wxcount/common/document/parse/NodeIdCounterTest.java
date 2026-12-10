/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.parse;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NodeIdCounterTest {

  @Test
  void testNext_startsAtOne() {
    NodeIdCounter counter = new NodeIdCounter();
    assertEquals(1, counter.next());
  }

  @Test
  void testNext_increments() {
    NodeIdCounter counter = new NodeIdCounter();
    assertEquals(1, counter.next());
    assertEquals(2, counter.next());
    assertEquals(3, counter.next());
  }

  @Test
  void testNext_multipleInstancesIndependent() {
    NodeIdCounter counter1 = new NodeIdCounter();
    NodeIdCounter counter2 = new NodeIdCounter();

    assertEquals(1, counter1.next());
    assertEquals(1, counter2.next());
    assertEquals(2, counter1.next());
    assertEquals(2, counter2.next());
  }

  @Test
  void testNext_sequentialCalls() {
    NodeIdCounter counter = new NodeIdCounter();
    for (int i = 1; i <= 100; i++) {
      assertEquals(i, counter.next());
    }
  }
}
