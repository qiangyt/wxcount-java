/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JsonRpcDispatcherTest {

  @Test
  void routesToRegisteredHandler() {
    JsonRpcDispatcher d = new JsonRpcDispatcher();
    d.register("slot.acquire", req -> "acquired");
    JsonRpcResponse resp = d.dispatch(JsonRpcRequest.call("slot.acquire", null, 1L));
    assertThat(resp.result()).isEqualTo("acquired");
    assertThat(resp.error()).isNull();
  }

  @Test
  void unknownMethodReturnsMethodNotFound() {
    JsonRpcDispatcher d = new JsonRpcDispatcher();
    JsonRpcResponse resp = d.dispatch(JsonRpcRequest.call("no.such", null, 2L));
    assertThat(resp.error().code()).isEqualTo(JsonRpcError.METHOD_NOT_FOUND);
    assertThat(resp.id()).isEqualTo(2L);
  }

  @Test
  void handlerExceptionMapsToInternalError() {
    JsonRpcDispatcher d = new JsonRpcDispatcher();
    d.register(
        "x.y",
        req -> {
          throw new IllegalStateException("boom");
        });
    JsonRpcResponse resp = d.dispatch(JsonRpcRequest.call("x.y", null, 3L));
    assertThat(resp.error().code()).isEqualTo(JsonRpcError.INTERNAL_ERROR);
    assertThat(resp.error().message()).contains("boom");
  }

  @Test
  void handlerExceptionWithoutMessageStillYieldsNonNullErrorMessage() {
    JsonRpcDispatcher d = new JsonRpcDispatcher();
    d.register(
        "x.y",
        req -> {
          throw new IllegalStateException();
        });
    JsonRpcResponse resp = d.dispatch(JsonRpcRequest.call("x.y", null, 6L));

    assertThat(resp.error().code()).isEqualTo(JsonRpcError.INTERNAL_ERROR);
    assertThat(resp.error().message()).isNotNull();
    assertThat(resp.error().message()).contains("IllegalStateException");
  }

  @Test
  void handlerReturningFutureUnwraps() {
    JsonRpcDispatcher d = new JsonRpcDispatcher();
    d.register("x.async", req -> CompletableFuture.completedFuture("done"));
    JsonRpcResponse resp = d.dispatch(JsonRpcRequest.call("x.async", null, 4L));
    assertThat(resp.result()).isEqualTo("done");
  }

  @Test
  void handlerReturningFailedFutureMapsToInternalError() {
    JsonRpcDispatcher d = new JsonRpcDispatcher();
    d.register(
        "x.asyncFail", req -> CompletableFuture.failedFuture(new IllegalStateException("bad")));
    JsonRpcResponse resp = d.dispatch(JsonRpcRequest.call("x.asyncFail", null, 5L));
    assertThat(resp.error().code()).isEqualTo(JsonRpcError.INTERNAL_ERROR);
    assertThat(resp.error().message()).contains("bad");
  }
}
