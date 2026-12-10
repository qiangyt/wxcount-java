/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.hatchet.sdk.internal.PolicyTranslator;

public record WorkflowPolicy(
    RetryPolicy retryPolicy, Timeout timeout, Priority priority, Concurrency concurrency) {

  public WorkflowPolicy {
    if (retryPolicy == null) {
      retryPolicy = DefaultAnnotations.RETRY;
    }
    if (timeout == null) {
      timeout = DefaultAnnotations.TIMEOUT;
    }
    if (priority == null) {
      priority = DefaultAnnotations.PRIORITY;
    }

  }

  static final class DefaultAnnotations {
    static final RetryPolicy RETRY =
        new RetryPolicy() {
          @Override
          public int maxAttempts() {
            return 3;
          }

          @Override
          public Backoff backoff() {
            return BACKOFF;
          }

          @Override
          public Class<RetryPolicy> annotationType() {
            return RetryPolicy.class;
          }
        };

    static final Backoff BACKOFF =
        new Backoff() {
          @Override
          public int base() {
            return 1;
          }

          @Override
          public int factor() {
            return 2;
          }

          @Override
          public int max() {
            return 30;
          }

          @Override
          public boolean jitter() {
            return true;
          }

          @Override
          public Class<Backoff> annotationType() {
            return Backoff.class;
          }
        };

    static final Timeout TIMEOUT =
        new Timeout() {
          @Override
          public String duration() {
            return "30s";
          }

          @Override
          public Class<Timeout> annotationType() {
            return Timeout.class;
          }
        };

    static final Priority PRIORITY =
        new Priority() {
          @Override
          public int value() {
            return 0;
          }

          @Override
          public Class<Priority> annotationType() {
            return Priority.class;
          }
        };

    private DefaultAnnotations() {}
  }
}
