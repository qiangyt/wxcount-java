/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import java.lang.reflect.InvocationTargetException;

public final class ExceptionHelper {

  private ExceptionHelper() {

  }

  public static Throwable getRootCause(Throwable error) {
    Throwable ex = error;

    while (true) {
      Throwable cause;

      if (ex instanceof InvocationTargetException) {
        cause = ((InvocationTargetException) ex).getTargetException();
      } else {
        cause = ex.getCause();
      }

      if (cause == null) {
        return ex;
      }
      ex = cause;
    }
  }

  public static StackTraceElement topElement(Throwable error) {
    StackTraceElement[] elements = error.getStackTrace();

    if (elements.length > 0) {
      return elements[0];
    }

    return null;
  }
}
