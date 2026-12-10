/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.error;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

public final class ErrorCodeRegistry {

  private static final Map<String, ErrorCode> REGISTERED = new ConcurrentHashMap<>();
  private static final ReentrantLock LOCK = new ReentrantLock();

  private ErrorCodeRegistry() {}

  public static void register(ErrorCode errorCode) {
    ErrorCode.validate(errorCode);
    String code = errorCode.code();
    LOCK.lock();
    try {
      ErrorCode existing = REGISTERED.get(code);
      if (existing != null) {
        throw new AssertionError(
            "Duplicate code: "
                + code
                + " (existing="
                + existing.getClass().getName()
                + ", new="
                + errorCode.getClass().getName()
                + ")");
      }
      REGISTERED.put(code, errorCode);
    } finally {
      LOCK.unlock();
    }
  }

  public static boolean isRegistered(String code) {
    return REGISTERED.containsKey(code);
  }

  public static Optional<ErrorCode> find(String code) {
    return Optional.ofNullable(REGISTERED.get(code));
  }

  public static int size() {
    return REGISTERED.size();
  }

  public static void clear() {
    REGISTERED.clear();
  }

  public static Map<String, ErrorCode> snapshot() {
    LOCK.lock();
    try {
      return Map.copyOf(REGISTERED);
    } finally {
      LOCK.unlock();
    }
  }

  public static void restore(Map<String, ErrorCode> snapshot) {
    LOCK.lock();
    try {
      REGISTERED.clear();
      REGISTERED.putAll(snapshot);
    } finally {
      LOCK.unlock();
    }
  }
}
