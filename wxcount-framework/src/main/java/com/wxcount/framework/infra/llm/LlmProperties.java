/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.llm;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "wxcount.framework.llm")
public class LlmProperties {

  private boolean enabled = true;

  private Health health = new Health();

  @Data
  public static class Health {

    private String probeModel;

    private int timeoutSeconds = 10;
  }
}
