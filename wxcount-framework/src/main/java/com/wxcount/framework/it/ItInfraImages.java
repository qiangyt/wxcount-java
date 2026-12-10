package com.wxcount.framework.it;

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
      throw new IllegalStateException(
          envVar
              + " 环境变量未设置。IT 须经 code/build.py 跑（build.py 注入 code/.env 的 infra tag）；"
              + "IDE 单跑需在 Run Configuration → Environment variables 配置 "
              + envVar
              + "=<code/.env 中的对应值>");
    }
    return value;
  }
}
