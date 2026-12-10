/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.it.support;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.KeyScanOptions;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

@Import(GroupResourceCleanup.class)

@SuppressWarnings("PMD.AbstractClassWithoutAbstractMethod")
public abstract class AbstractGroupITBase {

  private static final int SCAN_BATCH_SIZE = 500;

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

                      try (Cursor<byte[]> cursor = c.keyCommands().scan(KeyScanOptions.NONE)) {
                        List<byte[]> batch = new ArrayList<>(SCAN_BATCH_SIZE);
                        while (cursor.hasNext()) {
                          batch.add(cursor.next());
                          if (batch.size() == SCAN_BATCH_SIZE) {
                            c.keyCommands().del(batch.toArray(new byte[0][]));
                            batch.clear();
                          }
                        }
                        if (!batch.isEmpty()) {
                          c.keyCommands().del(batch.toArray(new byte[0][]));
                        }
                      }
                      return null;
                    }));
  }
}
