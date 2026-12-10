/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.Action;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.PojoStructMapper;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.Workflow;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowDispatcherTest {

  private final PojoStructMapper mapper = new PojoStructMapper();

  private StepContext newCtx(String actionId, String runId, String taskRunId, String payload) {
    return new StepContext(
        new Action(actionId, runId, taskRunId, payload), mapper, new HashMap<>(), new HashMap<>());
  }

  @Test
  void dispatch_singleBean_singleStep_shouldInvokeBeanMethod() {
    AtomicReference<String> capturedRunId = new AtomicReference<>();
    SampleWorkflow bean = new SampleWorkflow();
    bean.setHandler(ctx -> capturedRunId.set(ctx.runId()));

    WorkflowDispatcher dispatcher = new WorkflowDispatcher(List.of(bean));
    StepContext ctx = newCtx(SampleWorkflow.ACTION_ID, "run-x", "task-x", "{}");

    dispatcher.dispatch(ctx);

    assertThat(capturedRunId.get()).isEqualTo("run-x");
  }

  @Test
  void dispatch_multipleBeans_routesByActionId() {
    AtomicReference<String> routedTo = new AtomicReference<>();
    SampleWorkflow beanA = new SampleWorkflow();
    beanA.setHandler(ctx -> routedTo.set("A"));
    OtherWorkflow beanB = new OtherWorkflow();
    beanB.setHandler(ctx -> routedTo.set("B"));

    WorkflowDispatcher dispatcher = new WorkflowDispatcher(List.of(beanA, beanB));

    dispatcher.dispatch(newCtx(SampleWorkflow.ACTION_ID, "run-1", "task-1", "{}"));
    assertThat(routedTo.get()).isEqualTo("A");

    dispatcher.dispatch(newCtx(OtherWorkflow.ACTION_ID, "run-2", "task-2", "{}"));
    assertThat(routedTo.get()).isEqualTo("B");
  }

  @Test
  void actionIds_shouldReturnAllRegisteredActionIds() {
    WorkflowDispatcher dispatcher =
        new WorkflowDispatcher(List.of(new SampleWorkflow(), new OtherWorkflow()));

    assertThat(dispatcher.actionIds())
        .containsExactlyInAnyOrder(SampleWorkflow.ACTION_ID, OtherWorkflow.ACTION_ID);
  }

  @Test
  void constructor_beanWithoutWorkflowAnnotation_shouldThrow() {
    NotAWorkflowBean bean = new NotAWorkflowBean();

    assertThatThrownBy(() -> new WorkflowDispatcher(List.of(bean)))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("@Workflow");
  }

  @Test
  void constructor_nullBeanList_shouldThrow() {
    assertThatThrownBy(() -> new WorkflowDispatcher(null))
        .isInstanceOf(HatchetArgumentException.class);
  }

  @Test
  void constructor_duplicateActionIdAcrossBeans_shouldThrow() {
    SampleWorkflow beanA = new SampleWorkflow();
    SampleWorkflow beanB = new SampleWorkflow();

    assertThatThrownBy(() -> new WorkflowDispatcher(List.of(beanA, beanB)))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining(SampleWorkflow.ACTION_ID);
  }

  @Test
  void dispatch_unknownActionId_shouldThrow() {
    WorkflowDispatcher dispatcher = new WorkflowDispatcher(List.of(new SampleWorkflow()));
    StepContext unknown = newCtx("not-registered-action", "run-1", "task-1", "{}");

    assertThatThrownBy(() -> dispatcher.dispatch(unknown))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("not-registered-action");
  }

  @Workflow(name = "sample-workflow", version = "v1")
  static class SampleWorkflow {

    public static final String ACTION_ID = "sample:step";

    private Consumer<StepContext> handler = ctx -> {};

    @Step(actionId = ACTION_ID, order = 1)
    public void handle(StepContext ctx) {
      handler.accept(ctx);
    }

    void setHandler(Consumer<StepContext> handler) {
      this.handler = handler;
    }
  }

  @Workflow(name = "other-workflow", version = "v1")
  static class OtherWorkflow {

    public static final String ACTION_ID = "other:step";

    private Consumer<StepContext> handler = ctx -> {};

    @Step(actionId = ACTION_ID, order = 1)
    public void handle(StepContext ctx) {
      handler.accept(ctx);
    }

    void setHandler(Consumer<StepContext> handler) {
      this.handler = handler;
    }
  }

  static class NotAWorkflowBean {

    @Step(actionId = "x:y", order = 1)
    public void handle(StepContext ctx) {}
  }

  @Workflow(name = "bad-signature-workflow", version = "v1")
  static class BadSignatureWorkflow {

    @Step(actionId = "bad:step", order = 1)
    public int wrong(StepContext ctx) {
      return 0;
    }
  }
}
