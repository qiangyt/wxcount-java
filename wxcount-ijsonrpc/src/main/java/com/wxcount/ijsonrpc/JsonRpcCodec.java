/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.json.Jackson;
import com.wxcount.common.misc.StringHelper;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

public class JsonRpcCodec {

  private final Jackson jackson;

  public JsonRpcCodec(Jackson jackson) {
    this.jackson = jackson;
  }

  public String encodeRequest(JsonRpcRequest req) {
    return jackson.str(req);
  }

  public JsonRpcRequest decodeRequest(String json) {
    return decode(json, JsonRpcRequest.class, "request");
  }

  public String encodeResponse(JsonRpcResponse resp) {
    return jackson.str(resp);
  }

  public JsonRpcResponse decodeResponse(String json) {
    return decode(json, JsonRpcResponse.class, "response");
  }

  public boolean isResponse(String json) {
    if (StringHelper.isBlank(json)) {
      throw new JsonRpcException(new JsonRpcError(JsonRpcError.PARSE_ERROR, "empty message", null));
    }
    JsonNode node;
    try {
      node = jackson.objectMapper().readTree(json);
    } catch (JacksonException e) {
      throw new JsonRpcException(
          new JsonRpcError(JsonRpcError.PARSE_ERROR, "parse error: " + e.getMessage(), null));
    }
    return node.has("result") || node.has("error");
  }

  private <T> T decode(String json, Class<T> type, String kind) {
    if (StringHelper.isBlank(json)) {
      throw new JsonRpcException(new JsonRpcError(JsonRpcError.PARSE_ERROR, "empty " + kind, null));
    }
    try {
      return jackson.objectMapper().readValue(json, type);
    } catch (JacksonException e) {
      throw new JsonRpcException(
          new JsonRpcError(JsonRpcError.PARSE_ERROR, "parse error: " + e.getMessage(), null));
    }
  }
}
