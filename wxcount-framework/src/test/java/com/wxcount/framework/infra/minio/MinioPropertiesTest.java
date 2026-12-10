/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.infra.minio;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MinioPropertiesTest {

  @Test
  @DisplayName("default bucket is tangka (S3-valid, fixes tk violation)")
  void defaultBucket() {
    var props = new MinioProperties();
    assertEquals("tangka", props.getBucket());
  }

  @Test
  @DisplayName("custom endpoint and credentials")
  void customSettings() {
    var props = new MinioProperties();
    props.setEndpoint("http://minio:9000");
    props.setAccessKey("mykey");
    props.setSecretKey("mysecret");
    props.setBucket("custom-bucket");

    assertEquals("http://minio:9000", props.getEndpoint());
    assertEquals("mykey", props.getAccessKey());
    assertEquals("mysecret", props.getSecretKey());
    assertEquals("custom-bucket", props.getBucket());
  }
}
