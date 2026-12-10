/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant;

import java.util.regex.Pattern;

public final class TenantCodePattern {

  public static final Pattern CODE = Pattern.compile("[a-z][a-z0-9_-]{0,62}");

  public static final Pattern LOGICAL_INDEX = Pattern.compile("[a-z][a-z0-9_]{0,62}");

  public static final Pattern SCHEMA_IDENTIFIER = Pattern.compile("[a-zA-Z][a-zA-Z0-9_]*");

  private TenantCodePattern() {}

  public static boolean matchesCode(String code) {
    return code != null && CODE.matcher(code).matches();
  }

  public static boolean matchesLogicalIndex(String name) {
    return name != null && LOGICAL_INDEX.matcher(name).matches();
  }

  public static boolean matchesSchemaIdentifier(String identifier) {
    return identifier != null && SCHEMA_IDENTIFIER.matcher(identifier).matches();
  }
}
