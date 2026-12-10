/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "wxcount.framework.exception")
public class FrameworkExceptionProperties {

  private Sanitize sanitize = new Sanitize();

  public Sanitize getSanitize() {
    return sanitize;
  }

  public void setSanitize(Sanitize sanitize) {
    this.sanitize = sanitize;
  }

  public static class Sanitize {
    private SanitizeLevel level = SanitizeLevel.PRODUCTION;

    public SanitizeLevel getLevel() {
      return level;
    }

    public void setLevel(SanitizeLevel level) {
      this.level = level;
    }
  }

  public enum SanitizeLevel {

    PRODUCTION,

    DEVELOPMENT
  }
}
