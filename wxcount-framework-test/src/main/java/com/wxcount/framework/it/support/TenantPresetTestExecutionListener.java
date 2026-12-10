/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.it.support;

import com.wxcount.framework.tenant.TenantContext;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.support.AbstractTestExecutionListener;

public class TenantPresetTestExecutionListener extends AbstractTestExecutionListener {

  public static final int ORDER = 3000;

  public static final String DEFAULT_TENANT_PROPERTY = "wxcount.it.group.default-tenant";

  @Override
  public int getOrder() {
    return ORDER;
  }

  @Override
  public void beforeTestMethod(TestContext testContext) {
    String tenant =
        testContext.getApplicationContext().getEnvironment().getProperty(DEFAULT_TENANT_PROPERTY);
    if (tenant != null) {
      testContext.getApplicationContext().getBean(TenantContext.class).setCurrentTenantCode(tenant);
    }
  }

  @Override
  public void afterTestMethod(TestContext testContext) {
    testContext.getApplicationContext().getBean(TenantContext.class).clear();
  }
}
