package com.wxcount.framework.tenant.resource;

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

  public BucketResolver(TenantContext tenantContext) {
    this.tenantContext = tenantContext;
  }

  public String resolveBucketName() {
    return resolveBucketName(tenantContext.getCurrentTenantCode());
  }

  public String resolveBucketName(String tenantCode) {
    return "tenant-" + tenantCode.replace('_', '-');
  }
}
