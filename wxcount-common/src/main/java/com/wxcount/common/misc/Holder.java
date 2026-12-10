/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

@SuppressWarnings("PMD.AvoidUsingVolatile")
public class Holder<T> {

  private volatile T value;

  public Holder() {
    this(null);
  }

  public Holder(T value) {
    this.value = value;
  }

  public static <T> Holder<T> of(T value) {
    return new Holder<>(value);
  }

  public void set(T value) {
    this.value = value;
  }

  public T get() {
    return this.value;
  }
}
