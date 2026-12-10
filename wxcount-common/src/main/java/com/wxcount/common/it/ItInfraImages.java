package com.wxcount.common.it;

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
              + " 环境变量未设置。注入机制按仓：kailash 仓 mvn 经 properties-maven-plugin 读仓根 .env"
              + " 自动注入（kailash-app 运行期由 deploy/kailash-up.py 注入）；code 仓 IT 已零自起 infra 容器"
              + "（全部经 kailash slot 消费），无环境变量注入项；"
              + "IDE 单跑需在 Run Configuration → Environment variables 配置 "
              + envVar
              + "=<对应仓 .env 中的值>");
    }
    return value;
  }
}
