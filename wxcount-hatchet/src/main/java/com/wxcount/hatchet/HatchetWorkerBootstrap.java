/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.google.protobuf.Timestamp;
import com.hatchet.dispatcher.DispatcherGrpc;
import com.hatchet.dispatcher.DispatcherProto;
import com.hatchet.v1.dispatcher.V1DispatcherGrpc;
import com.hatchet.v1.workflows.AdminServiceGrpc;
import com.hatchet.workflows.WorkflowServiceGrpc;
import com.wxcount.common.document.easydoc.EasyDocPermanentException;
import com.wxcount.hatchet.sdk.Action;
import com.wxcount.hatchet.sdk.DurableContext;
import com.wxcount.hatchet.sdk.DurableTask;
import com.wxcount.hatchet.sdk.EvictionPolicy;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.PojoStructMapper;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.TraceContextPropagator;
import com.wxcount.hatchet.sdk.internal.ChildSpawner;
import com.wxcount.hatchet.sdk.internal.DurableDispatcher;
import com.wxcount.hatchet.sdk.internal.DurableEvictionConfig;
import com.wxcount.hatchet.sdk.internal.DurableEvictionManager;
import com.wxcount.hatchet.sdk.internal.DurableRunRecord;
import com.wxcount.hatchet.sdk.internal.EngineVersionProbe;
import com.wxcount.hatchet.sdk.internal.HatchetMetrics;
import com.wxcount.hatchet.sdk.internal.HatchetObservationHandler;
import com.wxcount.hatchet.sdk.internal.HatchetOtelAttributes;
import com.wxcount.hatchet.sdk.internal.WorkflowDispatcher;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.ManagedChannel;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.TraceContext;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;

@Slf4j

@SuppressWarnings({
  "PMD.AvoidUsingVolatile",
  "PMD.GodClass",
  "PMD.CouplingBetweenObjects",
  "PMD.TooManyFields",
  "PMD.AvoidSynchronizedAtMethodLevel",
  "PMD.AvoidSynchronizedStatement",
  "PMD.NullAssignment",
  "PMD.RedundantFieldInitializer",
  "PMD.UnnecessaryFullyQualifiedName"
})
public class HatchetWorkerBootstrap {

  private static final long DEFAULT_DRAIN_TIMEOUT_SECONDS = 30;

  private final ManagedChannel channel;
  private final DispatcherGrpc.DispatcherBlockingStub blockingStub;
  private final DispatcherGrpc.DispatcherStub asyncStub;

  private volatile String workerId;
  private volatile String tenantId;
  private volatile String workerName;
  private volatile boolean registered;

  private volatile HatchetMetrics metrics;

  private final AtomicBoolean listening = new AtomicBoolean(false);

  private volatile boolean streamActive = false;

  @SuppressWarnings("PMD.LooseCoupling")
  private final CopyOnWriteArrayList<Thread> activeVirtualThreads = new CopyOnWriteArrayList<>();

  private final List<Object> workflowBeans = new ArrayList<>();

  private volatile WorkflowDispatcher dispatcher;

  private volatile DurableDispatcher durableDispatcher;

  private volatile ChildSpawner childSpawner;

  private volatile V1DurableWaitChannel v1WaitChannel;

  private volatile EngineVersionProbe engineVersionProbe;

  private volatile TraceContextPropagator traceContextPropagator;

  private volatile ObservationRegistry observationRegistry;

  private volatile HatchetObservationHandler hatchetObservationHandler;

  private volatile DurableEvictionManager durableEvictionManager;

  private final Map<String, DurableRunThread> durableRunThreads = new ConcurrentHashMap<>();

  private volatile int durableSlots = 100;

  private final List<Object> durableBeans = new ArrayList<>();

  private final Object dispatcherLock = new Object();

  private ScheduledExecutorService heartbeatExecutor;

  private volatile ScheduledFuture<?> heartbeatSchedule;

  public HatchetWorkerBootstrap(ManagedChannel channel) {
    this.channel = channel;
    this.blockingStub = DispatcherGrpc.newBlockingStub(channel);
    this.asyncStub = DispatcherGrpc.newStub(channel);
  }

