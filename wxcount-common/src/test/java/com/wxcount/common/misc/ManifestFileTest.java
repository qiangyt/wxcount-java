/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.misc;

import com.wxcount.common.exception.SystemException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ManifestFileTest {

  @Test
  void testParseClassPathReturnsMap() {
    Map<String, String> result = ManifestFile.parseClassPath();
    assertNotNull(result);
  }

  @Test
  void testParseClassPathIsSorted() {
    Map<String, String> result = ManifestFile.parseClassPath();
    if (!result.isEmpty()) {

      String[] keys = result.keySet().toArray(new String[0]);
      for (int i = 1; i < keys.length; i++) {
        assertTrue(keys[i - 1].compareTo(keys[i]) < 0);
      }
    }
  }

  @Test
  void testClassPathJarNamePattern() {
    java.util.regex.Matcher matcher =
        ManifestFile.CLASSPATH_JAR_NAME_PATTERN.matcher("spring-core-5.3.0.jar");
    assertTrue(matcher.find());
    assertEquals("spring-core", matcher.group(1));
    assertEquals("5.3.0", matcher.group(2));
  }

  @Test
  void testClassPathJarNamePatternWithHyphen() {
    java.util.regex.Matcher matcher =
        ManifestFile.CLASSPATH_JAR_NAME_PATTERN.matcher("commons-lang3-3.12.0.jar");
    assertTrue(matcher.find());
    assertEquals("commons-lang3", matcher.group(1));
    assertEquals("3.12.0", matcher.group(2));
  }

  @Test
  void testClassPathJarNamePatternNoVersion() {
    java.util.regex.Matcher matcher =
        ManifestFile.CLASSPATH_JAR_NAME_PATTERN.matcher("library.jar");
    assertFalse(matcher.find());
  }

  @Test
  void testClassPathJarNamePatternMultipleDotsInVersion() {
    java.util.regex.Matcher matcher =
        ManifestFile.CLASSPATH_JAR_NAME_PATTERN.matcher("jackson-databind-2.14.1.jar");
    assertTrue(matcher.find());
    assertEquals("jackson-databind", matcher.group(1));
    assertEquals("2.14.1", matcher.group(2));
  }

  @Test
  void testParseClassPathThrowsOnIOException() throws Exception {

    ClassLoader failingClassLoader =
        new ClassLoader() {
          @Override
          public InputStream getResourceAsStream(String name) {
            if ("META-INF/MANIFEST.MF".equals(name)) {
              return new InputStream() {
                @Override
                public int read() throws IOException {
                  throw new IOException("Simulated IO error reading manifest");
                }

                @Override
                public int read(byte[] b, int off, int len) throws IOException {
                  throw new IOException("Simulated IO error reading manifest");
                }

                @Override
                public void close() throws IOException {

                }
              };
            }
            return null;
          }
        };

    ClassLoader original = Thread.currentThread().getContextClassLoader();
    try {
      Thread.currentThread().setContextClassLoader(failingClassLoader);
      SystemException ex = assertThrows(SystemException.class, () -> ManifestFile.parseClassPath());
      assertEquals("Failed to parse manifest", ex.getMessage());
      assertNotNull(ex.getCause());
      assertTrue(ex.getCause() instanceof IOException);
    } finally {
      Thread.currentThread().setContextClassLoader(original);
    }
  }
}
