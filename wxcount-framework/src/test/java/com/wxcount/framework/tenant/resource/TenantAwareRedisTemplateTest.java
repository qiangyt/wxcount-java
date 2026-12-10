/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.tenant.resource;

import com.wxcount.framework.tenant.TenantContext;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("TenantAwareRedisTemplate - 未覆盖 ops 方法")
class TenantAwareRedisTemplateTest {

  private TenantContext tenantContext;
  private StringRedisTemplate delegate;
  private ValueOperations<String, String> valueOps;
  private HashOperations<String, Object, Object> hashOps;
  private ListOperations<String, String> listOps;
  private TenantAwareRedisTemplate tpl;

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() {
    tenantContext = mock(TenantContext.class);
    when(tenantContext.getCurrentTenantCode()).thenReturn("guolian");

    delegate = mock(StringRedisTemplate.class);
    valueOps = mock(ValueOperations.class);
    hashOps = mock(HashOperations.class);
    listOps = mock(ListOperations.class);
    when(delegate.opsForValue()).thenReturn(valueOps);
    when(delegate.opsForHash()).thenReturn(hashOps);
    when(delegate.opsForList()).thenReturn(listOps);

    tpl = new TenantAwareRedisTemplate(delegate, tenantContext);
  }

  @Test
  @DisplayName("unwrap 暴露底层 StringRedisTemplate")
  void unwrap_returnsDelegate() {
    assertThat(tpl.unwrap()).isSameAs(delegate);
  }

  @Test
  @DisplayName("get 用前缀 key 查询并透传返回值")
  void get_prefixedKey() {
    when(valueOps.get("t:guolian:user:42")).thenReturn("alice");

    String v = tpl.get("user:42");

    verify(valueOps).get("t:guolian:user:42");
    assertThat(v).isEqualTo("alice");
  }

  @Test
  @DisplayName("delete(单 key) 用前缀 key 删除并透传结果")
  void delete_singleKey() {
    when(delegate.delete("t:guolian:k1")).thenReturn(true);

    Boolean deleted = tpl.delete("k1");

    verify(delegate).delete("t:guolian:k1");
    assertThat(deleted).isTrue();
  }

  @Test
  @DisplayName("expire 用前缀 key 设置 TTL 并透传结果")
  void expire_prefixedKey() {
    Duration ttl = Duration.ofSeconds(30);
    when(delegate.expire("t:guolian:k1", ttl)).thenReturn(true);

    Boolean ok = tpl.expire("k1", ttl);

    verify(delegate).expire("t:guolian:k1", ttl);
    assertThat(ok).isTrue();
  }

  @Test
  @DisplayName("hasKey 用前缀 key 判存在并透传结果")
  void hasKey_prefixedKey() {
    when(delegate.hasKey("t:guolian:k1")).thenReturn(true);

    Boolean exists = tpl.hasKey("k1");

    verify(delegate).hasKey("t:guolian:k1");
    assertThat(exists).isTrue();
  }

  @Test
  @DisplayName("getExpire 用前缀 key 查 TTL（秒）并透传结果")
  void getExpire_prefixedKey() {
    when(delegate.getExpire("t:guolian:k1", TimeUnit.SECONDS)).thenReturn(30L);

    Long seconds = tpl.getExpire("k1");

    verify(delegate).getExpire("t:guolian:k1", TimeUnit.SECONDS);
    assertThat(seconds).isEqualTo(30L);
  }

  @Test
  @DisplayName("hSet 用前缀 key 写 hash 字段")
  void hSet_prefixedKey() {
    tpl.hSet("hash1", "field1", "v1");

    verify(hashOps).put("t:guolian:hash1", "field1", "v1");
  }

  @Test
  @DisplayName("hGet 用前缀 key 读 hash 字段并透传返回值")
  void hGet_prefixedKey() {
    when(hashOps.get("t:guolian:hash1", "field1")).thenReturn("v1");

    Object v = tpl.hGet("hash1", "field1");

    verify(hashOps).get("t:guolian:hash1", "field1");
    assertThat(v).isEqualTo("v1");
  }

  @Test
  @DisplayName("hGetAll 用前缀 key 读整个 hash 并透传返回值")
  void hGetAll_prefixedKey() {
    Map<Object, Object> entries = Map.of("f1", "v1", "f2", "v2");
    when(hashOps.entries("t:guolian:hash1")).thenReturn(entries);

    Map<Object, Object> result = tpl.hGetAll("hash1");

    verify(hashOps).entries("t:guolian:hash1");
    assertThat(result).isEqualTo(entries);
  }

  @Test
  @DisplayName("hDelete 用前缀 key 删 hash 字段并透传删除数")
  void hDelete_prefixedKey() {
    when(hashOps.delete("t:guolian:hash1", "f1", "f2")).thenReturn(2L);

    Long n = tpl.hDelete("hash1", "f1", "f2");

    verify(hashOps).delete("t:guolian:hash1", "f1", "f2");
    assertThat(n).isEqualTo(2L);
  }

  @Test
  @DisplayName("lPush 用前缀 key 右推 list 并透传长度")
  void lPush_prefixedKey() {
    when(listOps.rightPush("t:guolian:list1", "item")).thenReturn(1L);

    Long len = tpl.lPush("list1", "item");

    verify(listOps).rightPush("t:guolian:list1", "item");
    assertThat(len).isEqualTo(1L);
  }

  @Test
  @DisplayName("lRange 用前缀 key 读 list 区间并透传返回值")
  void lRange_prefixedKey() {
    when(listOps.range("t:guolian:list1", 0, -1)).thenReturn(List.of("a", "b"));

    List<String> result = tpl.lRange("list1", 0, -1);

    verify(listOps).range("t:guolian:list1", 0, -1);
    assertThat(result).containsExactly("a", "b");
  }
}
