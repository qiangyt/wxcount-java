/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.hatchet.v1.shared.trigger.TriggerProto.TriggerWorkflowRequest;
import com.hatchet.v1.workflows.AdminServiceGrpc.AdminServiceBlockingV2Stub;
import com.hatchet.v1.workflows.V1WorkflowsProto.CancelTasksRequest;
import com.hatchet.v1.workflows.V1WorkflowsProto.CancelTasksResponse;
import com.hatchet.v1.workflows.V1WorkflowsProto.ConcurrencyLimitStrategy;
import com.hatchet.v1.workflows.V1WorkflowsProto.CreateTaskOpts;
import com.hatchet.v1.workflows.V1WorkflowsProto.CreateWorkflowVersionRequest;
import com.hatchet.v1.workflows.V1WorkflowsProto.CreateWorkflowVersionResponse;
import com.hatchet.v1.workflows.V1WorkflowsProto.GetRunDetailsRequest;
import com.hatchet.v1.workflows.V1WorkflowsProto.GetRunDetailsResponse;
import com.hatchet.workflows.WorkflowServiceGrpc.WorkflowServiceBlockingV2Stub;
import com.hatchet.workflows.WorkflowsProto.BulkTriggerWorkflowRequest;
import com.hatchet.workflows.WorkflowsProto.BulkTriggerWorkflowResponse;
import com.wxcount.hatchet.sdk.internal.ConditionsTranslator;
import com.wxcount.hatchet.sdk.internal.DefaultCelClient;
import com.wxcount.hatchet.sdk.internal.DefaultCronsClient;
import com.wxcount.hatchet.sdk.internal.DefaultFiltersClient;
import com.wxcount.hatchet.sdk.internal.DefaultLogsClient;
import com.wxcount.hatchet.sdk.internal.DefaultMetricsClient;
import com.wxcount.hatchet.sdk.internal.DefaultRateLimitsClient;
import com.wxcount.hatchet.sdk.internal.DefaultRunsClient;
import com.wxcount.hatchet.sdk.internal.DefaultSchedulesClient;
import com.wxcount.hatchet.sdk.internal.DefaultTenantClient;
import com.wxcount.hatchet.sdk.internal.DefaultWebhooksClient;
import com.wxcount.hatchet.sdk.internal.DefaultWorkersClient;
import com.wxcount.hatchet.sdk.internal.DefaultWorkflowsClient;
import com.wxcount.hatchet.sdk.internal.HatchetRestTransport;
import com.wxcount.hatchet.sdk.internal.PolicyTranslator;
import io.grpc.StatusException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;

@SuppressWarnings({"PMD.CouplingBetweenObjects", "PMD.AvoidUsingVolatile"})
@Slf4j
public final class HatchetClient {

  private final WorkflowServiceBlockingV2Stub workflowStub;
  private final AdminServiceBlockingV2Stub adminStub;
  private final PojoStructMapper mapper;
  private final HatchetRestTransport restTransport;
  private final String tenantId;
  private final TraceContextPropagator traceContextPropagator;

  private volatile CronsClient cronsClient;
  private volatile SchedulesClient schedulesClient;
  private volatile RateLimitsClient rateLimitsClient;
  private volatile RunsClient runsClient;
  private volatile WorkersClient workersClient;
  private volatile WorkflowsClient workflowsClient;
  private volatile FiltersClient filtersClient;
  private volatile LogsClient logsClient;
  private volatile WebhooksClient webhooksClient;
  private volatile MetricsClient metricsClient;
  private volatile CelClient celClient;
  private volatile TenantClient tenantClient;

  private final Object featureClientLock = new Object();

  public HatchetClient(
      WorkflowServiceBlockingV2Stub workflowStub,
      AdminServiceBlockingV2Stub adminStub,
      PojoStructMapper mapper) {
    this(workflowStub, adminStub, mapper, null, null);
  }

  public HatchetClient(
      WorkflowServiceBlockingV2Stub workflowStub,
      AdminServiceBlockingV2Stub adminStub,
      PojoStructMapper mapper,
      String tenantId) {
    this(workflowStub, adminStub, mapper, null, tenantId);
  }

  public HatchetClient(HatchetRestTransport restTransport) {
    this(null, null, null, restTransport, null);
  }

  public HatchetClient(HatchetRestTransport restTransport, String tenantId) {
    this(null, null, null, restTransport, tenantId);
  }

