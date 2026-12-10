/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.it;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItInfraImagesMysqlTest {

  @Test
  @DisplayName(
      "env MYSQL_IMAGE not set -> fail-fast throws IllegalStateException (includes the variable name and injection guidance)")
  void mysql_envMissing_failFast() {
    IllegalStateException ex =
        assertThrows(IllegalStateException.class, () -> ItInfraImages.mysql());

    assertNotNull(ex.getMessage());
    assertTrue(ex.getMessage().contains("MYSQL_IMAGE"), "actual=" + ex.getMessage());
  }

  @Test
  @DisplayName(
      "env MYSQL_9_IMAGE not set -> fail-fast throws IllegalStateException (includes the variable name and injection guidance)")
  void mysql9_envMissing_failFast() {
    IllegalStateException ex =
        assertThrows(IllegalStateException.class, () -> ItInfraImages.mysql9());

    assertNotNull(ex.getMessage());
    assertTrue(ex.getMessage().contains("MYSQL_9_IMAGE"), "actual=" + ex.getMessage());
  }
}
