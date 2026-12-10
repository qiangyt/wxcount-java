package com.wxcount.common.it;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItInfraImagesMysqlTest {

  @Test
  @DisplayName("env MYSQL_IMAGE 未设 → fail-fast 抛 IllegalStateException（含变量名与注入指引）")
  void mysql_envMissing_failFast() {
    IllegalStateException ex =
        assertThrows(IllegalStateException.class, () -> ItInfraImages.mysql());

    assertNotNull(ex.getMessage());
    assertTrue(ex.getMessage().contains("MYSQL_IMAGE"), "actual=" + ex.getMessage());
  }
}
