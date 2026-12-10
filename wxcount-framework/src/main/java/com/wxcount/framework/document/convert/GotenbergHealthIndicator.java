/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.convert;

import com.wxcount.framework.infra.health.AbstractHealthProbeIndicator;
import java.time.Duration;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

public class GotenbergHealthIndicator extends AbstractHealthProbeIndicator {

  private static final String PROBE_NAME = "health";

  static final String HEALTH_PATH = "/health";

  private static final Duration HEALTH_TIMEOUT = Duration.ofSeconds(3);

  private final RestClient restClient;
  private final String baseUrl;

  public GotenbergHealthIndicator(ConvertProperties properties) {
    super(HEALTH_TIMEOUT);
    this.baseUrl = properties.getBaseUrl();
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(HEALTH_TIMEOUT);
    factory.setReadTimeout(HEALTH_TIMEOUT);
    this.restClient =
        RestClient.builder().baseUrl(properties.getBaseUrl()).requestFactory(factory).build();
    registerProbe(PROBE_NAME, this::healthProbe);
  }

  private Void healthProbe() {
    restClient.get().uri(HEALTH_PATH).retrieve().toBodilessEntity();
    return null;
  }

  @Override
  public Health health() {
    Health raw = probe();
    if (Status.UP.equals(raw.getStatus())) {
      return Health.up().withDetail("baseUrl", baseUrl).build();
    }
    return withErrorKey(raw, PROBE_NAME);
  }
}
