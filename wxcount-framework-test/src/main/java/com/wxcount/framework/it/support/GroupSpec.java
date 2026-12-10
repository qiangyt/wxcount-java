/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.it.support;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;

public record GroupSpec(
    String groupName,
    List<String> tenantCodes,
    boolean redis,
    String sharedMigrationLocation,
    SeedHook seedHook) {

  public GroupSpec(String groupName, List<String> tenantCodes, boolean redis, SeedHook seedHook) {
    this(groupName, tenantCodes, redis, "classpath:db/migration/shared", seedHook);
  }

  @FunctionalInterface
  public interface SeedHook {

    @SuppressWarnings("PMD.SignatureDeclareThrowsException")
    @SuppressFBWarnings("THROWS_METHOD_THROWS_CLAUSE_BASIC_EXCEPTION")
    void seed(DataSource ds, Map<String, String> tenantSchemas, String sharedSchema)
        throws Exception;
  }
}
