/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event;

import com.wxcount.common.exception.SystemException;
import com.wxcount.common.json.Jackson;
import com.wxcount.common.json.JacksonHelper;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

public class JsonBroadcastMessageSerializer implements BroadcastMessageSerializer {

  private final Jackson jackson;

  public JsonBroadcastMessageSerializer() {
    this(JacksonHelper.DEFAULT);
  }

  public JsonBroadcastMessageSerializer(Jackson jackson) {
    this.jackson = jackson;
  }

  @Override
  public String serialize(BroadcastEvent event) {
    return jackson.str(event);
  }

  @Override
  public BroadcastEvent deserialize(String json) {
    try {
      return jackson.objectMapper().readValue(json, BroadcastEvent.class);
    } catch (JacksonException e) {
      throw new SystemException(
          EventBroadcastErrorCode.MESSAGE_DESERIALIZE_FAILED,
          "Failed to deserialize broadcast event JSON",
          e);
    }
  }

  @Override
  public String serializePayload(Object payload) {
    return jackson.str(payload);
  }

  @Override
  public <T> T deserializePayload(BroadcastEvent event, Class<T> type) {
    if (event.payloadJson() == null) {
      return null;
    }
    try {
      return jackson.objectMapper().readValue(event.payloadJson(), type);
    } catch (JacksonException e) {
      throw new SystemException(
          EventBroadcastErrorCode.MESSAGE_DESERIALIZE_FAILED,
          "Failed to deserialize broadcast payload for event: " + event.topic(),
          e);
    }
  }
}
