/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.Action;
import com.wxcount.hatchet.sdk.DurableContext;
import com.wxcount.hatchet.sdk.DurableTask;
import com.wxcount.hatchet.sdk.DurableWaitChannel;
import com.wxcount.hatchet.sdk.EvictionPolicy;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.PojoStructMapper;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.WaitCondition;
import com.wxcount.hatchet.sdk.WaitResult;
import com.wxcount.hatchet.sdk.Workflow;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DurableDispatcherTest {

  private final PojoStructMapper mapper = new PojoStructMapper();

  private DurableContext newCtx(String actionId, String runId, String taskRunId, String payload) {
    StepContext stepCtx =
        new StepContext(
            new Action(actionId, runId, taskRunId, payload),
            mapper,
            new HashMap<>(),
            new HashMap<>());
    return new DurableContext(stepCtx, new FakeWaitChannel(), false);
  }

  @Test
  void dispatch_singleBean_singleDurableTask_shouldInvokeBeanMethod() {
    AtomicReference<String> capturedRunId = new AtomicReference<>();
    SampleDurableWorkflow bean = new SampleDurableWorkflow();
    bean.setHandler(ctx -> capturedRunId.set(ctx.runId()));

    DurableDispatcher dispatcher = new DurableDispatcher(List.of(bean));
    DurableContext ctx = newCtx(SampleDurableWorkflow.ACTION_ID, "run-x", "task-x", "{}");

    dispatcher.dispatch(ctx);

    assertThat(capturedRunId.get()).isEqualTo("run-x");
  }

  @Test
  void dispatch_multipleBeans_routesByActionId() {
    AtomicReference<String> routedTo = new AtomicReference<>();
    SampleDurableWorkflow beanA = new SampleDurableWorkflow();
    beanA.setHandler(ctx -> routedTo.set("A"));
    OtherDurableWorkflow beanB = new OtherDurableWorkflow();
    beanB.setHandler(ctx -> routedTo.set("B"));

    DurableDispatcher dispatcher = new DurableDispatcher(List.of(beanA, beanB));

    dispatcher.dispatch(newCtx(SampleDurableWorkflow.ACTION_ID, "run-1", "task-1", "{}"));
    assertThat(routedTo.get()).isEqualTo("A");

    dispatcher.dispatch(newCtx(OtherDurableWorkflow.ACTION_ID, "run-2", "task-2", "{}"));
    assertThat(routedTo.get()).isEqualTo("B");
  }

  @Test
  void dispatchWithResult_shouldReturnBeanMethodOutput() {
    SampleDurableWorkflow bean = new SampleDurableWorkflow();
    bean.setHandler(ctx -> {});

    DurableDispatcher dispatcher = new DurableDispatcher(List.of(bean));
    DurableContext ctx = newCtx(SampleDurableWorkflow.ACTION_ID, "run-1", "task-1", "{}");

    Object result = dispatcher.dispatchWithResult(ctx);

    assertThat(result).isEqualTo("ok");
  }

  @Test
  void actionIds_shouldReturnAllRegisteredActionIds() {
    DurableDispatcher dispatcher =
        new DurableDispatcher(List.of(new SampleDurableWorkflow(), new OtherDurableWorkflow()));

    assertThat(dispatcher.actionIds())
        .containsExactlyInAnyOrder(SampleDurableWorkflow.ACTION_ID, OtherDurableWorkflow.ACTION_ID);
  }

  @Test
  void constructor_beanWithoutWorkflowAnnotation_shouldThrow() {
    NotAWorkflowBean bean = new NotAWorkflowBean();

    assertThatThrownBy(() -> new DurableDispatcher(List.of(bean)))
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("@Workflow");
  }

  @Test
  void constructor_nullBeanList_shouldThrow() {
    assertThatThrownBy(() -> new DurableDispatcher(null))
        .isInstanceOf(HatchetArgumentException.class);
  }

  @Test
  void constructor_duplicateActionIdAcrossBeans_shouldThrow() {
    SampleDurableWorkflow beanA = new SampleDurableWorkflow();
    SampleDurableWorkflow beanB = new SampleDurableWorkflow();

    assertThatThrownBy(() -> new DurableDispatcher(List.of(beanA, beanB)))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining(SampleDurableWorkflow.ACTION_ID);
  }

  @Test
  void constructor_durableTaskMethodReturnsPrimitive_shouldThrow() {
    BadSignatureDurableWorkflow bean = new BadSignatureDurableWorkflow();

    assertThatThrownBy(() -> new DurableDispatcher(List.of(bean)))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("primitive");
  }

  @Test
  void dispatch_unknownActionId_shouldThrow() {
    DurableDispatcher dispatcher = new DurableDispatcher(List.of(new SampleDurableWorkflow()));
    DurableContext unknown = newCtx("not-registered-action", "run-1", "task-1", "{}");

    assertThatThrownBy(() -> dispatcher.dispatch(unknown))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("not-registered-action");
  }

  @Test
  void evictionPolicy_returnsPerWorkflowPolicy_differentiatedByActionId() {
    DurableDispatcher dispatcher =
        new DurableDispatcher(List.of(new ShortTtlWorkflow(), new SampleDurableWorkflow()));

    EvictionPolicy shortPolicy = dispatcher.evictionPolicy(ShortTtlWorkflow.ACTION_ID);
    EvictionPolicy defaultPolicy = dispatcher.evictionPolicy(SampleDurableWorkflow.ACTION_ID);

    assertThat(shortPolicy.ttl()).isEqualTo(Duration.ofSeconds(60));

    assertThat(defaultPolicy.ttl()).isEqualTo(Duration.ofMinutes(15));

    assertThat(shortPolicy.ttl()).isNotEqualTo(defaultPolicy.ttl());
  }

  @Test
  void evictionPolicy_sameWorkflowMultipleTasks_shareSamePolicy() {
    DurableDispatcher dispatcher = new DurableDispatcher(List.of(new MultiTaskWorkflow()));

    EvictionPolicy p1 = dispatcher.evictionPolicy(MultiTaskWorkflow.ACTION_ID_A);
    EvictionPolicy p2 = dispatcher.evictionPolicy(MultiTaskWorkflow.ACTION_ID_B);

    assertThat(p1).isEqualTo(p2);
    assertThat(p1.ttl()).isEqualTo(Duration.ofSeconds(120));
  }

  @Test
  void evictionPolicy_unknownActionId_throws() {
    DurableDispatcher dispatcher = new DurableDispatcher(List.of(new SampleDurableWorkflow()));

    assertThatThrownBy(() -> dispatcher.evictionPolicy("not-registered"))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("no eviction policy")
        .hasMessageContaining("not-registered");
  }

  @Test
  void constructor_invalidEvictionTtl_failsFast() {
    assertThatThrownBy(() -> new DurableDispatcher(List.of(new InvalidTtlWorkflow())))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("evictionTtlSeconds must be positive");
  }

  @Workflow(name = "sample-durable", version = "v1")
  static class SampleDurableWorkflow {

    public static final String ACTION_ID = "durable:sleep-demo";

    private Consumer<DurableContext> handler = ctx -> {};

    @DurableTask(actionId = ACTION_ID)
    public String handle(DurableContext ctx) {
      handler.accept(ctx);
      return "ok";
    }

    void setHandler(Consumer<DurableContext> handler) {
      this.handler = handler;
    }
  }

  @Workflow(name = "other-durable", version = "v1")
  static class OtherDurableWorkflow {

    public static final String ACTION_ID = "other:durable-step";

    private Consumer<DurableContext> handler = ctx -> {};

    @DurableTask(actionId = ACTION_ID)
    public void handle(DurableContext ctx) {
      handler.accept(ctx);
    }

    void setHandler(Consumer<DurableContext> handler) {
      this.handler = handler;
    }
  }

  static class NotAWorkflowBean {

    @DurableTask(actionId = "x:y")
    public void handle(DurableContext ctx) {}
  }

  @Workflow(name = "bad-signature-durable", version = "v1")
  static class BadSignatureDurableWorkflow {

    @DurableTask(actionId = "bad:durable")
    public int wrong(DurableContext ctx) {
      return 0;
    }
  }

  @Workflow(name = "short-ttl-durable", version = "v1", evictionTtlSeconds = 60)
  static class ShortTtlWorkflow {

    public static final String ACTION_ID = "short-ttl:step";

    @DurableTask(actionId = ACTION_ID)
    public void handle(DurableContext ctx) {}
  }

  @Workflow(name = "multi-task-durable", version = "v1", evictionTtlSeconds = 120)
  static class MultiTaskWorkflow {

    public static final String ACTION_ID_A = "multi:task-a";
    public static final String ACTION_ID_B = "multi:task-b";

    @DurableTask(actionId = ACTION_ID_A)
    public void taskA(DurableContext ctx) {}

    @DurableTask(actionId = ACTION_ID_B)
    public void taskB(DurableContext ctx) {}
  }

  @Workflow(name = "invalid-ttl-durable", version = "v1", evictionTtlSeconds = 0)
  static class InvalidTtlWorkflow {

    @DurableTask(actionId = "invalid-ttl:step")
    public void handle(DurableContext ctx) {}
  }

  static class FakeWaitChannel implements DurableWaitChannel {
    @Override
    public WaitResult waitFor(List<WaitCondition> conditions) {
      return WaitResult.sleep();
    }
  }
}
