/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CommonModuleTest {

  @Test
  void packagePathShouldExist() {

    assertNotNull(CommonModuleTest.class.getPackage());
    assertEquals("com.wxcount.common", CommonModuleTest.class.getPackageName());
  }

  @Test
  void errorCodeClassShouldBeLoadable() {

    assertDoesNotThrow(
        () -> {
          Class<?> clazz = Class.forName("com.wxcount.common.error.ErrorCode");
          assertNotNull(clazz);
        });
  }
}
