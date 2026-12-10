package com.wxcount.framework.infra.minio;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MinioPropertiesTest {

  @Test
  @DisplayName("默认 bucket 为 tangka（S3 合法，修 tk 违规）")
  void defaultBucket() {
    var props = new MinioProperties();
    assertEquals("tangka", props.getBucket());
  }

  @Test
  @DisplayName("自定义端点和密钥")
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