  public HatchetClient(
      WorkflowServiceBlockingV2Stub workflowStub,
      AdminServiceBlockingV2Stub adminStub,
      PojoStructMapper mapper,
      HatchetRestTransport restTransport,
      String tenantId) {
    this(workflowStub, adminStub, mapper, restTransport, tenantId, TraceContextPropagator.noOp());
  }

  public HatchetClient(
      WorkflowServiceBlockingV2Stub workflowStub,
      AdminServiceBlockingV2Stub adminStub,
      PojoStructMapper mapper,
      HatchetRestTransport restTransport,
      String tenantId,
      TraceContextPropagator traceContextPropagator) {
    this.workflowStub = workflowStub;
    this.adminStub = adminStub;
    this.mapper = mapper;
    this.restTransport = restTransport;
    this.tenantId = tenantId;
    this.traceContextPropagator =
        traceContextPropagator != null ? traceContextPropagator : TraceContextPropagator.noOp();
  }

  public static HatchetClient ofRest(
      String restUrl, String tenantId, String bearerToken, CloseableHttpClient httpClient) {
    return new HatchetClient(new HatchetRestTransport(restUrl, bearerToken, httpClient), tenantId);
  }

  public TriggerBuilder trigger(Class<?> workflowClass) {
    WorkflowDefinition def = WorkflowBuilder.from(workflowClass);
    return new TriggerBuilder(workflowStub, adminStub, mapper, traceContextPropagator, def.name());
  }

  public void registerWorkflow(Class<?> workflowClass) {
    WorkflowDefinition def = WorkflowBuilder.from(workflowClass);
    CreateWorkflowVersionRequest request = new WorkflowRegistrar(workflowClass).translate(def);
    CreateWorkflowVersionResponse response;
    try {
      response = adminStub.putWorkflow(request);
    } catch (StatusException e) {
      throw new HatchetRpcException("putWorkflow RPC failed for workflow=" + def.name(), e);
    }
    if (response == null) {
      throw new HatchetStateException(
          "putWorkflow returned null response for workflow=" + def.name());
    }
  }

  public TriggerBuilder trigger(String workflowName) {
    if (workflowName == null || workflowName.isBlank()) {
      throw new HatchetArgumentException("workflowName must not be null or blank");
    }
    log.info(
        "[trigger] HatchetClient.trigger entry, workflowName={}, clientTenantId={}",
        workflowName,
        tenantId);
    return new TriggerBuilder(
        workflowStub, adminStub, mapper, traceContextPropagator, workflowName);
  }

  public HatchetRunStatus getStatus(String runId) {
    if (runId == null || runId.isBlank()) {
      throw new HatchetArgumentException("runId must not be null or blank");
    }
    GetRunDetailsRequest request = GetRunDetailsRequest.newBuilder().setExternalId(runId).build();
    GetRunDetailsResponse response;
    try {
      response = adminStub.getRunDetails(request);
    } catch (StatusException e) {
      throw new HatchetRpcException("getRunDetails RPC failed for runId=" + runId, e);
    }
    HatchetRunStatus status = HatchetRunStatus.fromProto(response.getStatus());
    log.info("[getStatus] runId={}, status={}", runId, status);
    return status;
  }

  public RunDetailsDto getRunDetails(String runId) {
    if (runId == null || runId.isBlank()) {
      throw new HatchetArgumentException("runId must not be null or blank");
    }
    GetRunDetailsRequest request = GetRunDetailsRequest.newBuilder().setExternalId(runId).build();
    GetRunDetailsResponse response;
    try {
      response = adminStub.getRunDetails(request);
    } catch (StatusException e) {
      throw new HatchetRpcException("getRunDetails RPC failed for runId=" + runId, e);
    }
    List<TaskRunDetailsDto> taskRuns = new ArrayList<>();
    for (Map.Entry<String, com.hatchet.v1.workflows.V1WorkflowsProto.TaskRunDetail> entry :
        response.getTaskRunsMap().entrySet()) {
      com.hatchet.v1.workflows.V1WorkflowsProto.TaskRunDetail task = entry.getValue();
      taskRuns.add(
          new TaskRunDetailsDto(
              task.getExternalId(),
              task.getReadableId(),
              HatchetRunStatus.fromProto(task.getStatus()),
              task.getIsEvicted()));
    }
    return new RunDetailsDto(
        runId,
        HatchetRunStatus.fromProto(response.getStatus()),
        response.getIsEvicted(),
        response.getDone(),
        taskRuns);
  }

