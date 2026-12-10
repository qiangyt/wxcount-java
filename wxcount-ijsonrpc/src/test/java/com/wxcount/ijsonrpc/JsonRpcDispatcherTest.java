/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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

  @Test
  void handlerReturningResponsePassesThroughWithStructuredErrorData() {
    JsonRpcDispatcher d = new JsonRpcDispatcher();

    d.register(
        "x.appFail",
        req ->
            JsonRpcResponse.failure(
                req.id(),
                new JsonRpcError(
                    -32_000,
                    "app failure",
                    java.util.Map.of("httpStatus", 503, "messageKey", "kailash.agent.down"))));
    JsonRpcResponse resp = d.dispatch(JsonRpcRequest.call("x.appFail", null, 7L));
    assertThat(resp.result()).isNull();
    assertThat(resp.error().code()).isEqualTo(-32_000);
    assertThat(resp.error().data())
        .isEqualTo(java.util.Map.of("httpStatus", 503, "messageKey", "kailash.agent.down"));
    assertThat(resp.id()).isEqualTo(7L);
  }

  @Test
  void handlerReturningResponseViaFuturePassesThrough() {
    JsonRpcDispatcher d = new JsonRpcDispatcher();
    d.register(
        "x.asyncResponse",
        req ->
            CompletableFuture.completedFuture(
                JsonRpcResponse.success(req.id(), java.util.Map.of("resourceName", "kg-1"))));
    JsonRpcResponse resp = d.dispatch(JsonRpcRequest.call("x.asyncResponse", null, 8L));
    assertThat(resp.error()).isNull();
    assertThat(resp.result()).isEqualTo(java.util.Map.of("resourceName", "kg-1"));
    assertThat(resp.id()).isEqualTo(8L);
  }

  @Test
  void passthroughResponseIdIsForciblyOverwrittenWithRequestId() {

    JsonRpcDispatcher d = new JsonRpcDispatcher();
    d.register("x.wrongId", req -> JsonRpcResponse.success(999L, "payload"));
    JsonRpcResponse resp = d.dispatch(JsonRpcRequest.call("x.wrongId", null, 7L));
    assertThat(resp.id()).isEqualTo(7L);
    assertThat(resp.result()).isEqualTo("payload");
    assertThat(resp.error()).isNull();
  }

  @Test
  void passthroughFailureResponseIdIsForciblyOverwrittenWithRequestId() {

    JsonRpcDispatcher d = new JsonRpcDispatcher();
    d.register(
        "x.wrongIdFail", req -> JsonRpcResponse.failure(123L, JsonRpcError.internalError("app")));
    JsonRpcResponse resp = d.dispatch(JsonRpcRequest.call("x.wrongIdFail", null, 11L));
    assertThat(resp.id()).isEqualTo(11L);
    assertThat(resp.error().code()).isEqualTo(JsonRpcError.INTERNAL_ERROR);
    assertThat(resp.result()).isNull();
  }

  @Test
  void dispatchAsyncReturnsBeforeHandlerFutureCompletes() {

    JsonRpcDispatcher d = new JsonRpcDispatcher();
    CompletableFuture<String> inner = new CompletableFuture<>();
    d.register("x.slow", req -> inner);
    CompletableFuture<JsonRpcResponse> out =
        d.dispatchAsync(JsonRpcRequest.call("x.slow", null, 12L));
    assertThat(out).isNotDone();
    inner.complete("late");
    assertThat(out).isCompleted();
    assertThat(out.join().result()).isEqualTo("late");
    assertThat(out.join().id()).isEqualTo(12L);
  }

  @Test
  void dispatchAsyncMapsAsyncFailureToInternalError() {
    JsonRpcDispatcher d = new JsonRpcDispatcher();
    CompletableFuture<String> inner = new CompletableFuture<>();
    d.register("x.asyncFailLate", req -> inner);
    CompletableFuture<JsonRpcResponse> out =
        d.dispatchAsync(JsonRpcRequest.call("x.asyncFailLate", null, 13L));
    inner.completeExceptionally(new IllegalStateException("late boom"));
    assertThat(out.join().error().code()).isEqualTo(JsonRpcError.INTERNAL_ERROR);
    assertThat(out.join().error().message()).contains("late boom");
    assertThat(out.join().id()).isEqualTo(13L);
  }

  @Test
  void dispatchAsyncDoesNotDeadlockOnSingleThreadExecutor() throws Exception {

    ExecutorService pool = Executors.newSingleThreadExecutor();
    try {
      JsonRpcDispatcher d = new JsonRpcDispatcher();
      d.register(
          "x.chained",
          req -> {
            CompletableFuture<String> inner = new CompletableFuture<>();

            pool.execute(() -> inner.complete("chained-done"));
            return inner;
          });
      CompletableFuture<JsonRpcResponse> out =
          CompletableFuture.supplyAsync(
                  () -> d.dispatchAsync(JsonRpcRequest.call("x.chained", null, 14L)), pool)
              .orTimeout(5, TimeUnit.SECONDS)
              .join();
      JsonRpcResponse resp = out.get(5, TimeUnit.SECONDS);
      assertThat(resp.result()).isEqualTo("chained-done");
      assertThat(resp.id()).isEqualTo(14L);
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void dispatchAsyncUnknownMethodReturnsMethodNotFoundImmediately() {
    JsonRpcDispatcher d = new JsonRpcDispatcher();
    CompletableFuture<JsonRpcResponse> out =
        d.dispatchAsync(JsonRpcRequest.call("no.such", null, 15L));
    assertThat(out).isCompleted();
    assertThat(out.join().error().code()).isEqualTo(JsonRpcError.METHOD_NOT_FOUND);
    assertThat(out.join().id()).isEqualTo(15L);
  }

  @Test
  void dispatchAsyncPassthroughIdIsForciblyOverwrittenWithRequestId() {

    JsonRpcDispatcher d = new JsonRpcDispatcher();
    CompletableFuture<Object> inner = new CompletableFuture<>();
    d.register("x.asyncWrongId", req -> inner);
    CompletableFuture<JsonRpcResponse> out =
        d.dispatchAsync(JsonRpcRequest.call("x.asyncWrongId", null, 16L));
    inner.complete(JsonRpcResponse.success(888L, "payload"));
    assertThat(out.join().id()).isEqualTo(16L);
    assertThat(out.join().result()).isEqualTo("payload");
  }
}
