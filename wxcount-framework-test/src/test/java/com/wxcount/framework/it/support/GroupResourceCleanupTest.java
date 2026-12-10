/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.it.support;

import com.wxcount.kailash.client.test.KailashSlot;
import com.wxcount.kailash.sdk.dto.SlotCredentials;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("GroupResourceCleanup - destroy slot 释放")
class GroupResourceCleanupTest {

  private static final String MOCK_URL = "jdbc:mockdrop:ut";

  private Environment env;
  private GroupResourceCleanup cleanup;

  private final List<String> registeredIds = new ArrayList<>();

  @BeforeEach
  void setUp() {
    env = mock(Environment.class);
    cleanup = new GroupResourceCleanup(env);
  }

  @AfterEach
  void tearDown() {

    registeredIds.forEach(GroupBootstrap::takeSlot);
    registeredIds.clear();
  }

  private KailashSlot registerSlot(String slotId) {
    KailashSlot slot = mock(KailashSlot.class);
    GroupBootstrap.registerSlot(slotId, slot);
    registeredIds.add(slotId);
    return slot;
  }

  @Test
  @DisplayName("无任何 slot 属性 → 全部 key 跳过，无任何 slot 交互")
  void destroy_noSlotProperties_noop() {
    cleanup.destroy();

    org.mockito.ArgumentCaptor<String> keysCaptor =
        org.mockito.ArgumentCaptor.forClass(String.class);
    verify(env, times(5)).getProperty(keysCaptor.capture());
    org.assertj.core.api.Assertions.assertThat(keysCaptor.getAllValues())
        .containsExactly(
            "wxcount.it.group.pg-slot",
            "wxcount.it.group.redis-slot",
            "wxcount.it.group.es-slot",
            "wxcount.it.group.minio-slot-test",
            "wxcount.it.group.minio-slot-other");
  }

  @Test
  @DisplayName("slotId 在 Environment 但注册表查不到 → warn 跳过不抛出，后续 key 仍正常处理")
  void destroy_unknownSlotId_skipsAndContinues() throws Exception {
    when(env.getProperty("wxcount.it.group.redis-slot")).thenReturn("slot-ut-gone");
    when(env.getProperty("wxcount.it.group.es-slot")).thenReturn("slot-ut-es");
    KailashSlot esSlot = registerSlot("slot-ut-es");

    assertThatCode(cleanup::destroy).doesNotThrowAnyException();
    verify(esSlot).close();
    assertThat(GroupBootstrap.takeSlot("slot-ut-es")).isNull();
  }

  @Test
  @DisplayName("非 PG slot（redis）→ 直接 close 释放并从注册表移除，不做 schema drop")
  void destroy_nonPgSlot_closesWithoutDrop() throws Exception {
    when(env.getProperty("wxcount.it.group.redis-slot")).thenReturn("slot-ut-redis");
    KailashSlot slot = registerSlot("slot-ut-redis");

    cleanup.destroy();

    verify(slot).close();

    verify(slot, never()).urls();

    assertThat(GroupBootstrap.takeSlot("slot-ut-redis")).isNull();
  }

  @Test
  @DisplayName("PG slot 且无 schema 属性 → schemas 空清单早退，不建 JDBC 连接，直接 close")
  void destroy_pgSlotWithoutSchemaProps_skipsDropAndCloses() throws Exception {
    when(env.getProperty("wxcount.it.group.pg-slot")).thenReturn("slot-ut-pg-empty");
    KailashSlot slot = registerSlot("slot-ut-pg-empty");

    cleanup.destroy();

    verify(slot).close();

    verify(slot, never()).urls();
  }

  @Test
  @DisplayName(
      "PG slot + schema 属性齐全但 DB 不可达 → drop 失败 log error 不抛出，try-with-resources 仍 close，后续 key 继续")
  void destroy_pgSlotDropFails_loggedButClosedAndLoopContinues() throws Exception {
    when(env.getProperty("wxcount.it.group.pg-slot")).thenReturn("slot-ut-pg-down");
    when(env.getProperty("wxcount.it.group.schema.shared")).thenReturn("shared_it_ut_x");
    when(env.getProperty("wxcount.it.group.tenants")).thenReturn("ga,gb");
    when(env.getProperty("wxcount.it.group.schema.ga")).thenReturn("tenant_ga_x");
    when(env.getProperty("wxcount.it.group.schema.gb")).thenReturn("tenant_gb_x");
    when(env.getProperty("wxcount.it.group.minio-slot-test")).thenReturn("slot-ut-minio");
    KailashSlot pgSlot = registerSlot("slot-ut-pg-down");

    when(pgSlot.urls()).thenReturn(Map.of("jdbc", "jdbc:postgresql://127.0.0.1:1/wxcount"));
    when(pgSlot.credentials()).thenReturn(new SlotCredentials("u", "p", null));
    KailashSlot minioSlot = registerSlot("slot-ut-minio");

    assertThatCode(cleanup::destroy).doesNotThrowAnyException();

    verify(pgSlot).close();

    verify(minioSlot).close();
  }

