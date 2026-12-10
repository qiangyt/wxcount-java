/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.error.ErrorCodeRegistry;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JsonRpcMessagesTest {

  @Test
  void callCarriesIdAndVersion() {
    JsonRpcRequest req = JsonRpcRequest.call("slot.acquire", Map.of("k", "v"), 7L);
    assertThat(req.jsonrpc()).isEqualTo("2.0");
    assertThat(req.method()).isEqualTo("slot.acquire");
    assertThat(req.id()).isEqualTo(7L);
    assertThat(req.isNotification()).isFalse();
  }

  @Test
  void notifyHasNoId() {
    JsonRpcRequest req = JsonRpcRequest.notify("agent.shutdown", null);
    assertThat(req.id()).isNull();
    assertThat(req.isNotification()).isTrue();
  }

  @Test
  void responseFactoriesAreExclusive() {
    JsonRpcResponse ok = JsonRpcResponse.success(1L, "result");
    assertThat(ok.result()).isEqualTo("result");
    assertThat(ok.error()).isNull();
    assertThat(ok.id()).isEqualTo(1L);

    JsonRpcResponse fail = JsonRpcResponse.failure(2L, JsonRpcError.internalError("boom"));
    assertThat(fail.result()).isNull();
    assertThat(fail.error().code()).isEqualTo(JsonRpcError.INTERNAL_ERROR);
    assertThat(fail.id()).isEqualTo(2L);
  }

  @Test
  void standardErrorCodesMatchSpec() {
    assertThat(JsonRpcError.PARSE_ERROR).isEqualTo(-32700);
    assertThat(JsonRpcError.INVALID_REQUEST).isEqualTo(-32600);
    assertThat(JsonRpcError.METHOD_NOT_FOUND).isEqualTo(-32601);
    assertThat(JsonRpcError.INTERNAL_ERROR).isEqualTo(-32603);
    assertThat(JsonRpcError.methodNotFound("x.y").message()).isEqualTo("method not found: x.y");
  }

  @Test
  void internalErrorFactoryFallsBackOnNullMessage() {

    assertThat(JsonRpcError.internalError(null).message()).isNotNull();
    assertThat(JsonRpcError.internalError(null).code()).isEqualTo(JsonRpcError.INTERNAL_ERROR);
    assertThat(JsonRpcError.internalError("boom").message()).isEqualTo("boom");
  }

  @Test
  void errorCodesAreRegisteredWithPrefixAndSegment() {
    for (IjsonrpcErrorCode c : IjsonrpcErrorCode.values()) {
      assertThat(c.modulePrefix()).isEqualTo("IJRPC");
      assertThat(c.sequence()).isBetween(6001, 6999);
      assertThat(c.code()).startsWith("IJRPC-6");
      assertThat(c.httpStatus()).isBetween(500, 599);
      assertThat(c.messageKey()).startsWith("ijsonrpc.");

      assertThat(ErrorCodeRegistry.isRegistered(c.code())).isTrue();
    }
  }

  @Test
  void exceptionCarriesRpcErrorOnlyForPeerErrors() {
    JsonRpcException peer = new JsonRpcException(JsonRpcError.methodNotFound("a.b"));
    assertThat(peer.rpcError()).isNotNull();
    assertThat(peer.rpcError().code()).isEqualTo(JsonRpcError.METHOD_NOT_FOUND);
    assertThat(peer.getMessage()).isEqualTo("method not found: a.b");
    assertThat(peer.getErrorCode()).isEqualTo(IjsonrpcErrorCode.PEER_ERROR);

    JsonRpcException local = new JsonRpcException(IjsonrpcErrorCode.INVOKE_TIMEOUT, "timeout");
    assertThat(local.rpcError()).isNull();
    assertThat(local.getErrorCode()).isEqualTo(IjsonrpcErrorCode.INVOKE_TIMEOUT);

    JsonRpcException withCause =
        new JsonRpcException(
            IjsonrpcErrorCode.CONNECTION_FAILED, "refused", new RuntimeException("x"));
    assertThat(withCause.rpcError()).isNull();
    assertThat(withCause.getCause()).hasMessage("x");
  }
}
