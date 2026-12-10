/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PendingRequestsTest {

  @Test
  void completesByMatchingId() {
    PendingRequests pending = new PendingRequests();
    CompletableFuture<JsonRpcResponse> f = pending.register(1L);
    boolean completed = pending.complete(JsonRpcResponse.success(1L, "ok"));
    assertThat(completed).isTrue();
    assertThat(f.join().result()).isEqualTo("ok");
  }

  @Test
  void returnsFalseForUnknownId() {
    PendingRequests pending = new PendingRequests();
    assertThat(pending.complete(JsonRpcResponse.success(99L, "x"))).isFalse();
  }

  @Test
  void failAllFailsEveryPending() {
    PendingRequests pending = new PendingRequests();
    CompletableFuture<JsonRpcResponse> f1 = pending.register(1L);
    CompletableFuture<JsonRpcResponse> f2 = pending.register(2L);
    pending.failAll(new JsonRpcException(IjsonrpcErrorCode.CONNECTION_FAILED, "closed"));
    assertThat(f1).isCompletedExceptionally();
    assertThat(f2).isCompletedExceptionally();
  }

  @Test
  void failByIdRemovesPendingSoLateResponseIsUnmatched() {
    PendingRequests pending = new PendingRequests();
    CompletableFuture<JsonRpcResponse> f = pending.register(1L);
    assertThat(pending.fail(1L, new JsonRpcException(IjsonrpcErrorCode.INVOKE_TIMEOUT, "timeout")))
        .isTrue();
    assertThat(f).isCompletedExceptionally();
    assertThat(pending.complete(JsonRpcResponse.success(1L, "late"))).isFalse();
  }

  @Test
  void failByUnknownIdReturnsFalse() {
    PendingRequests pending = new PendingRequests();
    assertThat(pending.fail(9L, new JsonRpcException(IjsonrpcErrorCode.INVOKE_TIMEOUT, "timeout")))
        .isFalse();
  }

  @Test
  void completeWithNullIdReturnsFalse() {
    PendingRequests pending = new PendingRequests();

    assertThat(pending.complete(new JsonRpcResponse("r", null, null))).isFalse();
  }

  @Test
  void failAllDoesNotSilentlyDropFutureRegisteredMidFailAll() throws Exception {
    PendingRequests pending = new PendingRequests();
    CompletableFuture<JsonRpcResponse> doomed = pending.register(1L);
    CompletableFuture<JsonRpcResponse> tail = pending.register(3L);
    CountDownLatch failAllHeldInLoop = new CountDownLatch(1);
    CountDownLatch releaseFailAll = new CountDownLatch(1);
    doomed.whenComplete(
        (r, e) -> {
          failAllHeldInLoop.countDown();
          try {
            releaseFailAll.await();
          } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
          }
        });

    ExecutorService pool = Executors.newSingleThreadExecutor();
    try {
      Future<?> failAll =
          pool.submit(
              () ->
                  pending.failAll(
                      new JsonRpcException(IjsonrpcErrorCode.CONNECTION_FAILED, "closed")));
      assertThat(failAllHeldInLoop.await(5, TimeUnit.SECONDS))
          .as("failAll 必须已进入循环体（doomed 已被失败）")
          .isTrue();

      CompletableFuture<JsonRpcResponse> racing = pending.register(2L);
      releaseFailAll.countDown();
      failAll.get(5, TimeUnit.SECONDS);

      assertThat(doomed).isCompletedExceptionally();
      assertThat(tail).isCompletedExceptionally();

      boolean stillCompletable = pending.complete(JsonRpcResponse.success(2L, "after"));
      assertThat(racing.isCompletedExceptionally() || stillCompletable)
          .as("racing future 必须要么被 failAll 失败、要么仍留在表里可完成")
          .isTrue();
      if (stillCompletable) {
        assertThat(racing.join().result()).isEqualTo("after");
      }
    } finally {
      pool.shutdownNow();
    }
  }
}