  public void bindMetrics(HatchetMetrics metrics) {
    if (metrics == null) {
      throw new HatchetArgumentException("metrics must not be null");
    }
    this.metrics = metrics;
  }

  public void setDurableSlots(int durableSlots) {
    if (durableSlots <= 0) {
      throw new HatchetArgumentException("durableSlots must be positive: " + durableSlots);
    }
    this.durableSlots = durableSlots;
  }

  public void setEngineVersionProbe(EngineVersionProbe engineVersionProbe) {
    if (engineVersionProbe == null) {
      throw new HatchetArgumentException("engineVersionProbe must not be null");
    }
    this.engineVersionProbe = engineVersionProbe;
  }

  public void setTraceContextPropagator(TraceContextPropagator traceContextPropagator) {
    this.traceContextPropagator = traceContextPropagator;
  }

  public TraceContextPropagator getTraceContextPropagator() {
    TraceContextPropagator tcp = traceContextPropagator;
    return tcp != null ? tcp : TraceContextPropagator.noOp();
  }

  public void setObservationRegistry(ObservationRegistry observationRegistry) {
    this.observationRegistry = observationRegistry;
    if (this.hatchetObservationHandler != null
        && !this.hatchetObservationHandler.isNoOp()
        && observationRegistry != null) {
      observationRegistry.observationConfig().observationHandler(this.hatchetObservationHandler);
      if (log.isDebugEnabled()) {
        log.debug(
            "[hatchet-observation] bootstrap registered handler into ObservationRegistry (via registry setter)");
      }
    }
  }

  public void setHatchetObservationHandler(HatchetObservationHandler hatchetObservationHandler) {
    this.hatchetObservationHandler = hatchetObservationHandler;
    if (hatchetObservationHandler != null
        && !hatchetObservationHandler.isNoOp()
        && this.observationRegistry != null) {
      this.observationRegistry.observationConfig().observationHandler(hatchetObservationHandler);
      if (log.isDebugEnabled()) {
        log.debug("[hatchet-observation] bootstrap registered handler into ObservationRegistry");
      }
    }
  }

  DurableEvictionManager getDurableEvictionManagerForTesting() {
    return durableEvictionManager;
  }

  public synchronized RegisterResult register(
      String workerName, List<String> actions, List<String> services) {
    if (registered) {
      throw new HatchetStateException(
          "HatchetWorkerBootstrap already registered as workerId=" + workerId);
    }
    List<String> effectiveActions = actions == null ? List.of() : actions;
    if (effectiveActions.isEmpty()) {
      Set<String> union = new java.util.LinkedHashSet<>();
      if (!workflowBeans.isEmpty()) {
        union.addAll(getOrBuildDispatcher().actionIds());
      }
      if (!durableBeans.isEmpty()) {
        union.addAll(getOrBuildDurableDispatcher().actionIds());
      }
      effectiveActions = new ArrayList<>(union);
    }
    DispatcherProto.WorkerRegisterRequest.Builder requestBuilder =
        DispatcherProto.WorkerRegisterRequest.newBuilder()
            .setWorkerName(workerName)
            .addAllActions(effectiveActions)
            .addAllServices(services);
    if (!durableBeans.isEmpty()) {

      requestBuilder.putSlotConfig("default", 100).putSlotConfig("durable", durableSlots);
    }
    DispatcherProto.WorkerRegisterRequest request = requestBuilder.build();
    DispatcherProto.WorkerRegisterResponse response = blockingStub.register(request);
    this.workerId = response.getWorkerId();
    this.tenantId = response.getTenantId();
    this.workerName = response.getWorkerName();
    this.registered = true;
    log.info(
        "worker registered: workerId={} tenantId={} actions={}",
        workerId,
        tenantId,
        effectiveActions);
    return new RegisterResult(this.workerId, this.tenantId, this.workerName);
  }

  public void registerWorkflow(Object bean) {
    if (bean == null) {
      throw new HatchetArgumentException("workflow bean must not be null");
    }
    synchronized (dispatcherLock) {
      if (dispatcher != null) {
        throw new HatchetStateException(
            "cannot registerWorkflow after dispatcher initialized (call before listenWithDispatcher)");
      }
      classifyBean(bean);
    }
  }

