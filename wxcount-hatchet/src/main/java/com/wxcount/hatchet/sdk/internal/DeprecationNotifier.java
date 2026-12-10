/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.DeprecationException;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class DeprecationNotifier {

  private final Clock clock;
  private final Duration errorWindow;
  private final double probability;

  public DeprecationNotifier(Clock clock, Duration errorWindow, double probability) {
    if (clock == null) {
      throw new HatchetArgumentException("clock must not be null");
    }
    if (errorWindow == null || errorWindow.isNegative() || errorWindow.isZero()) {
      throw new HatchetArgumentException("errorWindow must be positive but got " + errorWindow);
    }
    if (probability < 0.0 || probability > 1.0) {
      throw new HatchetArgumentException(
          "probability must be in [0.0, 1.0] but got " + probability);
    }
    this.clock = clock;
    this.errorWindow = errorWindow;
    this.probability = probability;
  }

  public void notice(String feature, String message, Instant deprecationStart) {
    if (feature == null || feature.isBlank()) {
      throw new HatchetArgumentException("feature must not be null or blank");
    }
    if (message == null || message.isBlank()) {
      throw new HatchetArgumentException("message must not be null or blank");
    }
    if (deprecationStart == null) {
      throw new HatchetArgumentException("deprecationStart must not be null");
    }

    Instant now = clock.instant();

    if (now.isBefore(deprecationStart)) {

      return;
    }

    Instant errorWindowEnd = deprecationStart.plus(errorWindow);
    if (now.isBefore(errorWindowEnd)) {

      log.warn("Deprecated feature '{}': {}", feature, message);
      return;
    }

    log.error("Deprecated feature '{}' used after ErrorWindow: {}", feature, message);
    if (Math.random() < probability) {
      throw new DeprecationException(feature, message);
    }
  }
}
