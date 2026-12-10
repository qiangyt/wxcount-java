/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.HatchetClient;
import com.wxcount.hatchet.sdk.Workflow;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(
    prefix = "wxcount.hatchet",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = false)
public class HatchetWorkflowAutoRegistrar implements ApplicationRunner {

  private static final String WORKER_NAME_KEY = "wxcount.hatchet.worker-name";

  private static final String DEFAULT_WORKER_NAME = "worker-default";

  private static final String DEFAULT_JOB_NAME = "main";

  private static final String DEFAULT_STEP_TIMEOUT = "60s";

  private final ApplicationContext applicationContext;
  private final HatchetWorkerBootstrap bootstrap;
  private final HatchetClient hatchetClient;
  private final Environment env;
  private final HatchetProperties properties;

  public HatchetWorkflowAutoRegistrar(
      ApplicationContext applicationContext,
      HatchetWorkerBootstrap bootstrap,
      HatchetClient hatchetClient,
      Environment env,
      HatchetProperties properties) {
    this.applicationContext = applicationContext;
    this.bootstrap = bootstrap;
    this.hatchetClient = hatchetClient;
    this.env = env;
    this.properties = properties;
  }

  @Override
  public void run(ApplicationArguments args) {
    Map<String, Object> beans = applicationContext.getBeansWithAnnotation(Workflow.class);
    if (beans.isEmpty()) {
      log.warn("hatchet enabled but no @Workflow bean found, skipping worker registration");
      return;
    }
    List<Object> workflowBeans = List.copyOf(beans.values());
    bootstrap.registerWorkflows(workflowBeans);
    String workerName = env.getProperty(WORKER_NAME_KEY, DEFAULT_WORKER_NAME);
    bootstrap.register(workerName, List.of(), List.of());
    bootstrap.startHeartbeat(properties.getHeartbeatInterval());
    for (Object bean : workflowBeans) {
      hatchetClient.registerWorkflow(bean.getClass());
    }
    bootstrap.listenWithDispatcher();
    log.info(
        "hatchet worker auto-registered: workerName={}, workflows={}", workerName, beans.keySet());
  }
}