  public void registerWorkflows(List<Object> beans) {
    if (beans == null) {
      throw new HatchetArgumentException("workflow beans must not be null");
    }
    synchronized (dispatcherLock) {
      if (dispatcher != null) {
        throw new HatchetStateException(
            "cannot registerWorkflows after dispatcher initialized (call before listenWithDispatcher)");
      }
      for (Object bean : beans) {
        classifyBean(bean);
      }
    }
  }

  private void classifyBean(Object bean) {
    boolean hasStep = false;
    boolean hasDurable = false;
    for (java.lang.reflect.Method method : bean.getClass().getDeclaredMethods()) {
      if (method.getAnnotation(Step.class) != null) {
        hasStep = true;
      }
      if (method.getAnnotation(DurableTask.class) != null) {
        hasDurable = true;
      }
      if (hasStep && hasDurable) {
        break;
      }
    }
    if (hasStep || !hasDurable) {
      workflowBeans.add(bean);
    }
    if (hasDurable) {
      durableBeans.add(bean);
    }
  }

  public Set<String> getRegisteredActionIds() {
    Set<String> union = new java.util.LinkedHashSet<>();
    if (dispatcher != null || !workflowBeans.isEmpty()) {
      union.addAll(getOrBuildDispatcher().actionIds());
    }
    if (durableDispatcher != null || !durableBeans.isEmpty()) {
      union.addAll(getOrBuildDurableDispatcher().actionIds());
    }
    return Collections.unmodifiableSet(union);
  }

  public Set<String> getRegisteredDurableActionIds() {
    return getOrBuildDurableDispatcher().actionIds();
  }

  public void listenWithDispatcher() {
    WorkflowDispatcher d = getOrBuildDispatcher();
    DurableDispatcher dd = getOrBuildDurableDispatcher();
    PojoStructMapper mapper = new PojoStructMapper();
    listen(action -> handleActionWithDurableRouting(action, d, dd, mapper));
  }

  private void handleActionWithDurableRouting(
      DispatcherProto.AssignedAction action,
      WorkflowDispatcher d,
      DurableDispatcher dd,
      PojoStructMapper mapper) {
    Map<String, String> traceparentCarrier =
        TraceContextPropagator.parseAdditionalMetadata(action.getAdditionalMetadata());
    TraceContext parent =
        traceparentCarrier.isEmpty()
            ? null
            : getTraceContextPropagator().extractTraceContext(traceparentCarrier);

    ObservationRegistry registry = observationRegistry;
    Observation observation = null;
    if (registry != null) {

      observation =
          Observation.createNotStarted(
                  HatchetObservationHandler.STEP_RUN_OBSERVATION_NAME, registry)
              .contextualName(
                  HatchetObservationHandler.STEP_RUN_OBSERVATION_NAME + " " + action.getActionId());
      if (parent != null) {
        observation.lowCardinalityKeyValue("hatchet.parent_trace_id", parent.traceId());

        observation.getContext().put(HatchetObservationHandler.PARENT_CONTEXT_KEY, parent);
      }

      putHatchetAttributeIfPresent(observation, HatchetOtelAttributes.WORKER_ID, workerId);
      putHatchetAttributeIfPresent(
          observation, HatchetOtelAttributes.WORKFLOW_RUN_ID, action.getWorkflowRunId());
      putHatchetAttributeIfPresent(
          observation, HatchetOtelAttributes.ACTION_ID, action.getActionId());
      putHatchetAttributeIfPresent(observation, HatchetOtelAttributes.JOB_ID, action.getJobId());
      putHatchetAttributeIfPresent(
          observation, HatchetOtelAttributes.JOB_RUN_ID, action.getJobRunId());
      putHatchetAttributeIfPresent(observation, HatchetOtelAttributes.TASK_ID, action.getTaskId());
      putHatchetAttributeIfPresent(
          observation, HatchetOtelAttributes.TASK_RUN_EXTERNAL_ID, action.getTaskRunExternalId());

      if (log.isDebugEnabled()) {
        log.debug(
            "[hatchet-observation] bootstrap loaded hatchet.* attrs actionId={} workflowRunId={} workerId={}",
            action.getActionId(),
            action.getWorkflowRunId(),
            workerId);
      }
      observation.start();
    }
    String actionId = action.getActionId();
    try {
      if (dd.actionIds().contains(actionId)) {
        handleDurableAction(action, dd, mapper);
      } else {
        handleAction(action, d, mapper);
      }
    } catch (RuntimeException e) {
      if (observation != null) {
        observation.error(e);
      }
      throw e;
    } finally {
      if (observation != null) {
        observation.stop();
      }
    }
  }

