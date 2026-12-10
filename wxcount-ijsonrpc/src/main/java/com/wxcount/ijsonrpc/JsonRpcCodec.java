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
    JsonRpcRequest req = decode(json, JsonRpcRequest.class, "request");
    if (req.method() == null) {
      throw invalidRequest("request missing method member");
    }
    if (req.jsonrpc() != null && !JsonRpcRequest.V2_0.equals(req.jsonrpc())) {
      throw invalidRequest("unsupported jsonrpc version: " + req.jsonrpc());
    }
    return req;
  }

  public String encodeResponse(JsonRpcResponse resp) {
    return jackson.str(resp);
  }

  public JsonRpcResponse decodeResponse(String json) {
    JsonNode node = readTree(json, "response");
    if (node.has("result") && node.has("error")) {
      throw invalidRequest("response has both result and error members");
    }
    JsonNode version = node.get("jsonrpc");
    if (version != null && !JsonRpcRequest.V2_0.equals(version.asString())) {
      throw invalidRequest("unsupported jsonrpc version: " + version.asString());
    }
    try {
      return jackson.objectMapper().treeToValue(node, JsonRpcResponse.class);
    } catch (JacksonException e) {
      throw new JsonRpcException(
          new JsonRpcError(JsonRpcError.PARSE_ERROR, "parse error: " + e.getMessage(), null));
    }
  }

  public boolean isResponse(String json) {
    JsonNode node = readTree(json, "message");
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

  private JsonNode readTree(String json, String kind) {
    if (StringHelper.isBlank(json)) {
      throw new JsonRpcException(new JsonRpcError(JsonRpcError.PARSE_ERROR, "empty " + kind, null));
    }
    try {
      return jackson.objectMapper().readTree(json);
    } catch (JacksonException e) {
      throw new JsonRpcException(
          new JsonRpcError(JsonRpcError.PARSE_ERROR, "parse error: " + e.getMessage(), null));
    }
  }

  private static JsonRpcException invalidRequest(String message) {
    return new JsonRpcException(new JsonRpcError(JsonRpcError.INVALID_REQUEST, message, null));
  }
}
