/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.it;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItInfraImagesTest {

  private static void assertFailFast(Executable getter, String envVar) {
    IllegalStateException ex = assertThrows(IllegalStateException.class, getter);
    assertNotNull(ex.getMessage());
    assertTrue(ex.getMessage().contains(envVar), "actual=" + ex.getMessage());
  }

  @Test
  @DisplayName("env POSTGRES_IMAGE not set -> fail-fast throws IllegalStateException")
  void postgres_envMissing_failFast() {
    assertFailFast(ItInfraImages::postgres, "POSTGRES_IMAGE");
  }

  @Test
  @DisplayName("env ELASTICSEARCH_IMAGE not set -> fail-fast throws IllegalStateException")
  void elasticsearch_envMissing_failFast() {
    assertFailFast(ItInfraImages::elasticsearch, "ELASTICSEARCH_IMAGE");
  }

  @Test
  @DisplayName("env REDIS_IMAGE not set -> fail-fast throws IllegalStateException")
  void redis_envMissing_failFast() {
    assertFailFast(ItInfraImages::redis, "REDIS_IMAGE");
  }

  @Test
  @DisplayName("env MINIO_IMAGE not set -> fail-fast throws IllegalStateException")
  void minio_envMissing_failFast() {
    assertFailFast(ItInfraImages::minio, "MINIO_IMAGE");
  }

  @Test
  @DisplayName("env MINIO_MC_IMAGE not set -> fail-fast throws IllegalStateException")
  void minioMc_envMissing_failFast() {
    assertFailFast(ItInfraImages::minioMc, "MINIO_MC_IMAGE");
  }

  @Test
  @DisplayName("env MYSQL_IMAGE not set -> fail-fast throws IllegalStateException")
  void mysql_envMissing_failFast() {
    assertFailFast(ItInfraImages::mysql, "MYSQL_IMAGE");
  }

  @Test
  @DisplayName("env MYSQL_9_IMAGE not set -> fail-fast throws IllegalStateException")
  void mysql9_envMissing_failFast() {
    assertFailFast(ItInfraImages::mysql9, "MYSQL_9_IMAGE");
  }

  @Test
  @DisplayName("env RABBITMQ_IMAGE not set -> fail-fast throws IllegalStateException")
  void rabbitmq_envMissing_failFast() {
    assertFailFast(ItInfraImages::rabbitmq, "RABBITMQ_IMAGE");
  }

  @Test
  @DisplayName("env LITELLM_IMAGE not set -> fail-fast throws IllegalStateException")
  void litellm_envMissing_failFast() {
    assertFailFast(ItInfraImages::litellm, "LITELLM_IMAGE");
  }

  @Test
  @DisplayName("env HATCHET_IMAGE not set -> fail-fast throws IllegalStateException")
  void hatchet_envMissing_failFast() {
    assertFailFast(ItInfraImages::hatchet, "HATCHET_IMAGE");
  }

  @Test
  @DisplayName("env GOTENBERG_IMAGE not set -> fail-fast throws IllegalStateException")
  void gotenberg_envMissing_failFast() {
    assertFailFast(ItInfraImages::gotenberg, "GOTENBERG_IMAGE");
  }

  @Test
  @DisplayName("env OTEL_LGTM_IMAGE not set -> fail-fast throws IllegalStateException")
  void otelLgtm_envMissing_failFast() {
    assertFailFast(ItInfraImages::otelLgtm, "OTEL_LGTM_IMAGE");
  }
}
