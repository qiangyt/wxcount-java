/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.DurableContext;
import com.wxcount.hatchet.sdk.DurableTask;
import com.wxcount.hatchet.sdk.HatchetClient;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.Workflow;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HatchetWorkflowAutoRegistrarTest {

  @Mock private ApplicationContext applicationContext;
  @Mock private HatchetWorkerBootstrap bootstrap;
  @Mock private HatchetClient hatchetClient;
  @Mock private Environment env;

  private HatchetWorkflowAutoRegistrar registrar;

  @BeforeEach
  void setUp() {

    registrar =
        new HatchetWorkflowAutoRegistrar(
            applicationContext, bootstrap, hatchetClient, env, new HatchetProperties());

    org.mockito.Mockito.lenient()
        .when(env.getProperty(eq("wxcount.hatchet.worker-name"), anyString()))
        .thenReturn("test-worker");
  }

  @Test
  @DisplayName(
      "run() orchestration: discover beans -> registerWorkflows -> register -> heartbeat -> registerWorkflow per bean -> listen")
  void run_orchestratesRegistrationLifecycle() {
    FakeStepWorkflow stepBean = new FakeStepWorkflow();
    FakeDurableWorkflow durableBean = new FakeDurableWorkflow();

    Map<String, Object> beans = new java.util.LinkedHashMap<>();
    beans.put("stepBean", stepBean);
    beans.put("durableBean", durableBean);
    when(applicationContext.getBeansWithAnnotation(Workflow.class)).thenReturn(beans);

    registrar.run(new DefaultApplicationArguments());

    verify(bootstrap, times(1)).registerWorkflows(List.of(stepBean, durableBean));
    verify(bootstrap, times(1)).register("test-worker", List.of(), List.of());
    verify(bootstrap, times(1)).startHeartbeat(Duration.ofSeconds(5));
    verify(hatchetClient, times(1)).registerWorkflow(FakeStepWorkflow.class);
    verify(hatchetClient, times(1)).registerWorkflow(FakeDurableWorkflow.class);

    InOrder inOrder = Mockito.inOrder(bootstrap);
    inOrder.verify(bootstrap).registerWorkflows(anyList());
    inOrder.verify(bootstrap).register(any(String.class), anyList(), anyList());
    inOrder.verify(bootstrap).startHeartbeat(any(Duration.class));
    inOrder.verify(bootstrap).listenWithDispatcher();
  }

  @Test
  @DisplayName("skip registration when there is no @Workflow bean (no register / no listen)")
  void run_noWorkflowBeans_skipsRegistration() {
    when(applicationContext.getBeansWithAnnotation(Workflow.class)).thenReturn(Map.of());

    registrar.run(new DefaultApplicationArguments());

    verify(bootstrap, times(0)).registerWorkflows(anyList());
    verify(bootstrap, times(0)).register(any(String.class), anyList(), anyList());
    verify(hatchetClient, times(0)).registerWorkflow(any());
    verify(bootstrap, times(0)).listenWithDispatcher();
  }

  @Workflow(name = "fake-step-wf", version = "v1.0.0")
  static final class FakeStepWorkflow {

    @Step(actionId = "fake:step", readableId = "fake-step")
    public void step(StepContext ctx) {

    }
  }

  @Workflow(name = "fake-durable-wf", version = "v1.0.0")
  static final class FakeDurableWorkflow {

    @DurableTask(actionId = "fake:durable", readableId = "fake-durable")
    public void handle(DurableContext ctx) {

    }
  }
}
