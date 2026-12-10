/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.hatchet.v1.shared.condition.ConditionProto;
import com.hatchet.v1.workflows.AdminServiceGrpc;
import com.hatchet.v1.workflows.AdminServiceGrpc.AdminServiceImplBase;
import com.hatchet.v1.workflows.V1WorkflowsProto.CreateWorkflowVersionRequest;
import com.hatchet.v1.workflows.V1WorkflowsProto.CreateWorkflowVersionResponse;
import com.hatchet.workflows.WorkflowServiceGrpc;
import com.hatchet.workflows.WorkflowServiceGrpc.WorkflowServiceImplBase;
import com.hatchet.workflows.WorkflowsProto.PutWorkflowRequest;
import com.hatchet.workflows.WorkflowsProto.WorkflowVersion;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowRegistrarTest {

  private Server server;
  private FakeEngine fakeEngine;
  private HatchetClient client;

  @BeforeEach
  void setUp() throws IOException {
    fakeEngine = new FakeEngine();
    String serverName = InProcessServerBuilder.generateName();
    server =
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(fakeEngine.workflowService)
            .addService(fakeEngine.adminService)
            .build()
            .start();
    client =
        new HatchetClient(
            WorkflowServiceGrpc.newBlockingV2Stub(
                InProcessChannelBuilder.forName(serverName).directExecutor().build()),
            AdminServiceGrpc.newBlockingV2Stub(
                InProcessChannelBuilder.forName(serverName).directExecutor().build()),
            new PojoStructMapper());
  }

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.shutdownNow();
    }
  }

  @Test
  void registerWorkflow_singleStep_shouldCallPutWorkflowWithOneRootTask() {
    client.registerWorkflow(SingleStepWorkflow.class);

    assertThat(fakeEngine.capturedRequests).hasSize(1);
    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.getName()).isEqualTo("single-step");
    assertThat(request.getVersion()).isEqualTo("v1");
    assertThat(request.getTasksList()).hasSize(1);
    assertThat(request.getTasks(0).getReadableId()).isEqualTo("single");
    assertThat(request.getTasks(0).getAction()).isEqualTo("wf:single");
    assertThat(request.getTasks(0).getParentsList()).isEmpty();
  }

  @Test
  void registerWorkflow_dagWorkflow_shouldTranslateThreeTasksWithParents() {
    client.registerWorkflow(DagWorkflow.class);

    assertThat(fakeEngine.capturedRequests).hasSize(1);
    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.getTasksList()).hasSize(3);

    assertThat(request.getTasks(0).getReadableId()).isEqualTo("root");
    assertThat(request.getTasks(0).getParentsList()).isEmpty();

    assertThat(request.getTasks(1).getReadableId()).isEqualTo("A");
    assertThat(request.getTasks(1).getParentsList()).containsExactly("root");

    assertThat(request.getTasks(2).getReadableId()).isEqualTo("B");
    assertThat(request.getTasks(2).getParentsList()).containsExactly("A");
  }

  @Test
  void registerWorkflow_calledTwice_shouldSendEquivalentRequests() {
    client.registerWorkflow(SingleStepWorkflow.class);
    client.registerWorkflow(SingleStepWorkflow.class);

    assertThat(fakeEngine.capturedRequests).hasSize(2);

    assertThat(fakeEngine.capturedRequests.get(0)).isEqualTo(fakeEngine.capturedRequests.get(1));
  }

  @Test
  void registerWorkflow_noWorkflowAnnotation_shouldThrowHatchetArgumentException() {
    assertThatThrownBy(() -> client.registerWorkflow(NoAnnotationClass.class))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("@Workflow");
  }

  @Test
  void registerWorkflow_emptyParents_shouldHaveEmptyParentsList() {
    client.registerWorkflow(SingleStepWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.getTasks(0).getParentsList()).isEmpty();
  }

  @Test
  void registerWorkflow_withOnFailureStep_shouldIncludeOnFailureJob() {
    client.registerWorkflow(OnFailureWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.hasOnFailureTask()).isTrue();
    assertThat(request.getOnFailureTask().getReadableId()).isEqualTo("cleanup");
    assertThat(request.getOnFailureTask().getAction()).isEqualTo("wf:cleanup");

    assertThat(request.getTasksList()).noneMatch(task -> "cleanup".equals(task.getReadableId()));
    assertThat(request.getTasksList()).hasSize(1);
    assertThat(request.getTasks(0).getReadableId()).isEqualTo("main");
  }

  @Test
  void registerWorkflow_withCronAndEvents_shouldIncludeTriggers() {
    client.registerWorkflow(CronEventWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.getCronTriggersList()).containsExactly("0 0 0 * * *");
    assertThat(request.getEventTriggersList()).containsExactly("event1");
  }

  @Test
  void registerWorkflow_withSkipIfAndCancelIf_shouldAttachTaskConditions() {
    client.registerWorkflow(ConditionsWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.getTasksList()).hasSize(2);

    assertThat(request.getTasks(0).getReadableId()).isEqualTo("root");
    assertThat(request.getTasks(0).hasConditions()).isFalse();

    var conditional = request.getTasks(1);
    assertThat(conditional.getReadableId()).isEqualTo("conditional");
    assertThat(conditional.hasConditions()).isTrue();
    assertThat(conditional.getConditions().getParentOverrideConditionsList()).hasSize(2);

    var skip = conditional.getConditions().getParentOverrideConditions(0);
    assertThat(skip.getParentReadableId()).isEqualTo("root");
    assertThat(skip.getBase().getAction()).isEqualTo(ConditionProto.Action.SKIP);
    assertThat(skip.getBase().getExpression()).isEqualTo("output.skip == true");

    var cancel = conditional.getConditions().getParentOverrideConditions(1);
    assertThat(cancel.getParentReadableId()).isEqualTo("root");
    assertThat(cancel.getBase().getAction()).isEqualTo(ConditionProto.Action.CANCEL);
    assertThat(cancel.getBase().getExpression()).isEqualTo("output.status == 'ERROR'");
  }

  @Test
  void registerWorkflow_duplicateActionId_shouldThrow() {
    assertThatThrownBy(() -> client.registerWorkflow(DuplicateActionIdWorkflow.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("duplicate actionId 'wf:dup'")
        .hasMessageContaining("DuplicateActionIdWorkflow");
  }

  @Test
  void registerWorkflow_invalidReadableId_shouldThrow() {
    assertThatThrownBy(() -> client.registerWorkflow(InvalidReadableIdWorkflow.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("invalid readableId 'wf:bad:id'")
        .hasMessageContaining("on step 'wf:bad:id'")
        .hasMessageContaining("must match ^[a-zA-Z0-9._-]+$")
        .hasMessageContaining("InvalidReadableIdWorkflow");
  }

  @Test
  void registerWorkflow_withExplicitPriority_shouldSetDefaultPriority() {
    client.registerWorkflow(PriorityWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.hasDefaultPriority()).isTrue();
    assertThat(request.getDefaultPriority()).isEqualTo(5);
  }

  @Test
  void registerWorkflow_withoutPriority_shouldOmitDefaultPriority() {
    client.registerWorkflow(SingleStepWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.hasDefaultPriority()).isFalse();
  }

  @Test
  void registerWorkflow_durableStep_shouldSetIsDurableTrue() {
    client.registerWorkflow(SingleDurableWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.getTasksList()).hasSize(1);
    assertThat(request.getTasks(0).getIsDurable()).isTrue();
    assertThat(request.getTasks(0).getReadableId()).isEqualTo("durable");
    assertThat(request.getTasks(0).getAction()).isEqualTo("wf:durable");
  }

  @Test
  void registerWorkflow_durableStepDefaultTimeout_shouldUse24h() {
    client.registerWorkflow(SingleDurableWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.getTasks(0).getTimeout()).isEqualTo("24h");
  }

  @Test
  void registerWorkflow_durableStepExplicitTimeout_shouldUseDurableTaskTimeout() {
    client.registerWorkflow(ExplicitTimeoutDurableWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.getTasks(0).getTimeout()).isEqualTo("48h");
  }

  @Test
  void registerWorkflow_durableStepWithTimeoutAnnotation_shouldPreferTimeoutAnnotation() {
    client.registerWorkflow(DurableWithTimeoutAnnotationWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.getTasks(0).getTimeout()).isEqualTo("10m");
  }

  @Test
  void registerWorkflow_mixedStepAndDurableTask_shouldTranslateBoth() {
    client.registerWorkflow(MixedWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.getTasksList()).hasSize(2);

    var regularStep =
        request.getTasksList().stream()
            .filter(t -> "regular".equals(t.getReadableId()))
            .findFirst()
            .orElseThrow();
    assertThat(regularStep.getIsDurable()).isFalse();

    var durableStep =
        request.getTasksList().stream()
            .filter(t -> "durable".equals(t.getReadableId()))
            .findFirst()
            .orElseThrow();
    assertThat(durableStep.getIsDurable()).isTrue();
  }

  @Test
  void registerWorkflow_crossTypeDuplicateActionId_shouldThrow() {
    assertThatThrownBy(() -> client.registerWorkflow(CrossTypeDuplicateActionIdWorkflow.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("duplicate actionId 'wf:dup'")
        .hasMessageContaining("CrossTypeDuplicateActionIdWorkflow");
  }

  @Test
  void registerWorkflow_durableStepWithConditions_shouldAttachTaskConditions() {
    client.registerWorkflow(DurableConditionsWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.getTasksList()).hasSize(2);

    var durable = request.getTasks(0);
    assertThat(durable.getReadableId()).isEqualTo("durable-conditional");
    assertThat(durable.getIsDurable()).isTrue();
    assertThat(durable.hasConditions()).isTrue();
    assertThat(durable.getConditions().getParentOverrideConditionsList()).hasSize(2);

    var root = request.getTasks(1);
    assertThat(root.getReadableId()).isEqualTo("root");
    assertThat(root.hasConditions()).isFalse();

    var skip = durable.getConditions().getParentOverrideConditions(0);
    assertThat(skip.getParentReadableId()).isEqualTo("root");
    assertThat(skip.getBase().getAction()).isEqualTo(ConditionProto.Action.SKIP);
    assertThat(skip.getBase().getExpression()).isEqualTo("output.skip == true");

    var cancel = durable.getConditions().getParentOverrideConditions(1);
    assertThat(cancel.getParentReadableId()).isEqualTo("root");
    assertThat(cancel.getBase().getAction()).isEqualTo(ConditionProto.Action.CANCEL);
    assertThat(cancel.getBase().getExpression()).isEqualTo("output.status == 'ERROR'");
  }

  @Test
  void registerWorkflow_mixedCnfConditions_shouldSplitThreeWays() {
    client.registerWorkflow(MixedCnfWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.getTasksList()).hasSize(2);

    assertThat(request.getTasks(0).getReadableId()).isEqualTo("root");
    assertThat(request.getTasks(0).hasConditions()).isFalse();

    var mixed = request.getTasks(1);
    assertThat(mixed.getReadableId()).isEqualTo("mixed-cnf");
    assertThat(mixed.hasConditions()).isTrue();
    assertThat(mixed.getConditions().getParentOverrideConditionsList()).hasSize(1);
    assertThat(mixed.getConditions().getSleepConditionsList()).hasSize(1);
    assertThat(mixed.getConditions().getUserEventConditionsList()).hasSize(1);

    var parent = mixed.getConditions().getParentOverrideConditions(0);
    assertThat(parent.getParentReadableId()).isEqualTo("root");
    assertThat(parent.getBase().getAction()).isEqualTo(ConditionProto.Action.SKIP);
    assertThat(parent.getBase().getOrGroupId()).isEqualTo(engineGroupId("g1"));
    assertThat(parent.getBase().getExpression()).isEqualTo("output.skip == true");

    var sleep = mixed.getConditions().getSleepConditions(0);
    assertThat(sleep.getSleepFor()).isEqualTo("5m");
    assertThat(sleep.getBase().getOrGroupId()).isEqualTo(engineGroupId("g2"));
    assertThat(sleep.getBase().getAction()).isEqualTo(ConditionProto.Action.QUEUE);

    var event = mixed.getConditions().getUserEventConditions(0);
    assertThat(event.getUserEventKey()).isEqualTo("user:approve");
    assertThat(event.getBase().getOrGroupId()).isEqualTo(engineGroupId("g2"));
    assertThat(event.getBase().getAction()).isEqualTo(ConditionProto.Action.QUEUE);
    assertThat(event.hasEventScope()).isFalse();

    assertThat(sleep.getBase().getOrGroupId()).isEqualTo(event.getBase().getOrGroupId());
    assertThat(parent.getBase().getOrGroupId()).isNotEqualTo(sleep.getBase().getOrGroupId());
    assertThat(UUID.fromString(parent.getBase().getOrGroupId())).isNotNull();
  }

  @Test
  void registerWorkflow_groupActionInheritance_sleepInheritsSkipAction() {
    client.registerWorkflow(GroupActionInheritanceWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.getTasksList()).hasSize(2);

    var conditional = request.getTasks(1);
    assertThat(conditional.getReadableId()).isEqualTo("conditional");
    assertThat(conditional.hasConditions()).isTrue();

    var parent = conditional.getConditions().getParentOverrideConditions(0);
    assertThat(parent.getBase().getOrGroupId()).isEqualTo(engineGroupId("g1"));
    assertThat(parent.getBase().getAction()).isEqualTo(ConditionProto.Action.SKIP);

    var sleep = conditional.getConditions().getSleepConditions(0);
    assertThat(sleep.getBase().getOrGroupId()).isEqualTo(engineGroupId("g1"));
    assertThat(sleep.getBase().getAction()).isEqualTo(ConditionProto.Action.SKIP);
  }

  @Test
  void registerWorkflow_emptyOrGroupId_shouldAssignAutoGroupId() {
    client.registerWorkflow(AutoGroupIdWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.getTasksList()).hasSize(2);

    var conditional = request.getTasks(1);
    assertThat(conditional.getReadableId()).isEqualTo("conditional");
    assertThat(conditional.hasConditions()).isTrue();
    assertThat(conditional.getConditions().getParentOverrideConditionsList()).hasSize(1);

    var parent = conditional.getConditions().getParentOverrideConditions(0);
    assertThat(parent.getParentReadableId()).isEqualTo("root");
    assertThat(parent.getBase().getOrGroupId()).isEqualTo(engineGroupId("__auto-1"));
    assertThat(parent.getBase().getReadableDataKey()).isEqualTo("root:skip");
    assertThat(parent.getBase().getAction()).isEqualTo(ConditionProto.Action.SKIP);
  }

  @Test
  void registerWorkflow_noConditions_shouldNotSetConditions() {
    client.registerWorkflow(SingleStepWorkflow.class);

    CreateWorkflowVersionRequest request = fakeEngine.capturedRequests.get(0);
    assertThat(request.getTasksList()).hasSize(1);
    assertThat(request.getTasks(0).hasConditions()).isFalse();
  }

  private static String engineGroupId(String logicalGroupId) {
    return UUID.nameUUIDFromBytes(logicalGroupId.getBytes(StandardCharsets.UTF_8)).toString();
  }

  @Workflow(name = "single-step", version = "v1")
  static final class SingleStepWorkflow {

    @Step(actionId = "wf:single", order = 1, readableId = "single")
    public void single(StepContext ctx) {}
  }

  @Workflow(name = "dag-workflow", version = "v1")
  static final class DagWorkflow {

    @Step(actionId = "wf:root", order = 1, readableId = "root")
    public void root(StepContext ctx) {}

    @Step(
        actionId = "wf:A",
        order = 2,
        parents = {"root"},
        readableId = "A")
    public void stepA(StepContext ctx) {}

    @Step(
        actionId = "wf:B",
        order = 3,
        parents = {"A"},
        readableId = "B")
    public void stepB(StepContext ctx) {}
  }

  @Workflow(name = "on-failure-workflow", version = "v1", onFailureStep = "cleanup")
  static final class OnFailureWorkflow {

    @Step(actionId = "wf:main", order = 1, readableId = "main")
    public void main(StepContext ctx) {}

    @Step(actionId = "wf:cleanup", order = 2, readableId = "cleanup")
    public void cleanup(StepContext ctx) {}
  }

  @Workflow(
      name = "cron-event-workflow",
      version = "v1",
      cron = "0 0 0 * * *",
      events = {"event1"})
  static final class CronEventWorkflow {

    @Step(actionId = "wf:main", order = 1, readableId = "main")
    public void main(StepContext ctx) {}
  }

  @Workflow(name = "conditions-workflow", version = "v1")
  static final class ConditionsWorkflow {

    @Step(actionId = "wf:root", order = 1, readableId = "root")
    public void root(StepContext ctx) {}

    @Step(
        actionId = "wf:conditional",
        order = 2,
        parents = {"root"},
        readableId = "conditional")
    @SkipIf(parent = "root", expr = "output.skip == true")
    @CancelIf(parent = "root", expr = "output.status == 'ERROR'")
    public void conditional(StepContext ctx) {}
  }

  static final class NoAnnotationClass {}

  @Workflow(name = "dup-action-id-workflow", version = "v1")
  static final class DuplicateActionIdWorkflow {

    @Step(actionId = "wf:dup", order = 1, readableId = "first")
    public void first(StepContext ctx) {}

    @Step(actionId = "wf:dup", order = 2, readableId = "second")
    public void second(StepContext ctx) {}
  }

  @Workflow(name = "invalid-readable-id-workflow", version = "v1")
  static final class InvalidReadableIdWorkflow {

    @Step(actionId = "wf:bad:id", order = 1)
    public void bad(StepContext ctx) {}
  }

  @Workflow(name = "priority-workflow", version = "v1")
  @Priority(5)
  static final class PriorityWorkflow {

    @Step(actionId = "wf:main", order = 1, readableId = "main")
    public void main(StepContext ctx) {}
  }

  @Workflow(name = "single-durable", version = "v1")
  static final class SingleDurableWorkflow {

    @DurableTask(actionId = "wf:durable", readableId = "durable")
    public void durable(DurableContext ctx) {}
  }

  @Workflow(name = "explicit-timeout-durable", version = "v1")
  static final class ExplicitTimeoutDurableWorkflow {

    @DurableTask(actionId = "wf:durable", readableId = "durable", timeout = "48h")
    public void durable(DurableContext ctx) {}
  }

  @Workflow(name = "durable-with-timeout-annotation", version = "v1")
  static final class DurableWithTimeoutAnnotationWorkflow {

    @DurableTask(actionId = "wf:durable", readableId = "durable")
    @Timeout(duration = "10m")
    public void durable(DurableContext ctx) {}
  }

  @Workflow(name = "mixed-workflow", version = "v1")
  static final class MixedWorkflow {

    @Step(actionId = "wf:regular", order = 1, readableId = "regular")
    public void regular(StepContext ctx) {}

    @DurableTask(actionId = "wf:durable", readableId = "durable")
    public void durable(DurableContext ctx) {}
  }

  @Workflow(name = "cross-type-dup", version = "v1")
  static final class CrossTypeDuplicateActionIdWorkflow {

    @Step(actionId = "wf:dup", order = 1, readableId = "step")
    public void step(StepContext ctx) {}

    @DurableTask(actionId = "wf:dup", readableId = "durable")
    public void durable(DurableContext ctx) {}
  }

  @Workflow(name = "durable-conditions", version = "v1")
  static final class DurableConditionsWorkflow {

    @Step(actionId = "wf:root", order = 1, readableId = "root")
    public void root(StepContext ctx) {}

    @DurableTask(
        actionId = "wf:durable-conditional",
        readableId = "durable-conditional",
        parents = {"root"})
    @SkipIf(parent = "root", expr = "output.skip == true")
    @CancelIf(parent = "root", expr = "output.status == 'ERROR'")
    public void durableConditional(DurableContext ctx) {}
  }

  @Workflow(name = "mixed-cnf", version = "v1")
  static final class MixedCnfWorkflow {

    @Step(actionId = "wf:root", order = 1, readableId = "root")
    public void root(StepContext ctx) {}

    @Step(
        actionId = "wf:mixed-cnf",
        order = 2,
        parents = {"root"},
        readableId = "mixed-cnf")
    @SkipIf(parent = "root", expr = "output.skip == true", orGroupId = "g1")
    @SleepCondition(duration = "5m", orGroupId = "g2")
    @UserEventCondition(eventKey = "user:approve", orGroupId = "g2")
    public void mixedCnf(StepContext ctx) {}
  }

  @Workflow(name = "group-action-inheritance", version = "v1")
  static final class GroupActionInheritanceWorkflow {

    @Step(actionId = "wf:root", order = 1, readableId = "root")
    public void root(StepContext ctx) {}

    @Step(
        actionId = "wf:conditional",
        order = 2,
        parents = {"root"},
        readableId = "conditional")
    @SkipIf(parent = "root", expr = "output.skip == true", orGroupId = "g1")
    @SleepCondition(duration = "10m", orGroupId = "g1")
    public void conditional(StepContext ctx) {}
  }

  @Workflow(name = "auto-group-id", version = "v1")
  static final class AutoGroupIdWorkflow {

    @Step(actionId = "wf:root", order = 1, readableId = "root")
    public void root(StepContext ctx) {}

    @Step(
        actionId = "wf:conditional",
        order = 2,
        parents = {"root"},
        readableId = "conditional")
    @SkipIf(parent = "root", expr = "output.skip == true")
    public void conditional(StepContext ctx) {}
  }

  final class FakeEngine {
    final WorkflowServiceImpl workflowService = new WorkflowServiceImpl();
    final AdminServiceImpl adminService = new AdminServiceImpl();
    final List<CreateWorkflowVersionRequest> capturedRequests = new ArrayList<>();
  }

  final class WorkflowServiceImpl extends WorkflowServiceImplBase {
    @Override
    public void putWorkflow(PutWorkflowRequest request, StreamObserver<WorkflowVersion> resp) {
      resp.onNext(WorkflowVersion.newBuilder().setId("noop").build());
      resp.onCompleted();
    }
  }

  final class AdminServiceImpl extends AdminServiceImplBase {
    @Override
    public void putWorkflow(
        CreateWorkflowVersionRequest request,
        StreamObserver<CreateWorkflowVersionResponse> responseObserver) {
      fakeEngine.capturedRequests.add(request);
      responseObserver.onNext(
          CreateWorkflowVersionResponse.newBuilder()
              .setId("version-001")
              .setWorkflowId("wf-001")
              .build());
      responseObserver.onCompleted();
    }
  }
}
