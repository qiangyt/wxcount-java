/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StringHelperTest {

  @Test
  void testCapitalize() {
    assertEquals("Hello", StringHelper.capitalize("hello"));
    assertEquals("Hello", StringHelper.capitalize("Hello"));
    assertNull(StringHelper.capitalize(null));
    assertEquals("  ", StringHelper.capitalize("  "));
  }

  @Test
  void testIsBlank() {
    assertTrue(StringHelper.isBlank(null));
    assertTrue(StringHelper.isBlank(""));
    assertTrue(StringHelper.isBlank("   "));
    assertFalse(StringHelper.isBlank("hello"));
  }

  @Test
  void testNotBlank() {
    assertFalse(StringHelper.notBlank(null));
    assertFalse(StringHelper.notBlank(""));
    assertFalse(StringHelper.notBlank("   "));
    assertTrue(StringHelper.notBlank("hello"));
  }

  @Test
  void testJoin() {
    java.util.List<String> list = java.util.Arrays.asList("a", "b", "c");
    assertEquals("a,b,c", StringHelper.join(",", list));
    assertNull(StringHelper.join(",", (java.util.Collection<String>) null));
  }

  @Test
  void testToString() {
    String[] array = {"a", "b", "c"};
    assertNotNull(StringHelper.toString(array));
  }
}
