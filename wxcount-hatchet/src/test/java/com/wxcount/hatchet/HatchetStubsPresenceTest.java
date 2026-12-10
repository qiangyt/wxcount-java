/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.hatchet.dispatcher.DispatcherGrpc;
import com.hatchet.dispatcher.DispatcherProto;
import com.hatchet.events.EventsProto;
import com.hatchet.events.EventsServiceGrpc;
import com.hatchet.v1.dispatcher.V1DispatcherGrpc;
import com.hatchet.v1.dispatcher.V1DispatcherProto;
import com.hatchet.v1.shared.condition.ConditionProto;
import com.hatchet.v1.shared.trigger.TriggerProto;
import com.hatchet.v1.workflows.AdminServiceGrpc;
import com.hatchet.v1.workflows.V1WorkflowsProto;
import com.hatchet.workflows.WorkflowServiceGrpc;
import com.hatchet.workflows.WorkflowsProto;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HatchetStubsPresenceTest {

  @Test
  void dispatcherGrpcStub_shouldBeGenerated() {
    assertThat(DispatcherGrpc.class).isNotNull();
    assertThat(DispatcherGrpc.class.getPackageName()).isEqualTo("com.hatchet.dispatcher");
    assertThat(DispatcherProto.class).isNotNull();
  }

  @Test
  void eventsServiceGrpcStub_shouldBeGenerated() {
    assertThat(EventsServiceGrpc.class).isNotNull();
    assertThat(EventsServiceGrpc.class.getPackageName()).isEqualTo("com.hatchet.events");
    assertThat(EventsProto.class).isNotNull();
  }

  @Test
  void workflowServiceGrpcStub_shouldBeGenerated() {
    assertThat(WorkflowServiceGrpc.class).isNotNull();
    assertThat(WorkflowServiceGrpc.class.getPackageName()).isEqualTo("com.hatchet.workflows");
    assertThat(WorkflowsProto.class).isNotNull();
  }

  @Test
  void v1AdminServiceGrpcStub_shouldBeGenerated() {
    assertThat(AdminServiceGrpc.class).isNotNull();
    assertThat(AdminServiceGrpc.class.getPackageName()).isEqualTo("com.hatchet.v1.workflows");
    assertThat(V1WorkflowsProto.class).isNotNull();
  }

  @Test
  void v1DispatcherGrpcStub_shouldBeGenerated() {
    assertThat(V1DispatcherGrpc.class).isNotNull();
    assertThat(V1DispatcherGrpc.class.getPackageName()).isEqualTo("com.hatchet.v1.dispatcher");
    assertThat(V1DispatcherProto.class).isNotNull();
  }

  @Test
  void v1SharedProtos_shouldBeGenerated() {
    assertThat(ConditionProto.class).isNotNull();
    assertThat(ConditionProto.class.getPackageName()).isEqualTo("com.hatchet.v1.shared.condition");
    assertThat(TriggerProto.class).isNotNull();
    assertThat(TriggerProto.class.getPackageName()).isEqualTo("com.hatchet.v1.shared.trigger");
  }
}