  private static void putHatchetAttributeIfPresent(
      Observation observation, String key, String value) {
    if (value == null || value.isEmpty()) {
      return;
    }
    observation.lowCardinalityKeyValue(key, value);
  }

  @SuppressFBWarnings("THROWS_METHOD_THROWS_RUNTIMEEXCEPTION")
  private void handleDurableAction(
      DispatcherProto.AssignedAction action, DurableDispatcher dd, PojoStructMapper mapper) {
    Action a;
    try {
      a = Action.fromAssigned(action);
    } catch (RuntimeException e) {
      sendStepEvent(
          action,
          DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_FAILED,
          "action adapter failed: " + e.getMessage(),
          null,
          isPermanentFailure(e));
      throw e;
    }
    Map<String, String> initialOverrides = Map.of();
    Map<String, String> initialParents = getInitialParents(action, mapper);
    StepContext stepCtx =
        new StepContext(a, mapper, new HashMap<>(initialOverrides), new HashMap<>(initialParents));

    String taskRunExternalId = stepCtx.taskRunExternalId();

    int invocationCount = a.durableTaskInvocationCount() > 0 ? a.durableTaskInvocationCount() : 1;
    boolean replaying = invocationCount > 1;

    V1DurableWaitChannel channel = v1WaitChannel;
    if (channel == null) {
      String id = action.getActionId();

      sendStepEvent(
          action,
          DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_FAILED,
          "v1 wait channel not started",
          null,
          false);
      throw new HatchetStateException(
          "v1 wait channel not started for durable task actionId=" + id);
    }

    ChildSpawner spawner = getOrBuildChildSpawner();
    DurableRunThread run = new DurableRunThread(Thread.currentThread());
    DurableContext ctx =
        new DurableContext(
            stepCtx,
            new PerTaskDurableWaitChannel(
                channel, taskRunExternalId, invocationCount, run::markEvicted),
            replaying,
            spawner);
    sendStepEvent(
        action, DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_STARTED, null, null, false);

    String evictionKey = taskRunExternalId + ":" + invocationCount;
    DurableEvictionManager manager = durableEvictionManager;
    if (manager != null) {

      EvictionPolicy policy = dd.evictionPolicy(action.getActionId());
      manager.registerRun(evictionKey, stepCtx.taskRunExternalId(), invocationCount, policy);
    }
    durableRunThreads.put(evictionKey, run);
    try {
      Object result = dd.dispatchWithResult(ctx);
      if (run.evicted()) {

        log.info(
            "durable run returned after eviction, completion report skipped: key={} actionId={}",
            evictionKey,
            action.getActionId());
        return;
      }
      String resultJson = result != null ? mapper.toJson(result) : null;
      sendStepEvent(
          action,
          DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_COMPLETED,
          null,
          resultJson,
          false);
    } catch (RuntimeException e) {
      if (run.evicted()) {

        log.info(
            "durable run exited by eviction, failure report skipped: key={} actionId={} cause={}",
            evictionKey,
            action.getActionId(),
            e.getMessage());
        return;
      }
      sendStepEvent(
          action,
          DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_FAILED,
          e.getMessage() == null ? e.getClass().getName() : e.getMessage(),
          null,
          isPermanentFailure(e));
      throw e;
    } finally {

      durableRunThreads.remove(evictionKey);
      if (manager != null) {
        manager.unregisterRun(evictionKey);
      }
    }
  }

  private ChildSpawner getOrBuildChildSpawner() {
    ChildSpawner cs = childSpawner;
    if (cs != null) {
      return cs;
    }
    synchronized (dispatcherLock) {
      if (childSpawner == null) {
        PojoStructMapper mapper = new PojoStructMapper();

        childSpawner =
            new ChildSpawner(
                WorkflowServiceGrpc.newBlockingV2Stub(channel),
                AdminServiceGrpc.newBlockingV2Stub(channel),
                mapper,
                100L,
                0L,
                com.wxcount.hatchet.sdk.TraceContextPropagator.noOp());
      }
      return childSpawner;
    }
  }

