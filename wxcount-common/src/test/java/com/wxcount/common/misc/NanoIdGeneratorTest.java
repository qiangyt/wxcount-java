/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NanoIdGeneratorTest {

  @Test
  void next_returns21CharUrlSafeString() {
    String id = NanoIdGenerator.next();
    assertNotNull(id);
    assertEquals(21, id.length());
    assertTrue(id.matches("[A-Za-z0-9_-]{21}"), "alphabet must be URL-safe: " + id);
  }

  @Test
  void next_isUniqueAcrossLargeBatch() {
    Set<String> seen = new HashSet<>();
    for (int i = 0; i < 10_000; i++) {
      assertTrue(seen.add(NanoIdGenerator.next()), "collision at iteration " + i);
    }
  }

  @Test
  void next_withPrefix_prependsPrefix() {
    String id = NanoIdGenerator.next("slot-");
    assertTrue(id.startsWith("slot-"));
    assertEquals(21 + "slot-".length(), id.length());
  }

  @Test
  void next_withPrefix_rejectsNullPrefix() {
    assertThrows(NullPointerException.class, () -> NanoIdGenerator.next(null));
  }
}
