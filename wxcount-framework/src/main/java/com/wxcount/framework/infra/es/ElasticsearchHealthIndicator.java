/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.es;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import com.wxcount.framework.infra.health.AbstractHealthProbeIndicator;
import java.time.Duration;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

public class ElasticsearchHealthIndicator extends AbstractHealthProbeIndicator {

  private static final String PROBE_NAME = "ping";

  private final ElasticsearchClient elasticsearchClient;

  public ElasticsearchHealthIndicator(ElasticsearchClient elasticsearchClient, Duration timeout) {
    super(timeout);
    this.elasticsearchClient = elasticsearchClient;
    registerProbe(
        PROBE_NAME,
        () -> {
          if (!this.elasticsearchClient.ping().value()) {
            throw new SystemException(SystemErrorCode.INTERNAL_ERROR, "ping returned false");
          }
          return null;
        });
  }

  @Override
  public Health health() {
    Health raw = probe();
    if (Status.UP.equals(raw.getStatus())) {
      return Health.up().build();
    }
    return withErrorKey(raw, PROBE_NAME);
  }
}