  private DurableDispatcher getOrBuildDurableDispatcher() {
    DurableDispatcher dd = durableDispatcher;
    if (dd != null) {
      return dd;
    }
    synchronized (dispatcherLock) {
      if (durableDispatcher == null) {
        durableDispatcher = new DurableDispatcher(List.copyOf(durableBeans));

        Set<String> stepIds = getOrBuildDispatcher().actionIds();
        for (String durableId : durableDispatcher.actionIds()) {
          if (stepIds.contains(durableId)) {
            throw new HatchetStateException(
                "actionId '"
                    + durableId
                    + "' registered by both @Step and @DurableTask (cross-dispatcher ambiguity); "
                    + "actionId must be unique across both dispatchers");
          }
        }
      }
      return durableDispatcher;
    }
  }

  @SuppressFBWarnings("THROWS_METHOD_THROWS_RUNTIMEEXCEPTION")
  private void handleAction(
      DispatcherProto.AssignedAction action, WorkflowDispatcher d, PojoStructMapper mapper) {
    Action a;
    try {
      a = Action.fromAssigned(action);
    } catch (RuntimeException e) {
      sendStepEvent(
          action,
          DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_FAILED,
          "action adapter failed: " + e.getMessage(),
          null,
          isPermanentFailure(e));
      throw e;
    }

    log.info("actionPayload for {}: {}", action.getActionId(), action.getActionPayload());
    Map<String, String> initialOverrides = Map.of();
    Map<String, String> initialParents = getInitialParents(action, mapper);
    log.info("initialParents for {}: {}", action.getActionId(), initialParents);
    StepContext ctx =
        new StepContext(a, mapper, new HashMap<>(initialOverrides), new HashMap<>(initialParents));
    sendStepEvent(
        action, DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_STARTED, null, null, false);
    try {
      Object result = d.dispatchWithResult(ctx);

      String resultJson = result != null ? mapper.toJson(result) : null;
      sendStepEvent(
          action,
          DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_COMPLETED,
          null,
          resultJson,
          false);
    } catch (RuntimeException e) {
      sendStepEvent(
          action,
          DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_FAILED,
          e.getMessage() == null ? e.getClass().getName() : e.getMessage(),
          null,
          isPermanentFailure(e));
      throw e;
    }
  }

  private WorkflowDispatcher getOrBuildDispatcher() {
    WorkflowDispatcher d = dispatcher;
    if (d != null) {
      return d;
    }
    synchronized (dispatcherLock) {
      if (dispatcher == null) {
        dispatcher = new WorkflowDispatcher(List.copyOf(workflowBeans));
      }
      return dispatcher;
    }
  }

  private static Map<String, String> getInitialParents(
      DispatcherProto.AssignedAction action, PojoStructMapper mapper) {
    String payload = action.getActionPayload();
    if (payload == null || payload.isBlank()) {
      return Map.of();
    }
    try {
      return mapper.extractParentsFromEnvelope(payload);
    } catch (com.wxcount.hatchet.sdk.HatchetMappingException e) {
      log.warn(
          "extractParentsFromEnvelope failed (actionId={}): {}",
          action.getActionId(),
          e.getMessage());
      return Map.of();
    }
  }

  private void sendStepEvent(
      DispatcherProto.AssignedAction action,
      DispatcherProto.StepActionEventType eventType,
      String errorMessage,
      String outputPayload,
      boolean shouldNotRetry) {
    Instant now = Instant.now();
    Timestamp ts =
        Timestamp.newBuilder().setSeconds(now.getEpochSecond()).setNanos(now.getNano()).build();
    DispatcherProto.StepActionEvent.Builder builder =
        DispatcherProto.StepActionEvent.newBuilder()
            .setWorkerId(workerId)
            .setJobId(action.getJobId())
            .setJobRunId(action.getJobRunId())
            .setTaskId(action.getTaskId())
            .setTaskRunExternalId(action.getTaskRunExternalId())
            .setActionId(action.getActionId())
            .setEventTimestamp(ts)
            .setEventType(eventType)
            .setShouldNotRetry(shouldNotRetry);

    if (outputPayload != null) {
      builder.setEventPayload(outputPayload);
    } else if (errorMessage != null) {
      builder.setEventPayload(errorMessage);
    }
    try {
      DispatcherGrpc.newBlockingStub(channel)
          .withDeadlineAfter(5, TimeUnit.SECONDS)
          .sendStepActionEvent(builder.build());
    } catch (RuntimeException e) {
      log.warn("sendStepActionEvent failed (eventType={})", eventType, e);
    }
  }