  public void cancel(String runId) {
    if (runId == null || runId.isBlank()) {
      throw new HatchetArgumentException("runId must not be null or blank");
    }
    CancelTasksRequest request = CancelTasksRequest.newBuilder().addExternalIds(runId).build();
    CancelTasksResponse response;
    try {
      response = adminStub.cancelTasks(request);
    } catch (StatusException e) {
      throw new HatchetRpcException("cancelTasks RPC failed for runId=" + runId, e);
    }
    if (response == null) {
      throw new HatchetStateException("cancelTasks returned null response for runId=" + runId);
    }
  }

  public <I> List<String> triggerMany(Class<?> workflowClass, List<I> inputs) {
    if (workflowClass == null) {
      throw new HatchetArgumentException("workflowClass must not be null");
    }
    if (inputs == null) {
      throw new HatchetArgumentException("inputs must not be null");
    }
    if (inputs.isEmpty()) {
      return List.of();
    }

    WorkflowDefinition def = WorkflowBuilder.from(workflowClass);
    String workflowName = def.name();

    List<TriggerWorkflowRequest> requests = new ArrayList<>(inputs.size());
    for (I input : inputs) {
      String inputJson = input == null ? "" : mapper.toJson(input);
      requests.add(
          TriggerWorkflowRequest.newBuilder().setName(workflowName).setInput(inputJson).build());
    }

    BulkTriggerWorkflowRequest bulkRequest =
        BulkTriggerWorkflowRequest.newBuilder().addAllWorkflows(requests).build();
    BulkTriggerWorkflowResponse response;
    try {
      response = workflowStub.bulkTriggerWorkflow(bulkRequest);
    } catch (StatusException e) {
      throw new HatchetRpcException(
          "bulkTriggerWorkflow RPC failed for workflow=" + workflowName, e);
    }

    List<String> runIds = response.getWorkflowRunIdsList();
    if (runIds.size() != inputs.size()) {
      throw new HatchetStateException(
          "bulkTriggerWorkflow returned "
              + runIds.size()
              + " runIds but requested "
              + inputs.size());
    }
    return runIds;
  }

  @SuppressWarnings({
    "PMD.UseConcurrentHashMap",
    "PMD.AvoidDeeplyNestedIfStmts",
    "PMD.NPathComplexity"
  })
  static final class WorkflowRegistrar {

    private static final Pattern HATCHET_NAME_PATTERN = Pattern.compile("^[a-zA-Z0-9._-]+$");

    private final Class<?> workflowClass;

    WorkflowRegistrar(Class<?> workflowClass) {
      this.workflowClass = workflowClass;
    }

    CreateWorkflowVersionRequest translate(WorkflowDefinition def) {
      Map<String, Method> stepMethodsByActionId = collectStepMethods();

      CreateWorkflowVersionRequest.Builder request =
          CreateWorkflowVersionRequest.newBuilder().setName(def.name()).setVersion(def.version());

      if (!def.cron().isEmpty()) {
        request.addCronTriggers(def.cron());
      }
      for (String event : def.events()) {
        request.addEventTriggers(event);
      }

      StepDefinition onFailureStep =
          def.onFailureStep().isEmpty() ? null : findStep(def, def.onFailureStep());

      for (StepDefinition step : def.steps()) {
        if (step.equals(onFailureStep)) {
          continue;
        }
        request.addTasks(translateTask(step, stepMethodsByActionId, def.policy()));
      }

      if (onFailureStep != null) {
        request.setOnFailureTask(translateTask(onFailureStep, stepMethodsByActionId, def.policy()));
      }

      if (workflowClass.getAnnotation(Priority.class) != null) {
        request.setDefaultPriority(def.policy().priority().value());
      }
      if (def.policy().concurrency() != null) {
        request.addConcurrencyArr(translateWorkflowConcurrency(def.policy().concurrency()));
      }

      if (!def.stickyStrategy().isEmpty()) {
        request.setSticky(
            com.hatchet.v1.workflows.V1WorkflowsProto.StickyStrategy.valueOf(def.stickyStrategy()));
      }
      for (DefaultFilters filter : def.defaultFilters()) {
        com.hatchet.v1.workflows.V1WorkflowsProto.DefaultFilter.Builder dfBuilder =
            com.hatchet.v1.workflows.V1WorkflowsProto.DefaultFilter.newBuilder()
                .setExpression(filter.expression())
                .setScope(filter.scope());
        request.addDefaultFilters(dfBuilder.build());
      }

      return request.build();
    }

