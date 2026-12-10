/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.it.support;

import com.wxcount.kailash.client.test.KailashSlot;
import com.wxcount.kailash.client.test.KailashSlotExtension;
import com.wxcount.kailash.plugin.redis.RedisConnection;
import com.wxcount.kailash.sdk.dto.SlotCredentials;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("GroupBootstrap.registerProperties - 动态属性注册契约")
class GroupBootstrapRegisterPropertiesTest {

  private static final String SHARED_SCHEMA = "shared_it_ut_1";

  private DynamicPropertyRegistry registry;

  private Map<String, Object> props;

  @BeforeEach
  void setUp() {
    registry = mock(DynamicPropertyRegistry.class);
    props = new LinkedHashMap<>();
    doAnswer(
            inv -> {
              Supplier<?> supplier = inv.getArgument(1);
              props.put(inv.getArgument(0, String.class), supplier.get());
              return null;
            })
        .when(registry)
        .add(anyString(), any());
  }

  @Test
  @DisplayName("redis slot 齐全 → 广播前缀 = slot channelPrefix，ACL 凭证 username/password/dbIndex 全注册")
  void redisSlotFull_registersAclWiringAndSlotPrefix() {
    register(redisSlot("kg_1a2b3c4d", new SlotCredentials("slot-abc", "slot-pass", null), "5"));

    assertThat(props)
        .containsEntry("wxcount.broadcast.global-channel-prefix", "kg_1a2b3c4d")
        .containsEntry("wxcount.it.group.redis-slot", "redis-ut")
        .containsEntry("spring.data.redis.host", "10.255.0.1")
        .containsEntry("spring.data.redis.port", "16379")
        .containsEntry("spring.data.redis.username", "slot-abc")
        .containsEntry("spring.data.redis.password", "slot-pass")
        .containsEntry("spring.data.redis.database", 5);
  }

  @Test
  @DisplayName("老栈 slot（无 channelPrefix、无凭证）→ 广播前缀回落 sharedSchema，零凭证注入，dbIndex 照常")
  void legacySlot_fallsBackToSharedSchema_noCredentialInjection() {
    register(redisSlot(null, null, "3"));

    assertThat(props)
        .containsEntry("wxcount.broadcast.global-channel-prefix", SHARED_SCHEMA)
        .containsEntry("spring.data.redis.database", 3)
        .doesNotContainKey("spring.data.redis.username")
        .doesNotContainKey("spring.data.redis.password");
  }

  @Test
  @DisplayName("无 redis slot → 广播前缀回落 sharedSchema，零 redis 装配属性")
  void noRedisSlot_registersNoRedisWiring() {
    register(null);

    assertThat(props)
        .containsEntry("wxcount.broadcast.global-channel-prefix", SHARED_SCHEMA)
        .doesNotContainKey("wxcount.it.group.redis-slot")
        .doesNotContainKey("spring.data.redis.host")
        .doesNotContainKey("spring.data.redis.username")
        .doesNotContainKey("spring.data.redis.password");
  }

  @Test
  @DisplayName("PG 数据源 + schema 名 + cleanup 元数据 + default-tenant 注册契约")
  void pgAndTenantProperties_registered() {
    register(redisSlot("kg_1a2b3c4d", new SlotCredentials("u", "p", null), "5"));

    assertThat(props)
        .containsEntry("wxcount.datasource.shared.url", "jdbc:postgresql://10.255.0.1:15432/kg")
        .containsEntry("wxcount.datasource.shared.username", "pg-user")
        .containsEntry("wxcount.datasource.shared.password", "pg-pass")
        .containsEntry("wxcount.datasource.shared.schema", SHARED_SCHEMA)
        .containsEntry("wxcount.it.group.pg-slot", "pg-ut")
        .containsEntry("wxcount.it.group.schema.shared", SHARED_SCHEMA)
        .containsEntry("wxcount.it.group.schema.ta", "tenant_ta_1")
        .containsEntry("wxcount.it.group.schema.tb", "tenant_tb_1")
        .containsEntry("wxcount.it.group.tenants", "ta,tb")
        .containsEntry("wxcount.it.group.default-tenant", "ta")
        .containsEntry("wxcount.infra.minio.tenant-bucket-prefix", "tenant-");
  }

  private void register(KailashSlotExtension redisSlot) {
    Map<String, String> tenants = new LinkedHashMap<>();
    tenants.put("ta", "tenant_ta_1");
    tenants.put("tb", "tenant_tb_1");
    GroupBootstrap.registerProperties(
        registry,
        new GroupSpec("ut", List.of("ta", "tb"), true, null),
        pgSlot(),
        redisSlot,
        "pg-ut",
        redisSlot == null ? null : "redis-ut",
        SHARED_SCHEMA,
        tenants,
        "tenant-");
  }

  private KailashSlotExtension pgSlot() {
    KailashSlotExtension pg = mock(KailashSlotExtension.class);
    when(pg.urls()).thenReturn(Map.of("jdbc", "jdbc:postgresql://10.255.0.1:15432/kg"));
    when(pg.credentials()).thenReturn(new SlotCredentials("pg-user", "pg-pass", null));
    return pg;
  }

  private KailashSlotExtension redisSlot(
      String channelPrefix, SlotCredentials credentials, String resourceName) {
    KailashSlotExtension ext = mock(KailashSlotExtension.class);
    KailashSlot slot = mock(KailashSlot.class);
    RedisConnection connection = mock(RedisConnection.class);
    when(connection.channelPrefix()).thenReturn(channelPrefix);
    when(connection.host()).thenReturn("10.255.0.1");
    when(connection.port()).thenReturn(16379);
    when(ext.connection()).thenReturn(connection);
    when(ext.slot()).thenReturn(slot);
    when(slot.resourceName()).thenReturn(resourceName);
    when(ext.credentials()).thenReturn(credentials);
    return ext;
  }
}
