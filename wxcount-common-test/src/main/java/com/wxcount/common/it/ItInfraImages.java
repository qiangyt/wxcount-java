/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.it;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.InternalErrorException;

public final class ItInfraImages {

  private ItInfraImages() {}

  public static String postgres() {
    return require("POSTGRES_IMAGE");
  }

  public static String elasticsearch() {
    return require("ELASTICSEARCH_IMAGE");
  }

  public static String redis() {
    return require("REDIS_IMAGE");
  }

  public static String minio() {
    return require("MINIO_IMAGE");
  }

  public static String minioMc() {
    return require("MINIO_MC_IMAGE");
  }

  public static String mysql() {
    return require("MYSQL_IMAGE");
  }

  public static String mysql9() {
    return require("MYSQL_9_IMAGE");
  }

  public static String rabbitmq() {
    return require("RABBITMQ_IMAGE");
  }

  public static String litellm() {
    return require("LITELLM_IMAGE");
  }

  public static String hatchet() {
    return require("HATCHET_IMAGE");
  }

  public static String gotenberg() {
    return require("GOTENBERG_IMAGE");
  }

  public static String otelLgtm() {
    return require("OTEL_LGTM_IMAGE");
  }

  private static String require(String envVar) {
    String value = System.getenv(envVar);
    if (value == null || value.isBlank()) {
      throw new InternalErrorException(
          SystemErrorCode.CONFIGURATION_ERROR,
          envVar
              + " environment variable is not set. Injection mechanism per repo: repo-root .env read via"
              + " properties-maven-plugin (at app runtime injected by deployment orchestration script);"
              + " some repos start zero infra containers (all consumed via external slots), so has no env injection items;"
              + "for a standalone IDE run, set "
              + envVar
              + "=<value from the corresponding repo .env> in Run Configuration → Environment variables");
    }
    return value;
  }
}
