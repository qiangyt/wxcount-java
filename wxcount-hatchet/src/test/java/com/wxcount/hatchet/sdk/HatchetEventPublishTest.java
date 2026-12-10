/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.hatchet.events.EventsProto.Event;
import com.hatchet.events.EventsProto.PushEventRequest;
import com.hatchet.events.EventsServiceGrpc.EventsServiceImplBase;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HatchetEventPublishTest {

  private Server server;
  private FakeEventsService service;
  private EventPublisher publisher;

  @BeforeEach
  void setUp() throws IOException {
    service = new FakeEventsService();
    server =
        InProcessServerBuilder.forName("event-publish-test")
            .addService(service)
            .directExecutor()
            .build()
            .start();
    publisher =
        new EventPublisher(
            com.hatchet.events.EventsServiceGrpc.newBlockingStub(
                InProcessChannelBuilder.forName("event-publish-test").directExecutor().build()));
  }

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.shutdownNow();
    }
  }

  @Test
  void publish_simplePojo_shouldSendKeyAndJsonPayload() {
    publisher.publish("knowledge.published", new SamplePayload("doc-123", "tenant-a"));

    assertThat(service.captured).hasSize(1);
    PushEventRequest req = service.captured.get(0);
    assertThat(req.getKey()).isEqualTo("knowledge.published");
    assertThat(req.getPayload()).contains("\"docId\":\"doc-123\"");
    assertThat(req.getPayload()).contains("\"tenantCode\":\"tenant-a\"");
    assertThat(req.hasEventTimestamp()).isTrue();
  }

  @Test
  void publish_engineReturnsEventId_shouldReturnId() {
    service.nextEventId = "evt-abc-001";

    String eventId = publisher.publish("user.created", new SamplePayload("u1", "t1"));

    assertThat(eventId).isEqualTo("evt-abc-001");
  }

  @Test
  void publish_nullKey_shouldThrow() {
    assertThatThrownBy(() -> publisher.publish(null, new SamplePayload("x", "y")))
        .isInstanceOf(HatchetArgumentException.class);
    assertThat(service.captured).isEmpty();
  }

  @Test
  void publish_blankKey_shouldThrow() {
    assertThatThrownBy(() -> publisher.publish("  ", new SamplePayload("x", "y")))
        .isInstanceOf(HatchetArgumentException.class);
    assertThat(service.captured).isEmpty();
  }

  @Test
  void publish_nullPayload_shouldThrow() {
    assertThatThrownBy(() -> publisher.publish("key", null))
        .isInstanceOf(HatchetArgumentException.class);
    assertThat(service.captured).isEmpty();
  }

  @Test
  void publish_cyclicPojo_shouldThrowMappingExceptionWithoutRpc() {
    assertThatThrownBy(() -> publisher.publish("bad", new CyclicPayload()))
        .isInstanceOf(HatchetMappingException.class);
    assertThat(service.captured).isEmpty();
  }

  static final class SamplePayload {
    private final String docId;
    private final String tenantCode;

    SamplePayload(String docId, String tenantCode) {
      this.docId = docId;
      this.tenantCode = tenantCode;
    }

    public String getDocId() {
      return docId;
    }

    public String getTenantCode() {
      return tenantCode;
    }
  }

  static final class CyclicPayload {
    private CyclicPayload self = this;

    public CyclicPayload getSelf() {
      return self;
    }
  }

  static final class FakeEventsService extends EventsServiceImplBase {
    final List<PushEventRequest> captured = new ArrayList<>();
    String nextEventId = "evt-default";

    @Override
    public void push(PushEventRequest request, StreamObserver<Event> responseObserver) {
      captured.add(request);
      responseObserver.onNext(Event.newBuilder().setEventId(nextEventId).build());
      responseObserver.onCompleted();
    }
  }
}
