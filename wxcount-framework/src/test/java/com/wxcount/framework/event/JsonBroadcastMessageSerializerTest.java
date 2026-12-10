/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event;

import com.wxcount.common.exception.SystemException;
import com.wxcount.common.json.Jackson;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JsonBroadcastMessageSerializerTest {

  private JsonBroadcastMessageSerializer serializer;

  @BeforeEach
  void setUp() {
    serializer = new JsonBroadcastMessageSerializer();
  }

  @Test
  @DisplayName("BroadcastEvent <-> JSON round-trip lossless")
  void event_round_trip() {
    BroadcastEvent event =
        new BroadcastEvent("config.reload", "{\"k\":\"v\"}", "guolian", "inst-uuid-1", 1751000000L);

    String json = serializer.serialize(event);
    BroadcastEvent restored = serializer.deserialize(json);

    assertThat(restored).isEqualTo(event);
  }

  @Test
  @DisplayName("global broadcast event (tenantCode=null) round-trip")
  void global_event_round_trip() {
    BroadcastEvent event =
        new BroadcastEvent("config.reload.global", "{}", null, "inst-uuid-1", 1751000000L);

    BroadcastEvent restored = serializer.deserialize(serializer.serialize(event));

    assertThat(restored).isEqualTo(event);
    assertThat(restored.tenantCode()).isNull();
  }

  @Test
  @DisplayName("serializePayload: POJO -> JSON")
  void serialize_payload_pojo() {
    String json = serializer.serializePayload(new SamplePayload("doc-123", "update"));

    assertThat(json).contains("\"docId\":\"doc-123\"");
    assertThat(json).contains("\"op\":\"update\"");
  }

  @Test
  @DisplayName("deserializePayload: JSON -> POJO (field-level restore)")
  void deserialize_payload_pojo() {
    BroadcastEvent event =
        new BroadcastEvent(
            "sample.echo",
            serializer.serializePayload(new SamplePayload("doc-123", "update")),
            null,
            "inst-uuid-1",
            1751000000L);

    SamplePayload payload = serializer.deserializePayload(event, SamplePayload.class);

    assertThat(payload).isEqualTo(new SamplePayload("doc-123", "update"));
  }

  @Test
  @DisplayName("null payload: serializePayload -> null + deserializePayload -> null")
  void null_payload_round_trip() {
    BroadcastEvent event =
        new BroadcastEvent("notify", null, "guolian", "inst-uuid-1", 1751000000L);

    assertThat(serializer.serializePayload(null)).isNull();
    assertThat(serializer.deserializePayload(event, SamplePayload.class)).isNull();
  }

  @Test
  @DisplayName("malformed payloadJson -> deserializePayload throws SystemException (EVENT-5002)")
  void malformed_payload_throws() {
    BroadcastEvent event = new BroadcastEvent("bad", "{not-json", null, "inst-uuid-1", 1751000000L);

    assertThatThrownBy(() -> serializer.deserializePayload(event, SamplePayload.class))
        .isInstanceOf(SystemException.class)
        .extracting("errorCode")
        .isEqualTo(EventBroadcastErrorCode.MESSAGE_DESERIALIZE_FAILED);
  }

  @Test
  @DisplayName("malformed JSON -> deserialize throws SystemException (EVENT-5002)")
  void malformed_event_json_throws() {
    assertThatThrownBy(() -> serializer.deserialize("{not-json"))
        .isInstanceOf(SystemException.class)
        .extracting("errorCode")
        .isEqualTo(EventBroadcastErrorCode.MESSAGE_DESERIALIZE_FAILED);
  }

  @Test
  @DisplayName(
      "default constructor: delegates to JacksonHelper.getDefaultMapper() - round-trip works")
  void defaultConstructor_roundtrip() {
    JsonBroadcastMessageSerializer defaultSer = new JsonBroadcastMessageSerializer();
    BroadcastEvent event = new BroadcastEvent("topic", "{}", "t1", "inst-1", 123L);
    String json = defaultSer.serialize(event);
    BroadcastEvent restored = defaultSer.deserialize(json);
    assertThat(restored.topic()).isEqualTo("topic");
  }

  @Test
  @DisplayName("serialize: Jackson.str throws SystemException -> propagated (EVENT-5001)")
  void serialize_throwsOnMapperFailure() {
    Jackson failing = mock(Jackson.class);
    when(failing.str(any()))
        .thenThrow(new SystemException(EventBroadcastErrorCode.MESSAGE_SERIALIZE_FAILED, "boom"));
    JsonBroadcastMessageSerializer ser = new JsonBroadcastMessageSerializer(failing);
    BroadcastEvent event = new BroadcastEvent("topic", "{}", "t1", "inst-1", 1L);
    assertThatThrownBy(() -> ser.serialize(event))
        .isInstanceOf(SystemException.class)
        .extracting("errorCode")
        .isEqualTo(EventBroadcastErrorCode.MESSAGE_SERIALIZE_FAILED);
  }

  @Test
  @DisplayName("serializePayload: Jackson.str throws SystemException -> propagated (EVENT-5001)")
  void serializePayload_throwsOnMapperFailure() {
    Jackson failing = mock(Jackson.class);
    when(failing.str(any()))
        .thenThrow(new SystemException(EventBroadcastErrorCode.MESSAGE_SERIALIZE_FAILED, "boom"));
    JsonBroadcastMessageSerializer ser = new JsonBroadcastMessageSerializer(failing);
    assertThatThrownBy(() -> ser.serializePayload(new SamplePayload("d", "op")))
        .isInstanceOf(SystemException.class)
        .extracting("errorCode")
        .isEqualTo(EventBroadcastErrorCode.MESSAGE_SERIALIZE_FAILED);
  }

  record SamplePayload(String docId, String op) {}
}
