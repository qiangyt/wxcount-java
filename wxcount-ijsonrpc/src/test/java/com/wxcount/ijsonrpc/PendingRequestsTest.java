/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import java.util.concurrent.CompletableFuture;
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
}
