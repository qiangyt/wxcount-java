/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.HatchetClient;
import java.time.Duration;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "wxcount.hatchet")
public class HatchetProperties {

  @SuppressWarnings("PMD.RedundantFieldInitializer")
  private boolean enabled = false;

  private String host = "localhost";

  private int port = 7077;

  private String token;

  private String tenantId;

  private String restApiUrl;

  private Duration heartbeatInterval = Duration.ofSeconds(5);

  private int durableSlots = 100;

  private Tls tls = new Tls();

  private String adminEmail;

  private String adminPassword;

  @Data
  @SuppressWarnings({"PMD.ShortClassName", "PMD.RedundantFieldInitializer"})
  public static class Tls {

    private boolean enabled = false;
  }
}
