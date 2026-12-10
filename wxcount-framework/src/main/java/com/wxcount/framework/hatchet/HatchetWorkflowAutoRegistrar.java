package com.wxcount.framework.hatchet;

import com.wxcount.framework.hatchet.sdk.HatchetClient;
import com.wxcount.framework.hatchet.sdk.Workflow;
import java.time.Duration;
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
    prefix = "wxcount.framework.hatchet",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = false)
public class HatchetWorkflowAutoRegistrar implements ApplicationRunner {

  private static final String WORKER_NAME_KEY = "wxcount.framework.hatchet.worker-name";

  private static final String DEFAULT_WORKER_NAME = "tangka-worker-default";

  private static final Duration HEARTBEAT_INTERVAL = Duration.ofSeconds(5);

  private static final String DEFAULT_JOB_NAME = "main";

  private static final String DEFAULT_STEP_TIMEOUT = "60s";

  private final ApplicationContext applicationContext;
  private final HatchetWorkerBootstrap bootstrap;
  private final HatchetClient hatchetClient;
  private final Environment env;

  public HatchetWorkflowAutoRegistrar(
      ApplicationContext applicationContext,
      HatchetWorkerBootstrap bootstrap,
      HatchetClient hatchetClient,
      Environment env) {
    this.applicationContext = applicationContext;
    this.bootstrap = bootstrap;
    this.hatchetClient = hatchetClient;
    this.env = env;
  }

  @Override
  public void run(ApplicationArguments args) {
    Map<String, Object> beans = applicationContext.getBeansWithAnnotation(Workflow.class);
    if (beans.isEmpty()) {
      log.warn("hatchet enabled 但无 @Workflow bean，跳过 worker 注册");
      return;
    }
    List<Object> workflowBeans = List.copyOf(beans.values());
    bootstrap.registerWorkflows(workflowBeans);
    String workerName = env.getProperty(WORKER_NAME_KEY, DEFAULT_WORKER_NAME);
    bootstrap.register(workerName, List.of(), List.of());
    bootstrap.startHeartbeat(HEARTBEAT_INTERVAL);
    for (Object bean : workflowBeans) {
      hatchetClient.registerWorkflow(bean.getClass());
    }
    bootstrap.listenWithDispatcher();
    log.info(
        "hatchet worker auto-registered: workerName={}, workflows={}", workerName, beans.keySet());
  }
}
