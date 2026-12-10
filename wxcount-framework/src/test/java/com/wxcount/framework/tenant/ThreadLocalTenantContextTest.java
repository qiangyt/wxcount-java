/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ThreadLocalTenantContextTest {

  private ThreadLocalTenantContext context;

  @BeforeEach
  void setUp() {
    context = new ThreadLocalTenantContext();
  }

  @AfterEach
  void tearDown() {
    context.clear();
  }

  @Test
  @DisplayName("getCurrentTenantCode throws TenantContextNotSetException when not set")
  void getCurrentTenantCode_throws_when_not_set() {
    assertThrows(TenantContextNotSetException.class, context::getCurrentTenantCode);
  }

  @Test
  @DisplayName("getCurrentTenantCode returns the same value after setCurrentTenantCode")
  void set_then_get_returns_same_value() {
    context.setCurrentTenantCode("guolian");

    assertEquals("guolian", context.getCurrentTenantCode());
  }

  @Test
  @DisplayName("setCurrentTenantCode(null) throws TenantContextNotSetException (same as blank)")
  void set_throws_ContextNotSet_when_null() {
    assertThrows(TenantContextNotSetException.class, () -> context.setCurrentTenantCode(null));
  }

  @Test
  @DisplayName("setCurrentTenantCode(\"\") throws TenantContextNotSetException")
  void set_throws_when_blank() {
    assertThrows(TenantContextNotSetException.class, () -> context.setCurrentTenantCode(""));
  }

  @Test
  @DisplayName("get after clear throws TenantContextNotSetException")
  void clear_then_get_throws() {
    context.setCurrentTenantCode("minsheng");
    context.clear();

    assertThrows(TenantContextNotSetException.class, context::getCurrentTenantCode);
  }

  @Test
  @DisplayName("multiple set calls override: last value wins")
  void set_overrides_previous_value() {
    context.setCurrentTenantCode("guolian");
    context.setCurrentTenantCode("minsheng");

    assertEquals("minsheng", context.getCurrentTenantCode());
  }

  @Test
  @DisplayName("clear without prior set does not throw (idempotent)")
  void clear_is_idempotent() {

    context.clear();
    context.clear();

    context.setCurrentTenantCode("guolian");
    context.clear();
    context.clear();
    assertThrows(TenantContextNotSetException.class, context::getCurrentTenantCode);
  }

  @Test
  @DisplayName(
      "cross-thread isolation: threads setting different tenantCodes do not interfere with each other")
  void set_is_isolated_across_threads() throws ExecutionException, InterruptedException {
    int threadCount = 10;

    ExecutorService executor = Executors.newFixedThreadPool(threadCount);
    try {
      List<Callable<String>> tasks = new ArrayList<>();
      for (int i = 0; i < threadCount; i++) {
        String code = "tenant_" + i;
        tasks.add(
            () -> {
              context.setCurrentTenantCode(code);
              try {
                return context.getCurrentTenantCode();
              } finally {
                context.clear();
              }
            });
      }
      List<Future<String>> futures = executor.invokeAll(tasks);
      for (int i = 0; i < threadCount; i++) {
        assertEquals("tenant_" + i, futures.get(i).get());
      }
    } finally {
      executor.shutdown();
    }
  }

  @Test
  @DisplayName(
      "cross-thread isolation: child thread cannot read the value set by the main thread (reading empty throws)")
  void thread_does_not_see_other_thread_value() throws ExecutionException, InterruptedException {
    context.setCurrentTenantCode("main_thread_code");

    ExecutorService executor = Executors.newSingleThreadExecutor();
    try {

      Future<Boolean> future =
          executor.submit(
              () -> {
                try {
                  context.getCurrentTenantCode();
                  return false;
                } catch (TenantContextNotSetException e) {
                  return true;
                }
              });
      assertEquals(true, future.get());
    } finally {
      executor.shutdown();
    }
  }
}
