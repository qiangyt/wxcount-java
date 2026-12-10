/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.json.JacksonHelper;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonRpcCodecTest {

  private final JsonRpcCodec codec = new JsonRpcCodec(JacksonHelper.DEFAULT);

  @Test
  void roundTripsCallRequest() {
    JsonRpcRequest req = JsonRpcRequest.call("slot.acquire", Map.of("category", "pg"), 7L);
    JsonRpcRequest back = codec.decodeRequest(codec.encodeRequest(req));
    assertThat(back.jsonrpc()).isEqualTo("2.0");
    assertThat(back.method()).isEqualTo("slot.acquire");
    assertThat(back.id()).isEqualTo(7L);
  }

  @Test
  void notifyOmitsId() {
    String json = codec.encodeRequest(JsonRpcRequest.notify("agent.register", Map.of("k", "v")));
    assertThat(json).doesNotContain("\"id\"");
  }

  @Test
  void roundTripsSuccessResponse() {
    JsonRpcResponse resp = JsonRpcResponse.success(3L, Map.of("slotId", "s-1"));
    JsonRpcResponse back = codec.decodeResponse(codec.encodeResponse(resp));
    assertThat(back.id()).isEqualTo(3L);
    assertThat(back.error()).isNull();
  }

  @Test
  void roundTripsErrorResponse() {
    JsonRpcResponse resp = JsonRpcResponse.failure(4L, JsonRpcError.methodNotFound("x.y"));
    JsonRpcResponse back = codec.decodeResponse(codec.encodeResponse(resp));
    assertThat(back.error().code()).isEqualTo(JsonRpcError.METHOD_NOT_FOUND);
  }

  @Test
  void parseFailureThrowsParseError() {
    assertThatThrownBy(() -> codec.decodeRequest("{not json"))
        .isInstanceOf(JsonRpcException.class)
        .satisfies(
            e ->
                assertThat(((JsonRpcException) e).rpcError().code())
                    .isEqualTo(JsonRpcError.PARSE_ERROR));
  }

  @Test
  void discriminatesResponseByTopLevelMembers() {
    assertThat(codec.isResponse("{\"jsonrpc\":\"2.0\",\"result\":\"r\",\"id\":1}")).isTrue();
    assertThat(
            codec.isResponse(
                "{\"jsonrpc\":\"2.0\",\"error\":{\"code\":-32601,\"message\":\"no\"},\"id\":1}"))
        .isTrue();
    assertThat(codec.isResponse("{\"jsonrpc\":\"2.0\",\"method\":\"x.y\",\"params\":{}}"))
        .isFalse();

    assertThat(
            codec.isResponse(
                "{\"jsonrpc\":\"2.0\",\"method\":\"x.y\",\"params\":{\"result\":\"embedded\"}}"))
        .isFalse();
  }

  @Test
  void responseParseFailureThrowsParseError() {
    assertThatThrownBy(() -> codec.decodeResponse("{not json"))
        .isInstanceOf(JsonRpcException.class)
        .satisfies(
            e ->
                assertThat(((JsonRpcException) e).rpcError().code())
                    .isEqualTo(JsonRpcError.PARSE_ERROR));
  }

  @Test
  void blankOrNullRequestThrowsEmptyRequest() {

    for (String blank : new String[] {null, "   "}) {
      assertThatThrownBy(() -> codec.decodeRequest(blank))
          .isInstanceOf(JsonRpcException.class)
          .satisfies(
              e -> {
                assertThat(((JsonRpcException) e).rpcError().code())
                    .isEqualTo(JsonRpcError.PARSE_ERROR);
                assertThat(((JsonRpcException) e).rpcError().message()).isEqualTo("empty request");
              });
    }
  }

  @Test
  void nullResultSuccessResponseKeepsResultMemberOnWire() {

    String wire = codec.encodeResponse(JsonRpcResponse.success(7L, null));
    assertThat(wire).contains("\"result\":null");
    assertThat(codec.isResponse(wire)).isTrue();
    JsonRpcResponse back = codec.decodeResponse(wire);
    assertThat(back.result()).isNull();
    assertThat(back.error()).isNull();
    assertThat(back.id()).isEqualTo(7L);
  }

  @Test
  void failureResponseOmitsResultMemberOnWire() {

    String wire =
        codec.encodeResponse(JsonRpcResponse.failure(9L, JsonRpcError.methodNotFound("x.y")));
    assertThat(wire).doesNotContain("\"result\"");
    assertThat(codec.isResponse(wire)).isTrue();

    JsonRpcResponse back = codec.decodeResponse(wire);
    assertThat(back.result()).isNull();
    assertThat(back.error().code()).isEqualTo(JsonRpcError.METHOD_NOT_FOUND);
    assertThat(back.id()).isEqualTo(9L);
  }

  @Test
  void blankOrNullResponseThrowsEmptyResponse() {
    for (String blank : new String[] {null, "   "}) {
      assertThatThrownBy(() -> codec.decodeResponse(blank))
          .isInstanceOf(JsonRpcException.class)
          .satisfies(
              e -> {
                assertThat(((JsonRpcException) e).rpcError().code())
                    .isEqualTo(JsonRpcError.PARSE_ERROR);
                assertThat(((JsonRpcException) e).rpcError().message()).isEqualTo("empty response");
              });
    }
  }
}