  static boolean isPermanentFailure(Throwable t) {
    Throwable current = t;
    while (current != null) {
      if (current instanceof EasyDocPermanentException) {
        return true;
      }
      current = current.getCause();
    }
    return false;
  }

  public void listen(Consumer<DispatcherProto.AssignedAction> handler) {
    if (!registered) {
      throw new HatchetStateException("must register before listen");
    }
    if (!listening.compareAndSet(false, true)) {
      throw new HatchetStateException("already listening");
    }

    DurableWaitHook evictionHook = startDurableEviction();

    startV1Stream(evictionHook);
    StreamObserver<DispatcherProto.AssignedAction> responseObserver =
        new StreamObserver<>() {
          @Override
          public void onNext(DispatcherProto.AssignedAction action) {
            log.info(
                "DEBUG onNext received: actionId={} taskRunExternalId={} payloadLen={}",
                action.getActionId(),
                action.getTaskRunExternalId(),
                action.getActionPayload() == null ? 0 : action.getActionPayload().length());
            if (!streamActive) {
              log.info("ignoring action after stopListen: actionId={}", action.getActionId());
              return;
            }

            Instant receivedAt = Instant.now();
            HatchetMetrics mx = metrics;
            if (mx != null) {
              mx.incrementWorkerLoad();
            }
            Thread.startVirtualThread(
                () -> {
                  activeVirtualThreads.add(Thread.currentThread());
                  Instant dispatchedAt = Instant.now();
                  if (mx != null) {
                    mx.recordEventloopBlockedTime(Duration.between(receivedAt, dispatchedAt));
                  }
                  Instant taskStart = dispatchedAt;
                  try {
                    handler.accept(action);
                  } catch (RuntimeException e) {
                    log.warn("worker handler threw for actionId={}", action.getActionId(), e);
                  } finally {
                    activeVirtualThreads.remove(Thread.currentThread());
                    if (mx != null) {
                      mx.recordTaskDuration(Duration.between(taskStart, Instant.now()));
                    }
                  }
                });
          }

          @Override
          public void onError(Throwable t) {
            log.warn("listen stream error", t);
            listening.set(false);
            streamActive = false;
          }

          @Override
          public void onCompleted() {
            log.info("listen stream completed by engine");
            listening.set(false);
            streamActive = false;
          }
        };
    this.streamActive = true;
    DispatcherProto.WorkerListenRequest request =
        DispatcherProto.WorkerListenRequest.newBuilder().setWorkerId(workerId).build();
    log.info("listen starting: workerId={}", workerId);
    asyncStub.listen(request, responseObserver);
    log.info("listen stream registered with engine: workerId={}", workerId);
  }

  private DurableWaitHook startDurableEviction() {
    EngineVersionProbe probe = engineVersionProbe;
    if (probe == null) {

      probe = probeEngineVersionSelf();
      if (probe == null) {

        return null;
      }
    }
    if (!probe.supportsDurableEviction()) {

      return null;
    }
    DurableEvictionManager manager =
        new DurableEvictionManager(
            durableSlots,
            this::cancelDurableRun,
            this::requestEvictFromEngine,
            DurableEvictionConfig.defaults(),
            java.time.Clock.systemUTC());
    manager.start();
    this.durableEvictionManager = manager;
    log.info(
        "durable eviction manager started (engineVersion supports durable eviction): durableSlots={}",
        durableSlots);

    return new DurableWaitHook() {
      @Override
      public void onWaitStart(
          String taskId, int invocationCount, String waitKind, String resourceId) {
        manager.markWaiting(taskId + ":" + invocationCount, waitKind, resourceId);
      }

      @Override
      public void onWaitEnd(String taskId, int invocationCount) {
        manager.markActive(taskId + ":" + invocationCount);
      }

      @Override
      public void onServerEvict(String taskId, int invocationCount) {

        manager.handleServerEviction(taskId, invocationCount);
      }

      @Override
      public boolean isEvicting(String taskId, int invocationCount) {

        DurableRunThread current = durableRunThreads.get(taskId + ":" + invocationCount);
        return current != null && current.evicted();
      }
    };
  }