    private Map<String, Method> collectStepMethods() {
      Map<String, Method> result = new HashMap<>();
      for (Method method : workflowClass.getDeclaredMethods()) {
        Step step = method.getAnnotation(Step.class);
        if (step != null) {
          Method existing = result.put(step.actionId(), method);
          if (existing != null) {
            throw new HatchetStateException(
                HatchetErrorCode.DUPLICATE_ACTION_ID,
                "duplicate actionId '"
                    + step.actionId()
                    + "' on methods "
                    + existing.getName()
                    + " and "
                    + method.getName()
                    + " in workflow "
                    + workflowClass.getName()
                    + "; actionId must be unique within a workflow");
          }
        }
        DurableTask durableTask = method.getAnnotation(DurableTask.class);
        if (durableTask != null) {
          Method existing = result.put(durableTask.actionId(), method);
          if (existing != null) {
            throw new HatchetStateException(
                HatchetErrorCode.DUPLICATE_ACTION_ID,
                "duplicate actionId '"
                    + durableTask.actionId()
                    + "' on methods "
                    + existing.getName()
                    + " and "
                    + method.getName()
                    + " in workflow "
                    + workflowClass.getName()
                    + "; actionId must be unique within a workflow");
          }
        }
      }
      return Collections.unmodifiableMap(result);
    }

    private CreateTaskOpts translateTask(
        StepDefinition step, Map<String, Method> stepMethods, WorkflowPolicy workflowPolicy) {
      CreateTaskOpts.Builder task = PolicyTranslator.translateTask(step.policy(), workflowPolicy);
      validateReadableId(step.readableId(), step.actionId());
      task.setReadableId(step.readableId());
      task.setAction(step.actionId());
      for (String parent : step.parents()) {
        task.addParents(parent);
      }

      Method method = stepMethods.get(step.actionId());
      if (method != null && step.durable()) {
        task.setIsDurable(true);

        if (step.policy().timeout() == null) {
          DurableTask durableTask = method.getAnnotation(DurableTask.class);
          if (durableTask != null) {
            task.setTimeout(durableTask.timeout());
          }
        }
      }

      if (!step.conditions().isEmpty()) {
        task.setConditions(ConditionsTranslator.translate(step.conditions()));
      }

      return task.build();
    }

    private void validateReadableId(String readableId, String actionId) {
      if (!HATCHET_NAME_PATTERN.matcher(readableId).matches()) {
        throw new HatchetStateException(
            HatchetErrorCode.INVALID_READABLE_ID,
            "invalid readableId '"
                + readableId
                + "' on step '"
                + actionId
                + "' in workflow "
                + workflowClass.getName()
                + ": must match ^[a-zA-Z0-9._-]+$ "
                + "(Hatchet engine name rule); set @Step(readableId=...) explicitly "
                + "(actionId '"
                + actionId
                + "' likely contains illegal chars like ':')");
      }
    }

    private StepDefinition findStep(WorkflowDefinition def, String onFailureStep) {
      for (StepDefinition step : def.steps()) {
        if (onFailureStep.equals(step.readableId()) || onFailureStep.equals(step.actionId())) {
          return step;
        }
      }
      throw new HatchetStateException(
          HatchetErrorCode.ON_FAILURE_STEP_NOT_FOUND,
          "onFailureStep '"
              + onFailureStep
              + "' not found in workflow '"
              + def.name()
              + "' (inconsistent state: WorkflowBuilder should have validated)");
    }

    private com.hatchet.v1.workflows.V1WorkflowsProto.Concurrency translateWorkflowConcurrency(
        Concurrency concurrencyAnnotation) {
      com.hatchet.v1.workflows.V1WorkflowsProto.Concurrency.Builder builder =
          com.hatchet.v1.workflows.V1WorkflowsProto.Concurrency.newBuilder()
              .setMaxRuns(concurrencyAnnotation.maxRuns());
      String celKey = PolicyTranslator.translateKey(concurrencyAnnotation.key());
      if (!celKey.isEmpty()) {
        builder.setExpression(celKey);
      }
      builder.setLimitStrategy(
          ConcurrencyLimitStrategy.valueOf(concurrencyAnnotation.strategy().name()));
      return builder.build();
    }
  }

  @SuppressWarnings({"PMD.ControlStatementBraces", "PMD.AvoidSynchronizedStatement"})
  public CronsClient crons() {
    CronsClient c = cronsClient;
    if (c != null) {
      return c;
    }
    synchronized (featureClientLock) {
      if (cronsClient == null) {
        cronsClient =
            restTransport != null
                ? new DefaultCronsClient(restTransport, tenantId)
                : new UnsupportedCronsClient();
      }
      return cronsClient;
    }
  }

