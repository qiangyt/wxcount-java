/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HolderTest {

  @Test
  void testHolderDefaultConstructor() {
    Holder<String> holder = new Holder<>();
    assertNull(holder.get());
  }

  @Test
  void testHolderWithValueConstructor() {
    Holder<String> holder = new Holder<>("hello");
    assertEquals("hello", holder.get());
  }

  @Test
  void testHolderOfStaticMethod() {
    Holder<Integer> holder = Holder.of(42);
    assertEquals(42, holder.get());
  }

  @Test
  void testHolderSetAndGet() {
    Holder<String> holder = new Holder<>();
    holder.set("world");
    assertEquals("world", holder.get());
  }

  @Test
  void testHolderSetNewValue() {
    Holder<String> holder = new Holder<>("old");
    holder.set("new");
    assertEquals("new", holder.get());
  }

  @Test
  void testHolderSetNull() {
    Holder<String> holder = new Holder<>("value");
    holder.set(null);
    assertNull(holder.get());
  }

  @Test
  void testHolderGenericType() {
    Holder<Integer> intHolder = Holder.of(100);
    assertEquals(100, intHolder.get());

    Holder<String> stringHolder = Holder.of("test");
    assertEquals("test", stringHolder.get());
  }

  @Test
  void testHolderOverwriteMultipleTimes() {
    Holder<Integer> holder = new Holder<>(0);
    holder.set(1);
    holder.set(2);
    holder.set(3);
    assertEquals(3, holder.get());
  }
}
