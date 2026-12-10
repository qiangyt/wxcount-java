/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import com.wxcount.common.exception.SystemException;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IoHelperTest {

  @Test
  void testGetFileExtensionWithDot() {
    assertEquals("txt", IoHelper.getFileExtension("test.txt"));
  }

  @Test
  void testGetFileExtensionNoDot() {
    assertEquals("", IoHelper.getFileExtension("testfile"));
  }

  @Test
  void testGetFileExtensionMultipleDots() {
    assertEquals("gz", IoHelper.getFileExtension("archive.tar.gz"));
  }

  @Test
  void testGetFileExtensionHiddenFile() {

    String result = IoHelper.getFileExtension(".hiddenfile");
    assertEquals("hiddenfile", result);
  }

  @Test
  void testGetFileExtensionEndsWithDot() {
    assertEquals("", IoHelper.getFileExtension("test."));
  }

  @Test
  void testGetFileExtensionFromFileObject() throws IOException {
    File tempFile = File.createTempFile("test", ".tmp");
    try {
      String ext = IoHelper.getFileExtension(tempFile);
      assertEquals("tmp", ext);
    } finally {
      tempFile.delete();
    }
  }

  @Test
  void testReadFully() {
    String input = "hello world";
    byte[] data = input.getBytes();
    byte[] result = IoHelper.readFully(new ByteArrayInputStream(data));
    assertNotNull(result);
    assertArrayEquals(data, result);
  }

  @Test
  void testReadFullyEmptyInput() {
    byte[] result = IoHelper.readFully(new ByteArrayInputStream(new byte[0]));
    assertNotNull(result);
    assertEquals(0, result.length);
  }

  @Test
  void testReadFullyLargeData() {
    byte[] largeData = new byte[1024 * 1024];
    for (int i = 0; i < largeData.length; i++) {
      largeData[i] = (byte) (i % 256);
    }
    byte[] result = IoHelper.readFully(new ByteArrayInputStream(largeData));
    assertNotNull(result);
    assertEquals(largeData.length, result.length);
  }

  @Test
  void testReadFullyThrowsOnIOException() {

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
        };

    SystemException ex =
        assertThrows(SystemException.class, () -> IoHelper.readFully(failingStream));
    assertEquals("Failed to read input stream", ex.getMessage());
    assertNotNull(ex.getCause());
    assertTrue(ex.getCause() instanceof IOException);
  }
}