  private EngineVersionProbe probeEngineVersionSelf() {
    try {
      DispatcherProto.GetVersionResponse response =
          blockingStub
              .withDeadlineAfter(5, TimeUnit.SECONDS)
              .getVersion(DispatcherProto.GetVersionRequest.newBuilder().build());
      String version = response.getVersion();
      if (version == null || version.isBlank()) {
        log.warn(
            "unable to probe engine version: GetVersion returned blank version; "
                + "durable eviction will not be enabled (fail-open)");
        return null;
      }
      try {
        return new EngineVersionProbe(version);
      } catch (HatchetStateException e) {

        log.warn(
            "unable to parse engine version '{}': {}; durable eviction will not be enabled (fail-open)",
            version,
            e.getMessage());
        return null;
      }
    } catch (RuntimeException e) {

      log.warn(
          "GetVersion RPC failed, unable to probe engine version; "
              + "durable eviction will not be enabled (fail-open): {}",
          e.getMessage());
      return null;
    }
  }

  private void cancelDurableRun(String key) {
    DurableRunThread run = durableRunThreads.get(key);
    if (run != null) {
      run.evict();
      log.info("durable run cancelled (evicted): key={}", key);
    }

  }

  private void requestEvictFromEngine(String key, DurableRunRecord record) {
    V1DurableWaitChannel ch = v1WaitChannel;
    if (ch == null) {

      throw new HatchetRpcException(
          "v1 wait channel not started, cannot send evict_invocation for key=" + key, null);
    }
    try {
      ch.sendEvictInvocation(
          record.durableTaskExternalId(), record.invocationCount(), record.evictionReason());
    } catch (HatchetStateException e) {

      throw new HatchetRpcException(
          "evict_invocation could not be sent for key=" + key + ": " + e.getMessage(), e);
    }
  }

  private void startV1Stream(DurableWaitHook evictionHook) {
    if (v1WaitChannel != null) {
      return;
    }
    V1DispatcherGrpc.V1DispatcherStub v1Stub = V1DispatcherGrpc.newStub(channel);
    V1DurableWaitChannel channel = new V1DurableWaitChannel(v1Stub, workerId, evictionHook);
    try {
      channel.start();
      this.v1WaitChannel = channel;
      log.info("v1 DurableTask stream started: workerId={}", workerId);
    } catch (HatchetStateException e) {

      StatusRuntimeException sre = findStatusRuntimeExceptionInChain(e);
      if (sre != null && sre.getStatus().getCode() == io.grpc.Status.Code.UNIMPLEMENTED) {

        log.warn(
            "v1 DurableTask stream not available (engine may be older): {}", sre.getMessage(), sre);
      } else if (sre != null) {

        throw sre;
      } else {

        throw e;
      }
    }
  }

  private static StatusRuntimeException findStatusRuntimeExceptionInChain(Throwable t) {
    Throwable current = t;
    while (current != null) {
      if (current instanceof StatusRuntimeException sre) {
        return sre;
      }
      current = current.getCause();
    }
    return null;
  }

  private void stopV1Stream() {
    DurableEvictionManager manager = durableEvictionManager;
    if (manager != null) {

      int evicted = manager.evictAllWaiting();
      if (evicted > 0) {
        log.info("evicted {} waiting durable run(s) during shutdown", evicted);
      }
      durableEvictionManager = null;
    }
    V1DurableWaitChannel ch = v1WaitChannel;
    if (ch != null) {
      ch.stop();
      v1WaitChannel = null;
      log.info("v1 DurableTask stream stopped");
    }
  }

  public CompletableFuture<Void> stopListen() {
    return stopListen(DEFAULT_DRAIN_TIMEOUT_SECONDS);
  }