  @SuppressWarnings({"PMD.ControlStatementBraces", "PMD.AvoidSynchronizedStatement"})
  public SchedulesClient schedules() {
    SchedulesClient c = schedulesClient;
    if (c != null) {
      return c;
    }
    synchronized (featureClientLock) {
      if (schedulesClient == null) {
        schedulesClient =
            restTransport != null
                ? new DefaultSchedulesClient(restTransport, tenantId)
                : new UnsupportedSchedulesClient();
      }
      return schedulesClient;
    }
  }

  @SuppressWarnings({"PMD.ControlStatementBraces", "PMD.AvoidSynchronizedStatement"})
  public RateLimitsClient rateLimits() {
    RateLimitsClient c = rateLimitsClient;
    if (c != null) {
      return c;
    }
    synchronized (featureClientLock) {
      if (rateLimitsClient == null) {
        rateLimitsClient =
            restTransport != null
                ? new DefaultRateLimitsClient(restTransport, tenantId)
                : new UnsupportedRateLimitsClient();
      }
      return rateLimitsClient;
    }
  }

  @SuppressWarnings({"PMD.ControlStatementBraces", "PMD.AvoidSynchronizedStatement"})
  public RunsClient runs() {
    RunsClient c = runsClient;
    if (c != null) {
      return c;
    }
    synchronized (featureClientLock) {
      if (runsClient == null) {
        runsClient =
            restTransport != null
                ? new DefaultRunsClient(restTransport, tenantId)
                : new UnsupportedRunsClient();
      }
      return runsClient;
    }
  }

  @SuppressWarnings({"PMD.ControlStatementBraces", "PMD.AvoidSynchronizedStatement"})
  public WorkersClient workers() {
    WorkersClient c = workersClient;
    if (c != null) {
      return c;
    }
    synchronized (featureClientLock) {
      if (workersClient == null) {
        workersClient =
            restTransport != null
                ? new DefaultWorkersClient(restTransport, tenantId)
                : new UnsupportedWorkersClient();
      }
      return workersClient;
    }
  }

  @SuppressWarnings({"PMD.ControlStatementBraces", "PMD.AvoidSynchronizedStatement"})
  public WorkflowsClient workflows() {
    WorkflowsClient c = workflowsClient;
    if (c != null) {
      return c;
    }
    synchronized (featureClientLock) {
      if (workflowsClient == null) {
        workflowsClient =
            restTransport != null
                ? new DefaultWorkflowsClient(restTransport, tenantId)
                : new UnsupportedWorkflowsClient();
      }
      return workflowsClient;
    }
  }

  @SuppressWarnings({"PMD.ControlStatementBraces", "PMD.AvoidSynchronizedStatement"})
  public FiltersClient filters() {
    FiltersClient c = filtersClient;
    if (c != null) {
      return c;
    }
    synchronized (featureClientLock) {
      if (filtersClient == null) {
        filtersClient =
            restTransport != null
                ? new DefaultFiltersClient(restTransport, tenantId)
                : new UnsupportedFiltersClient();
      }
      return filtersClient;
    }
  }

  @SuppressWarnings({"PMD.ControlStatementBraces", "PMD.AvoidSynchronizedStatement"})
  public LogsClient logs() {
    LogsClient c = logsClient;
    if (c != null) {
      return c;
    }
    synchronized (featureClientLock) {
      if (logsClient == null) {
        logsClient =
            restTransport != null
                ? new DefaultLogsClient(restTransport, tenantId)
                : new UnsupportedLogsClient();
      }
      return logsClient;
    }
  }

  @SuppressWarnings({"PMD.ControlStatementBraces", "PMD.AvoidSynchronizedStatement"})
  public WebhooksClient webhooks() {
    WebhooksClient c = webhooksClient;
    if (c != null) {
      return c;
    }
    synchronized (featureClientLock) {
      if (webhooksClient == null) {
        webhooksClient =
            restTransport != null
                ? new DefaultWebhooksClient(restTransport, tenantId)
                : new UnsupportedWebhooksClient();
      }
      return webhooksClient;
    }
  }

