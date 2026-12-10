/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CodecTest {

  @Test
  void testEncodeHex() {
    byte[] bytes = "hello".getBytes();
    String hex = Codec.encodeHex(bytes);
    assertNotNull(hex);
    assertEquals("68656c6c6f", hex);
  }

  @Test
  void testDecodeHex() {
    byte[] bytes = Codec.decodeHex("68656c6c6f");
    assertNotNull(bytes);
    assertEquals("hello", new String(bytes));
  }

  @Test
  void testBytesToBase64() {
    byte[] bytes = "hello".getBytes();
    String base64 = Codec.bytesToBase64(bytes);
    assertNotNull(base64);
  }

  @Test
  void testBase64ToBytes() {
    byte[] original = "hello".getBytes();
    String base64 = Codec.bytesToBase64(original);
    byte[] decoded = Codec.base64ToBytes(base64);
    assertArrayEquals(original, decoded);
  }

  @Test
  void testIsValidBase64Url() {
    assertTrue(Codec.isValidBase64Url("abc-def_123"));
    assertFalse(Codec.isValidBase64Url("abc+def"));
    assertFalse(Codec.isValidBase64Url(null));
  }
}
