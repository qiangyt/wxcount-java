/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import com.wxcount.common.json.JacksonHelper;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("EventEnvelope wire format contract tests")
class EventEnvelopeTest {

  @Test
  @DisplayName("serialized JSON should use snake_case wire field names and ISO-8601 occurred_at")
  void serializesWithSnakeCaseWireFieldNames() {
    var occurredAt = Instant.parse("2026-09-27T08:30:00Z");
    var payload = JacksonHelper.readTree("{\"orderId\":\"o-1\"}");
    var envelope = new EventEnvelope("evt-id-1", "order.paid", "guolian", occurredAt, payload);

    String json = JacksonHelper.str(envelope);

    assertThat(json)
        .contains("\"event_id\":\"evt-id-1\"")
        .contains("\"type\":\"order.paid\"")
        .contains("\"tenant\":\"guolian\"")
        .contains("\"occurred_at\":\"2026-09-27T08:30:00Z\"")
        .contains("\"payload\":");

    assertThat(Instant.parse(JacksonHelper.readTree(json).get("occurred_at").asString()))
        .isEqualTo(occurredAt);
  }

  @Test
  @DisplayName("envelope should round-trip through JSON (subscriber bridge deserialization)")
  void roundTripsThroughJson() {
    var envelope =
        new EventEnvelope(
            "evt-id-2",
            "user.registered",
            "guolian",
            Instant.parse("2026-09-27T09:00:00Z"),
            JacksonHelper.readTree("{\"userCode\":\"u-1\",\"email\":\"a@b.c\"}"));

    String json = JacksonHelper.str(envelope);
    EventEnvelope parsed = JacksonHelper.from(json, EventEnvelope.class);

    assertThat(parsed).isEqualTo(envelope);
  }
}