  @Test
  @DisplayName(
      "PG slot + schema 属性齐全 + DB 可达 → 逐 schema 执行 DROP SCHEMA IF EXISTS ... CASCADE 后 close 释放")
  void destroy_pgSlotReachable_dropsAllSchemasAndCloses() throws Exception {
    when(env.getProperty("wxcount.it.group.pg-slot")).thenReturn("slot-ut-pg-ok");
    when(env.getProperty("wxcount.it.group.schema.shared")).thenReturn("shared_it_ut_ok");
    when(env.getProperty("wxcount.it.group.tenants")).thenReturn("ga,gb");
    when(env.getProperty("wxcount.it.group.schema.ga")).thenReturn("tenant_ga_ok");

    KailashSlot pgSlot = registerSlot("slot-ut-pg-ok");
    when(pgSlot.urls()).thenReturn(Map.of("jdbc", MOCK_URL));
    when(pgSlot.credentials()).thenReturn(new SlotCredentials("u", "p", null));

    List<String> executed = new ArrayList<>();
    Driver driver = mockDriverRecording(executed);
    DriverManager.registerDriver(driver);
    try {
      cleanup.destroy();
    } finally {
      DriverManager.deregisterDriver(driver);
    }

    assertThat(executed)
        .containsExactly(
            "DROP SCHEMA IF EXISTS shared_it_ut_ok CASCADE",
            "DROP SCHEMA IF EXISTS tenant_ga_ok CASCADE");
    verify(pgSlot).close();
  }

  @Test
  @DisplayName("schema 名不符白名单 → 该 schema 跳过 DROP 并留痕，不拼进 DDL；slot 仍正常 close 释放")
  void destroy_pgSlotSchemaNameFailsWhitelist_skipsDrop() throws Exception {
    when(env.getProperty("wxcount.it.group.pg-slot")).thenReturn("slot-ut-pg-bad");
    when(env.getProperty("wxcount.it.group.schema.shared")).thenReturn("bad;schema");
    KailashSlot pgSlot = registerSlot("slot-ut-pg-bad");
    when(pgSlot.urls()).thenReturn(Map.of("jdbc", MOCK_URL));
    when(pgSlot.credentials()).thenReturn(new SlotCredentials("u", "p", null));

    List<String> executed = new ArrayList<>();
    Driver driver = mockDriverRecording(executed);
    DriverManager.registerDriver(driver);
    try {
      cleanup.destroy();
    } finally {
      DriverManager.deregisterDriver(driver);
    }

    assertThat(executed).isEmpty();
    verify(pgSlot).close();
  }

  private Driver mockDriverRecording(List<String> executed) throws Exception {
    Statement stmt = mock(Statement.class);
    when(stmt.execute(anyString()))
        .thenAnswer(
            invocation -> {
              executed.add(invocation.getArgument(0, String.class));
              return true;
            });
    Connection conn = mock(Connection.class);
    when(conn.createStatement()).thenReturn(stmt);
    Driver driver = mock(Driver.class);
    when(driver.acceptsURL(MOCK_URL)).thenReturn(true);
    when(driver.connect(eq(MOCK_URL), any())).thenReturn(conn);
    when(driver.jdbcCompliant()).thenReturn(false);
    return driver;
  }

  @Test
  @DisplayName("slot close() throws -> logged, not propagated, loop continues with remaining keys")
  void destroy_slotCloseFails_loggedButLoopContinues() throws Exception {
    when(env.getProperty("wxcount.it.group.redis-slot")).thenReturn("slot-ut-close-boom");
    when(env.getProperty("wxcount.it.group.es-slot")).thenReturn("slot-ut-es-after");
    KailashSlot boomSlot = registerSlot("slot-ut-close-boom");
    org.mockito.Mockito.doThrow(new RuntimeException("slot server unreachable"))
        .when(boomSlot)
        .close();
    KailashSlot esSlot = registerSlot("slot-ut-es-after");

    assertThatCode(cleanup::destroy).doesNotThrowAnyException();

    verify(esSlot).close();
  }

  @Test
  @DisplayName(
      "drop fails AND close() fails -> close exception suppressed, primary caught, loop continues")
  void destroy_dropAndCloseBothFail_suppressedAndContinues() throws Exception {
    when(env.getProperty("wxcount.it.group.pg-slot")).thenReturn("slot-ut-pg-double-fail");
    when(env.getProperty("wxcount.it.group.schema.shared")).thenReturn("shared_it_ut_df");
    when(env.getProperty("wxcount.it.group.minio-slot-test")).thenReturn("slot-ut-minio-after");
    KailashSlot pgSlot = registerSlot("slot-ut-pg-double-fail");

    when(pgSlot.urls()).thenReturn(Map.of("jdbc", "jdbc:postgresql://127.0.0.1:1/wxcount"));
    when(pgSlot.credentials()).thenReturn(new SlotCredentials("u", "p", null));
    org.mockito.Mockito.doThrow(new RuntimeException("return failed too")).when(pgSlot).close();
    KailashSlot minioSlot = registerSlot("slot-ut-minio-after");

    assertThatCode(cleanup::destroy).doesNotThrowAnyException();
    verify(minioSlot).close();
  }
}
