/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import com.wxcount.common.exception.SystemException;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DigestHelperTest {

  @Test
  void testSha256() {
    String input = "hello world";
    byte[] data = input.getBytes();
    BufferedInputStream ins = new BufferedInputStream(new ByteArrayInputStream(data));
    byte[] digest = DigestHelper.sha256(ins);
    assertNotNull(digest);
    assertEquals(32, digest.length);
  }

  @Test
  void testSha256EmptyInput() {
    BufferedInputStream ins = new BufferedInputStream(new ByteArrayInputStream(new byte[0]));
    byte[] digest = DigestHelper.sha256(ins);
    assertNotNull(digest);
    assertEquals(32, digest.length);
  }

  @Test
  void testCrc32() {
    String input = "test data";
    byte[] data = input.getBytes();
    BufferedInputStream ins = new BufferedInputStream(new ByteArrayInputStream(data));
    int[] result = DigestHelper.crc32(ins);
    assertNotNull(result);
    assertEquals(2, result.length);
    assertTrue(result[1] > 0);
  }

  @Test
  void testCrc32EmptyInput() {
    BufferedInputStream ins = new BufferedInputStream(new ByteArrayInputStream(new byte[0]));
    int[] result = DigestHelper.crc32(ins);
    assertNotNull(result);
    assertEquals(2, result.length);
    assertEquals(0, result[1]);
  }

  @Test
  void testSha256Consistency() {
    String input = "consistent input";
    byte[] data = input.getBytes();
    BufferedInputStream ins1 = new BufferedInputStream(new ByteArrayInputStream(data));
    BufferedInputStream ins2 = new BufferedInputStream(new ByteArrayInputStream(data));
    byte[] digest1 = DigestHelper.sha256(ins1);
    byte[] digest2 = DigestHelper.sha256(ins2);
    assertArrayEquals(digest1, digest2);
  }

  @Test
  void testCrc32Consistency() {
    String input = "consistent input";
    byte[] data = input.getBytes();
    BufferedInputStream ins1 = new BufferedInputStream(new ByteArrayInputStream(data));
    BufferedInputStream ins2 = new BufferedInputStream(new ByteArrayInputStream(data));
    int[] result1 = DigestHelper.crc32(ins1);
    int[] result2 = DigestHelper.crc32(ins2);
    assertEquals(result1[0], result2[0]);
  }

  @Test
  void testSha256ThrowsOnIOException() {

    InputStream failingStream =
        new InputStream() {
          @Override
          public int read() throws IOException {
            throw new IOException("Simulated IO error");
          }

          @Override
          public int read(byte[] b, int off, int len) throws IOException {
            throw new IOException("Simulated IO error on read");
          }

          @Override
          public void mark(int readlimit) {

          }

          @Override
          public void reset() throws IOException {
            throw new IOException("Simulated IO error on reset");
          }

          @Override
          public boolean markSupported() {
            return true;
          }
        };

    BufferedInputStream ins = new BufferedInputStream(failingStream);
    SystemException ex = assertThrows(SystemException.class, () -> DigestHelper.sha256(ins));
    assertEquals("Failed to calculate SHA256", ex.getMessage());
    assertNotNull(ex.getCause());
    assertTrue(ex.getCause() instanceof IOException);
  }

  @Test
  void testCrc32ThrowsOnIOException() {

    InputStream failingStream =
        new InputStream() {
          @Override
          public int read() throws IOException {
            throw new IOException("Simulated IO error");
          }

          @Override
          public int read(byte[] b, int off, int len) throws IOException {
            throw new IOException("Simulated IO error on read");
          }

          @Override
          public void mark(int readlimit) {

          }

          @Override
          public void reset() throws IOException {
            throw new IOException("Simulated IO error on reset");
          }

          @Override
          public boolean markSupported() {
            return true;
          }
        };

    BufferedInputStream ins = new BufferedInputStream(failingStream);
    SystemException ex = assertThrows(SystemException.class, () -> DigestHelper.crc32(ins));
    assertEquals("Failed to calculate CRC32", ex.getMessage());
    assertNotNull(ex.getCause());
    assertTrue(ex.getCause() instanceof IOException);
  }
}
