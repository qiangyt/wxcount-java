/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import com.google.common.collect.Lists;
import jakarta.annotation.Nonnull;
import java.util.Collection;
import java.util.Locale;
import java.util.Objects;

public final class StringHelper {

  private StringHelper() {}

  public static String capitalize(String t) {
    if (t == null || t.isBlank()) {
      return t;
    }
    return t.substring(0, 1).toUpperCase(Locale.ROOT) + t.substring(1);
  }

  public static <T> String toString(T[] array) {
    if (array == null) {
      return null;
    }
    return Lists.newArrayList(array).toString();
  }

  public static String toString(boolean[] array) {
    if (array == null) {
      return null;
    }
    return Lists.newArrayList(array).toString();
  }

  public static <T> String join(@Nonnull String separator, Collection<T> texts) {
    if (texts == null) {
      return null;
    }
    return join(separator, texts.toArray(String[]::new));
  }

  public static <T> String join(@Nonnull String separator, T[] array) {
    if (array == null) {
      return null;
    }

    StringBuilder r = new StringBuilder(array.length * 64);
    boolean isFirst = true;
    for (Object obj : array) {
      if (isFirst) {
        isFirst = false;
      } else {
        r.append(separator);
      }
      r.append(Objects.toString(obj));
    }
    return r.toString();
  }

  public static boolean isBlank(String str) {
    return str == null || str.isBlank();
  }

  public static boolean notBlank(String str) {
    return !isBlank(str);
  }
}
