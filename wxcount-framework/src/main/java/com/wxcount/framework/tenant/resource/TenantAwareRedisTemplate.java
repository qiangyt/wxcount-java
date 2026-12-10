/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.resource;

import com.wxcount.framework.tenant.TenantContext;
import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component

@ConditionalOnClass(StringRedisTemplate.class)
@ConditionalOnProperty(
    prefix = "wxcount.tenant.routing",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
@SuppressWarnings("PMD.TooManyMethods")
public class TenantAwareRedisTemplate {

  private static final String KEY_PREFIX_FORMAT = "t:%s:";

  private final StringRedisTemplate delegate;
  private final TenantContext tenantContext;

  public TenantAwareRedisTemplate(StringRedisTemplate delegate, TenantContext tenantContext) {
    this.delegate = delegate;
    this.tenantContext = tenantContext;
  }

  public StringRedisTemplate unwrap() {
    return delegate;
  }

  public void set(String key, String value) {
    delegate.opsForValue().set(prefixed(key), value);
  }

  public void set(String key, String value, Duration ttl) {
    delegate.opsForValue().set(prefixed(key), value, ttl);
  }

  public String get(String key) {
    return delegate.opsForValue().get(prefixed(key));
  }

  public Boolean delete(String key) {
    return delegate.delete(prefixed(key));
  }

  public Long delete(Collection<String> keys) {
    return delegate.delete(keys.stream().map(this::prefixed).toList());
  }

  public Boolean expire(String key, Duration ttl) {
    return delegate.expire(prefixed(key), ttl);
  }

  public Boolean hasKey(String key) {
    return delegate.hasKey(prefixed(key));
  }

  public Long getExpire(String key) {
    return delegate.getExpire(prefixed(key), TimeUnit.SECONDS);
  }

  public void hSet(String key, String hashKey, String value) {
    delegate.opsForHash().put(prefixed(key), hashKey, value);
  }

  public Object hGet(String key, String hashKey) {
    return delegate.opsForHash().get(prefixed(key), hashKey);
  }

  public Map<Object, Object> hGetAll(String key) {
    return delegate.opsForHash().entries(prefixed(key));
  }

  public Long hDelete(String key, Object... hashKeys) {
    return delegate.opsForHash().delete(prefixed(key), hashKeys);
  }

  public Long lPush(String key, String value) {
    return delegate.opsForList().rightPush(prefixed(key), value);
  }

  public List<String> lRange(String key, long start, long end) {
    return delegate.opsForList().range(prefixed(key), start, end);
  }

  @SuppressWarnings("PMD.UseConcurrentHashMap")
  public void multiSet(Map<String, String> map) {
    Map<String, String> prefixedMap = new HashMap<>(map.size());
    for (Map.Entry<String, String> e : map.entrySet()) {
      prefixedMap.put(prefixed(e.getKey()), e.getValue());
    }
    delegate.opsForValue().multiSet(prefixedMap);
  }

  public String prefixed(String logicalKey) {
    return String.format(KEY_PREFIX_FORMAT, tenantContext.getCurrentTenantCode()) + logicalKey;
  }
}
