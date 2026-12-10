/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.wxcount.common.misc.NanoIdGenerator;
import com.wxcount.framework.tenant.TenantContext;
import java.time.Instant;
import tools.jackson.databind.JsonNode;

public record EventEnvelope(
    @JsonProperty("event_id") String eventId,
    @JsonProperty("type") String type,
    @JsonProperty("tenant") String tenant,
    @JsonProperty("occurred_at") Instant occurredAt,
    @JsonProperty("payload") JsonNode payload) {}
