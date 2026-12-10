/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetStateException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class EngineVersionProbe {

  private static final Pattern VERSION_PATTERN = Pattern.compile("^v?(\\d+)\\.(\\d+)\\.(\\d+)$");

  private static final int[] SLOT_CONFIG_THRESHOLD = {0, 78, 23};

  private static final int[] DURABLE_EVICTION_THRESHOLD = {0, 80, 0};

  private static final int[] OBSERVABILITY_THRESHOLD = {0, 82, 0};

  private final int major;
  private final int minor;
  private final int patch;

  public EngineVersionProbe(String version) {
    if (version == null || version.isBlank()) {
      throw new HatchetStateException("engine version must not be null or blank");
    }
    Matcher m = VERSION_PATTERN.matcher(version);
    if (!m.matches()) {
      throw new HatchetStateException("unparseable engine version: '" + version + "'");
    }
    this.major = Integer.parseInt(m.group(1));
    this.minor = Integer.parseInt(m.group(2));
    this.patch = Integer.parseInt(m.group(3));
    if (log.isDebugEnabled()) {
      log.debug(
          "EngineVersionProbe initialized: version={} -> {}.{}.{}", version, major, minor, patch);
    }
  }

  public boolean supportsSlotConfig() {
    return compareVersion(SLOT_CONFIG_THRESHOLD) >= 0;
  }

  public boolean supportsDurableEviction() {
    return compareVersion(DURABLE_EVICTION_THRESHOLD) >= 0;
  }

  public boolean supportsObservability() {
    return compareVersion(OBSERVABILITY_THRESHOLD) >= 0;
  }

  private int compareVersion(int[] threshold) {
    for (int i = 0; i < 3; i++) {
      int cmp = Integer.compare(i == 0 ? major : i == 1 ? minor : patch, threshold[i]);
      if (cmp != 0) {
        return cmp;
      }
    }
    return 0;
  }
}
