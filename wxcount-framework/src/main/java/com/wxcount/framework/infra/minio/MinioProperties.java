/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.infra.minio;

import java.time.Duration;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "wxcount.infra.minio")
public class MinioProperties {

  private String endpoint;

  private String accessKey;

  private String secretKey;

  private String bucket = "tangka";

  private String tenantBucketPrefix = "tenant-";

  private Duration healthTimeout = Duration.ofSeconds(5);
}
