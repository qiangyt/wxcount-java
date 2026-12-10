/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.zip;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "wxcount.framework.zip")
public class ZipProperties {

  private int maxEntries = 200;

  private long maxTotalSizeMb = 500;

  private int maxDepth = 5;
}
