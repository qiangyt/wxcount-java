/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import io.grpc.ManagedChannel;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HatchetTenantChannelFactoryTest {

  private static final String TENANT_A = "tenant-a";
  private static final String TENANT_B = "tenant-b";
  private static final String TOKEN_A = "token-for-tenant-a";
  private static final String TOKEN_B = "token-for-tenant-b";

  private HatchetTenantChannelFactory factory;
  private ConcurrentHashMap<String, ManagedChannel> createdChannels;

  @BeforeEach
  void setUp() {

    createdChannels = new ConcurrentHashMap<>();
    factory = new HatchetTenantChannelFactory(createdChannels::put);
  }

  @AfterEach
  void tearDown() {

    if (factory != null) {
      factory.close();
    }
  }

  @Test
  void getChannel_whenFirstTime_shouldCreateNewChannel() {

    ManagedChannel channel = factory.getChannel(TENANT_A, TOKEN_A);

    assertThat(channel).isNotNull();
    assertThat(createdChannels).containsKey(TENANT_A);
    assertThat(createdChannels.get(TENANT_A)).isSameAs(channel);
  }

  @Test
  void getChannel_whenCalledTwice_shouldReturnSameInstance() {

    ManagedChannel first = factory.getChannel(TENANT_A, TOKEN_A);
    ManagedChannel second = factory.getChannel(TENANT_A, TOKEN_A);

    assertThat(first)
        .isSameAs(second);

    assertThat(createdChannels).hasSize(1);
  }

  @Test
  void getChannel_differentTenants_shouldReturnDifferentChannels() {

    ManagedChannel channelA = factory.getChannel(TENANT_A, TOKEN_A);
    ManagedChannel channelB = factory.getChannel(TENANT_B, TOKEN_B);

    assertThat(channelA).isNotSameAs(channelB);
    assertThat(createdChannels).hasSize(2);
  }

  @Test
  void getChannel_whenTokenNull_shouldFailFast() {

    assertThatThrownBy(() -> factory.getChannel(TENANT_A, null))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("token");
  }

  @Test
  void getChannel_whenTokenBlank_shouldFailFast() {

    assertThatThrownBy(() -> factory.getChannel(TENANT_A, ""))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("token");
  }

  @Test
  void getChannel_whenTenantCodeNull_shouldFailFast() {

    assertThatThrownBy(() -> factory.getChannel(null, TOKEN_A))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("tenantCode");
  }

  @Test
  void getChannel_whenTenantCodeBlank_shouldFailFast() {

    assertThatThrownBy(() -> factory.getChannel("", TOKEN_A))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("tenantCode");
  }

  @Test
  void evict_whenEvicted_shouldRecreateOnNextGet() {

    ManagedChannel original = factory.getChannel(TENANT_A, TOKEN_A);
    assertThat(original).isNotNull();

    factory.evict(TENANT_A);

    ManagedChannel recreated = factory.getChannel(TENANT_A, TOKEN_A);
    assertThat(recreated).isNotNull();
    assertThat(recreated)
        .isNotSameAs(original);
  }

  @Test
  void evict_whenTenantNotExists_shouldDoNothing() {

    factory.evict("non-existent-tenant");
    assertThat(createdChannels).isEmpty();
  }

  @Test
  void close_shouldShutdownAllChannels() {

    ManagedChannel channelA = factory.getChannel(TENANT_A, TOKEN_A);
    ManagedChannel channelB = factory.getChannel(TENANT_B, TOKEN_B);

    factory.close();

    assertThat(channelA.isShutdown()).isTrue();
    assertThat(channelB.isShutdown()).isTrue();
  }

  @Test
  void close_afterClose_cacheShouldBeEmpty() {

    factory.getChannel(TENANT_A, TOKEN_A);

    factory.close();

    ManagedChannel newChannel = factory.getChannel(TENANT_A, TOKEN_A);
    assertThat(newChannel).isNotNull();
  }

  @Test
  void getChannel_concurrentAccess_shouldReturnSameInstance() throws InterruptedException {

    int threadCount = 10;
    Thread[] threads = new Thread[threadCount];
    ManagedChannel[] results = new ManagedChannel[threadCount];

    for (int i = 0; i < threadCount; i++) {
      final int index = i;
      threads[i] = new Thread(() -> results[index] = factory.getChannel(TENANT_A, TOKEN_A));
      threads[i].start();
    }
    for (Thread t : threads) {
      t.join();
    }

    for (int i = 1; i < threadCount; i++) {
      assertThat(results[i]).isSameAs(results[0]);
    }

    assertThat(createdChannels).hasSize(1);
  }
}
