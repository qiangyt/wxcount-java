/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.annotation.JsonSerialize;

@JsonSerialize(using = JsonRpcResponse.WireSerializer.class)
public record JsonRpcResponse(Object result, JsonRpcError error, Long id) {

  public static JsonRpcResponse success(long id, Object result) {
    return new JsonRpcResponse(result, null, id);
  }

  public static JsonRpcResponse failure(long id, JsonRpcError error) {
    return new JsonRpcResponse(null, error, id);
  }

  static final class WireSerializer extends ValueSerializer<JsonRpcResponse> {

    @Override
    public void serialize(JsonRpcResponse value, JsonGenerator gen, SerializationContext ctxt) {
      gen.writeStartObject();
      gen.writeStringProperty("jsonrpc", JsonRpcRequest.V2_0);
      if (value.error() != null) {
        gen.writeName("error");
        ctxt.writeValue(gen, value.error());
      } else {
        gen.writeName("result");
        if (value.result() == null) {
          gen.writeNull();
        } else {
          ctxt.writeValue(gen, value.result());
        }
      }
      if (value.id() != null) {
        gen.writeNumberProperty("id", value.id());
      }
      gen.writeEndObject();
    }
  }
}
