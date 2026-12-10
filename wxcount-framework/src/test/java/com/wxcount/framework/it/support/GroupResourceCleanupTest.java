/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.it.support;

import com.wxcount.kailash.client.test.KailashSlot;
import com.wxcount.kailash.sdk.dto.SlotCredentials;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("GroupResourceCleanup - destroy slot 归还")
class GroupResourceCleanupTest {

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

    verify(env, times(5)).getProperty(anyString());
  }

  @Test
  @DisplayName("slotId 在 Environment 但注册表查不到 → warn 跳过不抛出，后续 key 仍正常处理")
  void destroy_unknownSlotId_skipsAndContinues() throws Exception {
    when(env.getProperty("tangka.it.group.redis-slot")).thenReturn("slot-ut-gone");
    when(env.getProperty("tangka.it.group.es-slot")).thenReturn("slot-ut-es");
    KailashSlot esSlot = registerSlot("slot-ut-es");

    assertThatCode(cleanup::destroy).doesNotThrowAnyException();
    verify(esSlot).close();
    assertThat(GroupBootstrap.takeSlot("slot-ut-es")).isNull();
  }

  @Test
  @DisplayName("非 PG slot（redis）→ 直接 close 归还并从注册表移除，不做 schema drop")
  void destroy_nonPgSlot_closesWithoutDrop() throws Exception {
    when(env.getProperty("tangka.it.group.redis-slot")).thenReturn("slot-ut-redis");
    KailashSlot slot = registerSlot("slot-ut-redis");

    cleanup.destroy();

    verify(slot).close();

    verify(slot, never()).endpoint();

    assertThat(GroupBootstrap.takeSlot("slot-ut-redis")).isNull();
  }

  @Test
  @DisplayName("PG slot 且无 schema 属性 → schemas 空清单早退，不建 JDBC 连接，直接 close")
  void destroy_pgSlotWithoutSchemaProps_skipsDropAndCloses() throws Exception {
    when(env.getProperty("tangka.it.group.pg-slot")).thenReturn("slot-ut-pg-empty");
    KailashSlot slot = registerSlot("slot-ut-pg-empty");

    cleanup.destroy();

    verify(slot).close();

    verify(slot, never()).endpoint();
  }

  @Test
  @DisplayName(
      "PG slot + schema 属性齐全但 DB 不可达 → drop 失败 log error 不抛出，try-with-resources 仍 close，后续 key 继续")
  void destroy_pgSlotDropFails_loggedButClosedAndLoopContinues() throws Exception {
    when(env.getProperty("tangka.it.group.pg-slot")).thenReturn("slot-ut-pg-down");
    when(env.getProperty("tangka.it.group.schema.shared")).thenReturn("shared_it_ut_x");
    when(env.getProperty("tangka.it.group.tenants")).thenReturn("ga,gb");
    when(env.getProperty("tangka.it.group.schema.ga")).thenReturn("tenant_ga_x");
    when(env.getProperty("tangka.it.group.schema.gb")).thenReturn("tenant_gb_x");
    when(env.getProperty("tangka.it.group.minio-slot-test")).thenReturn("slot-ut-minio");
    KailashSlot pgSlot = registerSlot("slot-ut-pg-down");

    when(pgSlot.endpoint()).thenReturn("jdbc:postgresql://127.0.0.1:1/wxcount");
    when(pgSlot.credentials()).thenReturn(new SlotCredentials("u", "p", null));
    KailashSlot minioSlot = registerSlot("slot-ut-minio");

    assertThatCode(cleanup::destroy).doesNotThrowAnyException();

    verify(pgSlot).close();

    verify(minioSlot).close();
  }
}
