/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClassHelperTest {

  @Test
  void testParseTitleSimpleClass() {
    String title = ClassHelper.parseTitle(String.class);
    assertEquals("String", title);
  }

  @Test
  void testParseTitleNestedClass() {
    String title = ClassHelper.parseTitle(java.util.Map.Entry.class);
    assertEquals("Entry", title);
  }

  @Test
  void testParseTitleAnonymousClass() {

    Runnable r =
        new Runnable() {
          @Override
          public void run() {}
        };
    String title = ClassHelper.parseTitle(r.getClass());

    assertEquals("", title);
  }

  @Test
  void testExtractPackageNameWithPackage() {
    String packageName = ClassHelper.extractPackageName("com.wxcount.common.misc.DigestHelper");
    assertEquals("com.wxcount.common.misc", packageName);
  }

  @Test
  void testExtractPackageNameNoPackage() {
    String packageName = ClassHelper.extractPackageName("SimpleClass");
    assertEquals("", packageName);
  }

  @Test
  void testExtractPackageNameTopLevel() {
    String packageName = ClassHelper.extractPackageName("java.lang.String");
    assertEquals("java.lang", packageName);
  }

  @Test
  void testExtractPackageNameSingleSegment() {
    String packageName = ClassHelper.extractPackageName("com.ClassName");
    assertEquals("com", packageName);
  }
}
