/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;

final class RequestCleanupListener implements AsyncListener {

  private final Runnable cleanup;

  RequestCleanupListener(Runnable cleanup) {
    this.cleanup = cleanup;
  }

  @Override
  public void onComplete(AsyncEvent event) {
    cleanup.run();
  }

  @Override
  public void onTimeout(AsyncEvent event) {
    cleanup.run();
  }

  @Override
  public void onError(AsyncEvent event) {
    cleanup.run();
  }

  @Override
  @SuppressWarnings("PMD.UncommentedEmptyMethodBody")
  public void onStartAsync(AsyncEvent event) {

  }
}
