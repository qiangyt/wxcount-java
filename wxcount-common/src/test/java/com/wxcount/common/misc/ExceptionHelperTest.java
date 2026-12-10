/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import java.lang.reflect.InvocationTargetException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExceptionHelperTest {

  @Test
  void testGetRootCauseSimple() {
    RuntimeException cause = new RuntimeException("root cause");
    RuntimeException ex = new RuntimeException("wrapper", cause);
    Throwable rootCause = ExceptionHelper.getRootCause(ex);
    assertSame(cause, rootCause);
  }

  @Test
  void testGetRootCauseNested() {
    RuntimeException deepest = new RuntimeException("deepest");
    RuntimeException middle = new RuntimeException("middle", deepest);
    RuntimeException top = new RuntimeException("top", middle);
    Throwable rootCause = ExceptionHelper.getRootCause(top);
    assertSame(deepest, rootCause);
  }

  @Test
  void testGetRootCauseInvocationTargetException() {
    RuntimeException target = new RuntimeException("target exception");
    InvocationTargetException ex = new InvocationTargetException(target);
    Throwable rootCause = ExceptionHelper.getRootCause(ex);
    assertSame(target, rootCause);
  }

  @Test
  void testGetRootCauseNoCause() {
    RuntimeException ex = new RuntimeException("no cause");
    Throwable rootCause = ExceptionHelper.getRootCause(ex);
    assertSame(ex, rootCause);
  }

  @Test
  void testTopElementWithStackTrace() {
    RuntimeException ex = new RuntimeException("test");
    StackTraceElement top = ExceptionHelper.topElement(ex);
    assertNotNull(top);

    assertEquals(ExceptionHelperTest.class.getName(), top.getClassName());
  }

  @Test
  void testTopElementEmptyStackTrace() {
    RuntimeException ex = new RuntimeException("test");
    ex.setStackTrace(new StackTraceElement[0]);
    StackTraceElement top = ExceptionHelper.topElement(ex);
    assertNull(top);
  }
}
