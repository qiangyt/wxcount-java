/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import jakarta.annotation.Nonnull;

public final class ClassHelper {

  private ClassHelper() {}

  @Nonnull
  public static String parseTitle(@Nonnull Class<?> clazz) {
    String n = clazz.getSimpleName();
    int pos = n.lastIndexOf('.');
    if (pos < 0) {
      return n;
    }
    return n.substring(pos + 1);
  }

  @Nonnull
  public static String extractPackageName(@Nonnull String className) {
    int pos = className.lastIndexOf('.');
    if (pos < 0) {
      return "";
    }
    return className.substring(0, pos);
  }
}
