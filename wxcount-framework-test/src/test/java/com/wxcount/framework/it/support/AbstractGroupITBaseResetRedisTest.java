/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.it.support;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisKeyCommands;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.KeyScanOptions;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@DisplayName("AbstractGroupITBase.resetRedis - SCAN+DEL 键域清理")
class AbstractGroupITBaseResetRedisTest {

  private static final String REDIS_SLOT_PROP = "wxcount.it.group.redis-slot";

  private StringRedisTemplate template;

  private RedisKeyCommands keyCommands;

  private AbstractGroupITBase base;

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() {
    template = mock(StringRedisTemplate.class);
    RedisConnection connection = mock(RedisConnection.class);
    keyCommands = mock(RedisKeyCommands.class);
    when(connection.keyCommands()).thenReturn(keyCommands);

    base = new AbstractGroupITBase() {};
    ReflectionTestUtils.setField(base, "env", mock(Environment.class));
    ReflectionTestUtils.setField(base, "redisTemplate", providerOf(template));

    when(template.execute(any(RedisCallback.class)))
        .thenAnswer(inv -> ((RedisCallback<Object>) inv.getArgument(0)).doInRedis(connection));
  }

  @Test
  @DisplayName("无 redis slot 属性 → 零操作：redisTemplate 不被触碰")
  void resetRedis_noRedisSlot_noop() {
    when(env().getProperty(REDIS_SLOT_PROP)).thenReturn(null);

    base.resetRedis();

    verifyNoInteractions(template);
  }

  @Test
  @DisplayName("空库 → 首轮 SCAN 即空，零 DEL")
  void resetRedis_emptyDb_deletesNothing() {
    when(env().getProperty(REDIS_SLOT_PROP)).thenReturn("slot-ut");

    Cursor<byte[]> cursor = cursorOf(0);
    when(keyCommands.scan(any(KeyScanOptions.class))).thenReturn(cursor);

    base.resetRedis();

    verify(keyCommands).scan(KeyScanOptions.NONE);
    verifyNoMoreInteractions(keyCommands);
  }

  @Test
  @DisplayName("key 数不超批上限 → SCAN 迭代全部 key 后一次批量 DEL")
  void resetRedis_keysUnderLimit_singleBatchDel() {
    when(env().getProperty(REDIS_SLOT_PROP)).thenReturn("slot-ut");
    Cursor<byte[]> cursor = cursorOf(3);
    when(keyCommands.scan(any(KeyScanOptions.class))).thenReturn(cursor);

    base.resetRedis();

    @SuppressWarnings("unchecked")
    ArgumentCaptor<byte[][]> captor = ArgumentCaptor.forClass(byte[][].class);
    verify(keyCommands, times(1)).del(captor.capture());
    assertThat(captor.getAllValues()).hasSize(1);
    assertThat(captor.getAllValues().get(0).length).isEqualTo(3);
  }

  @Test
  @DisplayName("key 数超批上限（501）→ 两次 DEL（500 + 1）；全程 SCAN 不用 KEYS")
  void resetRedis_keysOverLimit_batchedDel() {
    when(env().getProperty(REDIS_SLOT_PROP)).thenReturn("slot-ut");
    Cursor<byte[]> cursor = cursorOf(501);
    when(keyCommands.scan(any(KeyScanOptions.class))).thenReturn(cursor);

    base.resetRedis();

    @SuppressWarnings("unchecked")
    ArgumentCaptor<byte[][]> captor = ArgumentCaptor.forClass(byte[][].class);
    verify(keyCommands, times(2)).del(captor.capture());
    assertThat(captor.getAllValues()).hasSize(2);
    assertThat(captor.getAllValues().get(0).length).isEqualTo(500);
    assertThat(captor.getAllValues().get(1).length).isEqualTo(1);

    verify(keyCommands, times(1)).scan(KeyScanOptions.NONE);
    verify(keyCommands, times(2)).del(captor.capture());
    verifyNoMoreInteractions(keyCommands);
  }

  private Environment env() {
    return (Environment) ReflectionTestUtils.getField(base, "env");
  }

  @SuppressWarnings("unchecked")
  private static ObjectProvider<StringRedisTemplate> providerOf(StringRedisTemplate t) {
    ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
    doAnswer(
            inv -> {
              ((Consumer<StringRedisTemplate>) inv.getArgument(0)).accept(t);
              return null;
            })
        .when(provider)
        .ifAvailable(any());
    return provider;
  }

  @SuppressWarnings("unchecked")
  private static Cursor<byte[]> cursorOf(int count) {
    Cursor<byte[]> cursor = mock(Cursor.class);
    AtomicInteger remaining = new AtomicInteger(count);
    when(cursor.hasNext()).thenAnswer(inv -> remaining.get() > 0);
    when(cursor.next())
        .thenAnswer(
            inv -> ("ut:key:" + remaining.getAndDecrement()).getBytes(StandardCharsets.UTF_8));
    return cursor;
  }
}
