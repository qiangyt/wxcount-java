/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.resource;

import com.wxcount.framework.infra.minio.MinioProperties;
import com.wxcount.framework.tenant.TenantContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
    prefix = "wxcount.tenant.routing",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
public class BucketResolver {

  private final TenantContext tenantContext;
  private final MinioProperties minioProperties;

  public BucketResolver(TenantContext tenantContext, MinioProperties minioProperties) {
    this.tenantContext = tenantContext;
    this.minioProperties = minioProperties;
  }

  public String resolveBucketName() {
    return resolveBucketName(tenantContext.getCurrentTenantCode());
  }

  public String resolveBucketName(String tenantCode) {
    return minioProperties.getTenantBucketPrefix() + tenantCode.replace('_', '-');
  }
}