  @SuppressWarnings({"PMD.ControlStatementBraces", "PMD.AvoidSynchronizedStatement"})
  public MetricsClient metrics() {
    MetricsClient c = metricsClient;
    if (c != null) {
      return c;
    }
    synchronized (featureClientLock) {
      if (metricsClient == null) {
        metricsClient =
            restTransport != null
                ? new DefaultMetricsClient(restTransport, tenantId)
                : new UnsupportedMetricsClient();
      }
      return metricsClient;
    }
  }

  @SuppressWarnings({"PMD.ControlStatementBraces", "PMD.AvoidSynchronizedStatement"})
  public CelClient cel() {
    CelClient c = celClient;
    if (c != null) {
      return c;
    }
    synchronized (featureClientLock) {
      if (celClient == null) {
        celClient =
            restTransport != null
                ? new DefaultCelClient(restTransport, tenantId)
                : new UnsupportedCelClient();
      }
      return celClient;
    }
  }

  @SuppressWarnings({"PMD.ControlStatementBraces", "PMD.AvoidSynchronizedStatement"})
  public TenantClient tenant() {
    TenantClient c = tenantClient;
    if (c != null) {
      return c;
    }
    synchronized (featureClientLock) {
      if (tenantClient == null) {
        tenantClient =
            restTransport != null
                ? new DefaultTenantClient(restTransport)
                : new UnsupportedTenantClient();
      }
      return tenantClient;
    }
  }

  private static final class UnsupportedCronsClient implements CronsClient {
    @Override
    public CronDto create(String workflowName, CronCreateOpts opts) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public List<CronDto> list() {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public CronDto get(String id) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public boolean delete(String id) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }
  }

  private static final class UnsupportedSchedulesClient implements SchedulesClient {
    @Override
    public ScheduleDto create(String workflowName, ScheduleCreateOpts opts) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public List<ScheduleDto> list() {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public List<ScheduleDto> list(String workflowId) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public ScheduleDto get(String id) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public ScheduleDto update(String id, String triggerAt) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public boolean delete(String id) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public ScheduleBulkDeleteResult bulkDelete(List<String> scheduledRunIds) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }
  }

  private static final class UnsupportedRateLimitsClient implements RateLimitsClient {
    @Override
    public List<RateLimitDto> list() {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }
  }

  private static final class UnsupportedRunsClient implements RunsClient {
    @Override
    public RunDto get(String runId) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public HatchetRunStatus getStatus(String runId) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public RestoreTaskResult restore(String taskExternalId) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public BranchResult branchDurableTask(String taskExternalId, long nodeId, long branchId) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public List<RunDto> list(String workflowId, HatchetRunStatus status) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }
  }

  private static final class UnsupportedWorkersClient implements WorkersClient {
    @Override
    public List<WorkerDto> list() {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public WorkerDto get(String workerId) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }
  }

  private static final class UnsupportedWorkflowsClient implements WorkflowsClient {
    @Override
    public List<WorkflowDto> list() {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public WorkflowDto get(String workflowId) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public boolean delete(String workflowId) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }
  }

  private static final class UnsupportedFiltersClient implements FiltersClient {
    @Override
    public List<FilterDto> list() {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public List<FilterDto> list(String workflowId) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public FilterDto get(String id) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public FilterDto create(FilterCreateOpts opts) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public boolean delete(String id) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public FilterDto update(String id, FilterUpdateOpts opts) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }
  }

  private static final class UnsupportedLogsClient implements LogsClient {
    @Override
    public List<LogDto> list(String taskExternalId) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public List<LogDto> list(String taskExternalId, LogListOpts opts) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }
  }

  private static final class UnsupportedWebhooksClient implements WebhooksClient {
    @Override
    public List<WebhookDto> list() {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public WebhookDto create(WebhookCreateOpts opts) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public WebhookDto get(String name) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public WebhookDto update(String name, WebhookUpdateOpts opts) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public boolean delete(String name) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }
  }

  private static final class UnsupportedMetricsClient implements MetricsClient {
    @Override
    public WorkflowMetricsDto getWorkflowMetrics(String workflowId) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public WorkflowRunsMetricsDto getRunsMetrics(String workflowId) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }

    @Override
    public StepRunQueueMetricsDto getStepRunQueueMetrics() {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }
  }

  private static final class UnsupportedCelClient implements CelClient {
    @Override
    public CelDebugResultDto debug(CelDebugRequestOpts opts) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }
  }

  private static final class UnsupportedTenantClient implements TenantClient {
    @Override
    public TenantDto get(String tenantId) {
      throw new HatchetStateException("Not implemented in gRPC mode");
    }
  }
}
