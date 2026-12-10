/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.it.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

@Import(GroupResourceCleanup.class)

@SuppressWarnings("PMD.AbstractClassWithoutAbstractMethod")
public abstract class AbstractGroupITBase {

  @Autowired private Environment env;

  @Autowired private ObjectProvider<StringRedisTemplate> redisTemplate;

  protected String schemaFor(String tenantCode) {
    return env.getRequiredProperty("wxcount.it.group.schema." + tenantCode);
  }

  protected String sharedSchema() {
    return env.getRequiredProperty("wxcount.it.group.schema.shared");
  }

  @BeforeEach
  void resetRedis() {
    if (env.getProperty("wxcount.it.group.redis-slot") == null) {
      return;
    }
    redisTemplate.ifAvailable(
        t ->
            t.execute(
                (RedisCallback<Object>)
                    c -> {
                      c.serverCommands().flushDb();
                      return null;
                    }));
  }
}
