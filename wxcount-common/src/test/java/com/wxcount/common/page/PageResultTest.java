/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.page;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PageResultTest {

  @Test
  void testCreateWithContent() {
    PageResult<String> result = new PageResult<>(List.of("a", "b"), 1, 10, 20);
    assertEquals(List.of("a", "b"), result.content());
    assertEquals(1, result.page());
    assertEquals(10, result.size());
    assertEquals(20, result.totalElements());
    assertEquals(2, result.totalPages());
    assertTrue(result.hasNext());
    assertFalse(result.hasPrevious());
  }

  @Test
  void testEmpty() {
    PageResult<String> result = PageResult.empty(1, 10);
    assertTrue(result.content().isEmpty());
    assertEquals(0, result.totalElements());
    assertEquals(0, result.totalPages());
    assertFalse(result.hasNext());
    assertFalse(result.hasPrevious());
  }

  @Test
  void testLastPage() {
    PageResult<String> result = new PageResult<>(List.of("a"), 2, 10, 20);
    assertFalse(result.hasNext());
    assertTrue(result.hasPrevious());
  }

  @Test
  void testFromSpringPage() {
    PageResult<String> result = PageResult.fromSpringPage(List.of("a"), 0, 10, 20);
    assertEquals(1, result.page());
  }

  @Test
  void testSinglePage() {
    PageResult<String> result = new PageResult<>(List.of("a"), 1, 10, 5);
    assertEquals(1, result.totalPages());
    assertFalse(result.hasNext());
  }
}
