/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UuidHelperTest {

  @Test
  void testShortUuid() {
    String uuid = UuidHelper.shortUuid();
    assertNotNull(uuid);
    assertEquals(22, uuid.length());
  }

  @Test
  void testCompress() {
    UUID original = UUID.randomUUID();
    String compressed = UuidHelper.compress(original);
    assertNotNull(compressed);
    assertEquals(22, compressed.length());
  }

  @Test
  void testUncompress() {
    UUID original = UUID.randomUUID();
    String compressed = UuidHelper.compress(original);
    UUID uncompressed = UuidHelper.uncompress(compressed);
    assertEquals(original, uncompressed);
  }

  @Test
  void testUncompressInvalid() {
    assertThrows(
        com.wxcount.common.exception.SystemException.class,
        () -> {
          UuidHelper.uncompress("short");
        });
  }

  @Test
  void testCompressNull() {
    assertNull(UuidHelper.compress(null));
  }

  @Test
  void testUncompressNull() {
    assertNull(UuidHelper.uncompress(null));
  }
}
