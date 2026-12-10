/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.parse;

import jakarta.validation.constraints.Min;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Data
@Validated
@ConfigurationProperties(prefix = "wxcount.framework.parse")
public class ParseProperties {

  @Min(3)
  private int chunkMaxTokens = 512;

  @Min(0)
  private int chunkOverlapTokens = 64;
}
