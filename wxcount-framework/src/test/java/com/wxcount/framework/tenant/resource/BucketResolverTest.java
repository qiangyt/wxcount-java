package com.wxcount.framework.tenant.resource;

import com.wxcount.framework.infra.minio.MinioProperties;
import com.wxcount.framework.tenant.TenantContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BucketResolverTest {

  @Test
  @DisplayName("默认前缀 tenant-：零行为变化回归（e2e_kb → tenant-e2e-kb）")
  void resolveBucketName_defaultPrefix_unchanged() {
    BucketResolver resolver =
        new BucketResolver(new StubTenantContext("code"), new MinioProperties());

    assertEquals("tenant-e2e-kb", resolver.resolveBucketName("e2e_kb"));
  }

  @Test
  @DisplayName("自定义前缀生效：kailash slot 组前缀注入（kg-abcd1234-tenant-）")
  void resolveBucketName_customPrefix_applied() {
    var props = new MinioProperties();
    props.setTenantBucketPrefix("kg-abcd1234-tenant-");
    BucketResolver resolver = new BucketResolver(new StubTenantContext("code"), props);

    assertEquals("kg-abcd1234-tenant-e2e-kb", resolver.resolveBucketName("e2e_kb"));
  }

  @Test
  @DisplayName("MinioProperties.bucket 默认值为 S3 合法的 tangka（修 tk 违规）")
  void minioProperties_bucketDefault_isS3Legal() {
    assertEquals("tangka", new MinioProperties().getBucket());
  }

  private static final class StubTenantContext implements TenantContext {

    private final String code;

    private StubTenantContext(String code) {
      this.code = code;
    }

    @Override
    public String getCurrentTenantCode() {
      return code;
    }

    @Override
    public void setCurrentTenantCode(String tenantCode) {

    }

    @Override
    public void clear() {

    }
  }
}
