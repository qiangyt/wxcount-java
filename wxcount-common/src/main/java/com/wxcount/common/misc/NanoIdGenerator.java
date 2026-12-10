/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import java.security.SecureRandom;
import java.util.Objects;

public final class NanoIdGenerator {

  private static final char[] ALPHABET =
      "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-".toCharArray();

  private static final int ID_LENGTH = 21;

  private static final SecureRandom RANDOM = new SecureRandom();

  private NanoIdGenerator() {}

  public static String next() {
    char[] buf = new char[ID_LENGTH];
    for (int i = 0; i < ID_LENGTH; i++) {
      buf[i] = ALPHABET[RANDOM.nextInt(ALPHABET.length)];
    }
    return new String(buf);
  }

  public static String next(String prefix) {
    Objects.requireNonNull(prefix, "prefix must not be null");
    return prefix + next();
  }
}