  public CompletableFuture<Void> stopListen(long timeoutSeconds) {
    streamActive = false;
    stopV1Stream();
    return CompletableFuture.runAsync(
        () -> {
          List<Thread> snapshot = new ArrayList<>(activeVirtualThreads);
          for (Thread t : snapshot) {
            try {
              t.join(timeoutSeconds * 1000);
              if (t.isAlive()) {
                log.warn("virtual thread did not finish within drain timeout: {}", t.getName());
              }
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
              return;
            }
          }
          listening.set(false);
        });
  }

  public String getWorkerId() {
    return workerId;
  }

  public String getTenantId() {
    return tenantId;
  }

  public String getWorkerName() {
    return workerName;
  }

  public boolean isRegistered() {
    return registered;
  }

  public boolean isListening() {
    return listening.get();
  }

  public int getActiveVirtualThreadCount() {
    return activeVirtualThreads.size();
  }

  public synchronized void close() {
    stopHeartbeat();
    stopV1Stream();
    if (listening.get()) {
      stopListen(DEFAULT_DRAIN_TIMEOUT_SECONDS);
    }
    registered = false;
  }

  public CompletableFuture<Void> shutdownGracefully(Duration timeout) {
    return stopListen(timeout.getSeconds())
        .thenRun(
            () -> {
              stopHeartbeat();
              registered = false;
            });
  }

  public synchronized void startHeartbeat(Duration interval) {
    if (interval == null || interval.isZero() || interval.isNegative()) {
      throw new HatchetArgumentException("interval must be positive: " + interval);
    }
    if (!registered) {
      throw new HatchetStateException("must register before heartbeat");
    }
    if (heartbeatSchedule != null) {
      throw new HatchetStateException("heartbeat already started");
    }
    heartbeatExecutor =
        Executors.newSingleThreadScheduledExecutor(
            r -> {
              Thread t = Thread.ofVirtual().unstarted(r);
              t.setName("hatchet-heartbeat-" + workerId);
              t.setDaemon(true);
              return t;
            });
    long initialDelayMs = 0L;
    long periodMs = interval.toMillis();
    heartbeatSchedule =
        heartbeatExecutor.scheduleAtFixedRate(
            this::sendHeartbeatOnce, initialDelayMs, periodMs, TimeUnit.MILLISECONDS);
    log.info("heartbeat started: interval={} workerId={}", interval, workerId);
  }

  @SuppressWarnings("PMD.CloseResource")
  public synchronized void stopHeartbeat() {
    ScheduledFuture<?> schedule = heartbeatSchedule;
    if (schedule != null) {
      schedule.cancel(false);
      heartbeatSchedule = null;
    }
    ScheduledExecutorService executor = heartbeatExecutor;
    if (executor != null) {
      executor.shutdownNow();
      try {
        if (!executor.awaitTermination(2, TimeUnit.SECONDS)) {
          log.warn("heartbeat executor did not terminate cleanly");
        }
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      heartbeatExecutor = null;
    }
  }

  private void sendHeartbeatOnce() {
    try {
      Instant now = Instant.now();
      Timestamp ts =
          Timestamp.newBuilder().setSeconds(now.getEpochSecond()).setNanos(now.getNano()).build();
      DispatcherProto.HeartbeatRequest request =
          DispatcherProto.HeartbeatRequest.newBuilder()
              .setWorkerId(workerId)
              .setHeartbeatAt(ts)
              .build();
      DispatcherGrpc.newBlockingStub(channel)
          .withDeadlineAfter(5, TimeUnit.SECONDS)
          .heartbeat(request);
    } catch (RuntimeException e) {
      log.warn("heartbeat RPC failed (will retry next tick): {}", e.getMessage(), e);
    }
  }

  ManagedChannel getChannelForTesting() {
    return channel;
  }

  DispatcherGrpc.DispatcherBlockingStub getBlockingStubForTesting() {
    return blockingStub;
  }

  private static final class DurableRunThread {

    private final Thread thread;
    private final AtomicBoolean evicted = new AtomicBoolean(false);

    private DurableRunThread(Thread thread) {
      this.thread = thread;
    }

    private void evict() {
      markEvicted();
      thread.interrupt();
    }

    private void markEvicted() {
      evicted.set(true);
    }

    private boolean evicted() {
      return evicted.get();
    }
  }

  public record RegisterResult(String workerId, String tenantId, String workerName) {}
}
