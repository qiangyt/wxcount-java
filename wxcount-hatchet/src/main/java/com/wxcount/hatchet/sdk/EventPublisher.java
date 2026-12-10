/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.google.protobuf.Timestamp;
import com.hatchet.events.EventsProto.PushEventRequest;
import com.hatchet.events.EventsServiceGrpc.EventsServiceBlockingStub;
import java.time.Instant;

public final class EventPublisher {

  private final EventsServiceBlockingStub stub;
  private final PojoStructMapper mapper;

  public EventPublisher(EventsServiceBlockingStub stub) {
    this(stub, new PojoStructMapper());
  }

  public EventPublisher(EventsServiceBlockingStub stub, PojoStructMapper mapper) {
    if (stub == null) {
      throw new HatchetArgumentException("stub must not be null");
    }
    if (mapper == null) {
      throw new HatchetArgumentException("mapper must not be null");
    }
    this.stub = stub;
    this.mapper = mapper;
  }

  @SuppressWarnings("PMD.AvoidCatchingGenericException")
  public String publish(String key, Object payload) {
    if (key == null || key.isBlank()) {
      throw new HatchetArgumentException("key must not be null or blank");
    }
    if (payload == null) {
      throw new HatchetArgumentException("payload must not be null");
    }
    String json = mapper.toJson(payload);
    Instant now = Instant.now();
    Timestamp ts =
        Timestamp.newBuilder().setSeconds(now.getEpochSecond()).setNanos(now.getNano()).build();
    PushEventRequest request =
        PushEventRequest.newBuilder().setKey(key).setPayload(json).setEventTimestamp(ts).build();
    try {
      return stub.push(request).getEventId();
    } catch (RuntimeException e) {
      throw new HatchetRpcException("publish event '" + key + "' failed", e);
    }
  }
}
