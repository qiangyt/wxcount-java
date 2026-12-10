/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.minio;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import com.wxcount.framework.infra.health.AbstractHealthProbeIndicator;
import io.minio.BucketExistsArgs;
import io.minio.MinioClient;
import java.time.Duration;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

public class MinioHealthIndicator extends AbstractHealthProbeIndicator {

  private static final String PROBE_NAME = "bucketExists";

  private final MinioClient minioClient;
  private final String bucket;

  public MinioHealthIndicator(MinioClient minioClient, String bucket, Duration timeout) {
    super(timeout);
    this.minioClient = minioClient;
    this.bucket = bucket;
    registerProbe(
        PROBE_NAME,
        () -> {
          if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
            throw new SystemException(
                SystemErrorCode.INTERNAL_ERROR, "bucket '" + bucket + "' does not exist");
          }
          return null;
        });
  }

  @Override
  protected Health preCheck() {
    if (minioClient == null) {
      return Health.down().withDetail("error", "MinioClient not available").build();
    }
    return null;
  }

  @Override
  public Health health() {
    Health raw = probe();
    if (Status.UP.equals(raw.getStatus())) {
      return Health.up().withDetail("bucket", bucket).build();
    }
    if (raw.getDetails().containsKey("error")) {
      return raw;
    }
    return withErrorKey(raw, PROBE_NAME);
  }
}
