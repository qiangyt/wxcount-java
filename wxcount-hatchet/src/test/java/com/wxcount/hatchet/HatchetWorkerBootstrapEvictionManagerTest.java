/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.dispatcher.DispatcherGrpc;
import com.hatchet.dispatcher.DispatcherProto;
import com.hatchet.v1.dispatcher.V1DispatcherGrpc;
import com.hatchet.v1.dispatcher.V1DispatcherProto;
import com.wxcount.hatchet.sdk.DurableContext;
import com.wxcount.hatchet.sdk.DurableTask;
import com.wxcount.hatchet.sdk.HatchetRunEvictedException;
import com.wxcount.hatchet.sdk.Workflow;
import com.wxcount.hatchet.sdk.internal.DurableEvictionManager;
import com.wxcount.hatchet.sdk.internal.DurableRunRecord;
import com.wxcount.hatchet.sdk.internal.EngineVersionProbe;
import io.grpc.ManagedChannel;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import io.grpc.testing.GrpcCleanupRule;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.junit.Rule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class HatchetWorkerBootstrapEvictionManagerTest {

  @Rule public final GrpcCleanupRule grpcCleanup = new GrpcCleanupRule();

  private EvictionFakeDispatcher fakeDispatcher;
  private EvictionFakeV1Dispatcher fakeV1Dispatcher;
  private ManagedChannel channel;

  @BeforeEach
  void setup() throws IOException {
    fakeDispatcher = new EvictionFakeDispatcher();
    fakeV1Dispatcher = new EvictionFakeV1Dispatcher();
    String serverName = "hatchet-eviction-test-" + UUID.randomUUID();
    grpcCleanup.register(
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(fakeDispatcher)
            .addService(fakeV1Dispatcher)
            .build()
            .start());
    channel =
        grpcCleanup.register(InProcessChannelBuilder.forName(serverName).directExecutor().build());
  }

  @AfterEach
  void teardown() {

  }

  private HatchetWorkerBootstrap newBootstrapWithProbe(String engineVersion) {
    HatchetWorkerBootstrap bootstrap = new HatchetWorkerBootstrap(channel);

    bootstrap.setEngineVersionProbe(new EngineVersionProbe(engineVersion));
    bootstrap.register("eviction-worker", List.of("task:a"), List.of());
    return bootstrap;
  }

  @Nested
  class VersionGate {

    @Test
    void listen_whenEngineSupportsEviction_createsAndStartsManager() throws Exception {
      HatchetWorkerBootstrap bootstrap = newBootstrapWithProbe("v0.80.0");
      try {
        bootstrap.listen(action -> {});

        DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();
        assertThat(manager)
            .as("manager should be created (engine v0.80.0 supports durable eviction)")
            .isNotNull();
      } finally {
        bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);
      }
    }

    @Test
    void listen_whenEngineDoesNotSupportEviction_doesNotCreateManager() throws Exception {
      HatchetWorkerBootstrap bootstrap = newBootstrapWithProbe("v0.79.0");
      try {
        bootstrap.listen(action -> {});

        DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();
        assertThat(manager)
            .as(
                "manager should not be created (engine v0.79.0 does not support durable eviction, fail-open)")
            .isNull();
      } finally {
        bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);
      }
    }

    @Test
    void listen_withoutProbe_doesNotCreateManagerBackwardCompat() throws Exception {
      HatchetWorkerBootstrap bootstrap = new HatchetWorkerBootstrap(channel);
      try {
        bootstrap.register("legacy-worker", List.of("task:a"), List.of());
        bootstrap.listen(action -> {});

        DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();
        assertThat(manager)
            .as(
                "manager should not be created when no probe is injected (fail-open, backward compatible)")
            .isNull();
      } finally {
        bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);
      }
    }
  }

  @Nested
  class ManagerLifecycle {

    @Test
    void shutdownGracefully_whenManagerActive_stopsManager() throws Exception {
      HatchetWorkerBootstrap bootstrap = newBootstrapWithProbe("v0.80.0");
      bootstrap.listen(action -> {});
      DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();
      assertThat(manager).as("manager should be created").isNotNull();
      assertThat(manager.isRunning())
          .as("manager should be in running state after listen (start already called)")
          .isTrue();

      bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);

      assertThat(manager.isRunning())
          .as("manager.isRunning() must be false after shutdownGracefully (worker has stopped it)")
          .isFalse();
    }

    @Test
    void stopListen_stopsManager() throws Exception {
      HatchetWorkerBootstrap bootstrap = newBootstrapWithProbe("v0.80.0");
      try {
        bootstrap.listen(action -> {});
        DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();
        assertThat(manager).isNotNull();
        assertThat(manager.isRunning())
            .as("manager should be in running state after listen")
            .isTrue();

        CompletableFuture<Void> drainFuture = bootstrap.stopListen();
        drainFuture.get(5, TimeUnit.SECONDS);

        assertThat(manager.isRunning())
            .as(
                "manager.isRunning() must be false after stopListen (manager stopped as a companion resource of listen)")
            .isFalse();
      } finally {
        bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);
      }
    }
  }

  @Nested
  class EngineVersionSelfProbe {

    @Test
    void listen_withoutInjectedProbe_getVersionReturnsV0_80_createsManager() throws Exception {
      fakeDispatcher.setEngineVersion("v0.80.0");
      HatchetWorkerBootstrap bootstrap = new HatchetWorkerBootstrap(channel);
      try {
        bootstrap.register("self-probe-worker", List.of("task:a"), List.of());

        bootstrap.listen(action -> {});

        DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();
        assertThat(manager)
            .as(
                "no injected probe + GetVersion returns v0.80.0 -> self-probe should construct a probe and create the manager "
                    + "(before the fix this path had manager=null, the whole eviction batch was dead code)")
            .isNotNull();
        assertThat(manager.isRunning())
            .as("manager should have started after successful self-probe")
            .isTrue();
      } finally {
        bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);
      }
    }

    @Test
    void listen_withoutInjectedProbe_getVersionReturnsV0_79_doesNotCreateManager()
        throws Exception {
      fakeDispatcher.setEngineVersion("v0.79.0");
      HatchetWorkerBootstrap bootstrap = new HatchetWorkerBootstrap(channel);
      try {
        bootstrap.register("self-probe-old-worker", List.of("task:a"), List.of());
        bootstrap.listen(action -> {});

        DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();
        assertThat(manager)
            .as(
                "self-probed v0.79.0 (< v0.80.0 threshold) -> supportsDurableEviction()=false -> fail-open, no manager created")
            .isNull();
      } finally {
        bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);
      }
    }

    @Test
    void listen_withoutInjectedProbe_getVersionUnimplemented_failOpenNoManager() throws Exception {

      HatchetWorkerBootstrap bootstrap = new HatchetWorkerBootstrap(channel);
      try {
        bootstrap.register("self-probe-legacy-worker", List.of("task:a"), List.of());

        bootstrap.listen(action -> {});

        DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();
        assertThat(manager)
            .as(
                "GetVersion UNIMPLEMENTED -> self-probe failed -> fail-open (manager=null, no error)")
            .isNull();
      } finally {
        bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);
      }
    }

    @Test
    void listen_withoutInjectedProbe_getVersionUnparseable_failOpenNoManager() throws Exception {
      fakeDispatcher.setEngineVersion("unknown-dev-build");
      HatchetWorkerBootstrap bootstrap = new HatchetWorkerBootstrap(channel);
      try {
        bootstrap.register("self-probe-unparseable-worker", List.of("task:a"), List.of());
        bootstrap.listen(action -> {});

        DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();
        assertThat(manager)
            .as(
                "GetVersion returns non-semver -> EngineVersionProbe construction failed -> fail-open (manager=null)")
            .isNull();
      } finally {
        bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);
      }
    }

    @Test
    void listen_withInjectedProbe_skipsSelfProbe() throws Exception {

      HatchetWorkerBootstrap bootstrap = new HatchetWorkerBootstrap(channel);
      try {
        bootstrap.setEngineVersionProbe(new EngineVersionProbe("v0.80.0"));
        bootstrap.register("injected-probe-worker", List.of("task:a"), List.of());
        bootstrap.listen(action -> {});

        DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();

        assertThat(manager)
            .as(
                "injected probe should skip GetVersion self-probe and gate directly with the injected probe (manager should be created)")
            .isNotNull();
      } finally {
        bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);
      }
    }
  }

  @Nested
  class DurableRunWrap {

    @Test
    @Timeout(value = 15, unit = TimeUnit.SECONDS)
    void durableDispatch_registersRunBeforeDispatchAndUnregistersAfter() throws Exception {

      CountDownLatch handlerEntered = new CountDownLatch(1);
      CountDownLatch releaseHandler = new CountDownLatch(1);
      RecordingDurableTask bean = new RecordingDurableTask();
      bean.setHandler(
          ctx -> {
            handlerEntered.countDown();

            try {
              releaseHandler.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
              throw new IllegalStateException("releaseHandler.await interrupted", e);
            }
          });

      HatchetWorkerBootstrap bootstrap = newBootstrapWithDurableTask(bean);
      bootstrap.listenWithDispatcher();
      fakeDispatcher.awaitListened();
      DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();
      assertThat(manager)
          .as("engine v0.80.0 supports durable eviction, manager must be created")
          .isNotNull();

      String taskRunExternalId = "task-run-wrap-1";
      int invocationCount = 1;
      String expectedKey = taskRunExternalId + ":" + invocationCount;
      fakeDispatcher.pushDurableAction(
          RecordingDurableTask.ACTION_ID, taskRunExternalId, invocationCount, "{}");

      assertThat(handlerEntered.await(5, TimeUnit.SECONDS))
          .as("durable task handler should be invoked (actionId hit the durable dispatcher)")
          .isTrue();

      Optional<DurableRunRecord> duringDispatch = manager.cache().get(expectedKey);
      assertThat(duringDispatch)
          .as(
              "manager.cache().get(key) must be non-empty during dispatch (registerRun already called before the handler)")
          .isPresent();
      assertThat(duringDispatch.get().invocationCount())
          .as("cache record invocationCount should match the value dispatched by the engine")
          .isEqualTo(invocationCount);

      assertThat(duringDispatch.get().evictionPolicy().ttl())
          .as(
              "cache record evictionPolicy.ttl should be the per-workflow TTL (42s), not the default 900s")
          .isEqualTo(Duration.ofSeconds(RecordingDurableTask.EXPECTED_EVICTION_TTL_SECONDS))
          .isNotEqualTo(Duration.ofMinutes(15));

      releaseHandler.countDown();

      await()
          .atMost(5, TimeUnit.SECONDS)
          .untilAsserted(
              () ->
                  assertThat(manager.cache().get(expectedKey))
                      .as(
                          "manager.cache().get(key) must be empty after dispatch completes (unregisterRun already called in finally)")
                      .isEmpty());

      bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);
    }

    @Test
    @Timeout(value = 15, unit = TimeUnit.SECONDS)
    void durableDispatch_handlerThrows_stillUnregistersRun() throws Exception {
      CountDownLatch handlerEntered = new CountDownLatch(1);
      RecordingDurableTask bean = new RecordingDurableTask();
      bean.setHandler(
          ctx -> {
            handlerEntered.countDown();
            throw new IllegalStateException("durable handler boom");
          });

      HatchetWorkerBootstrap bootstrap = newBootstrapWithDurableTask(bean);
      bootstrap.listenWithDispatcher();
      fakeDispatcher.awaitListened();
      DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();
      assertThat(manager).isNotNull();

      String taskRunExternalId = "task-run-wrap-2";
      int invocationCount = 1;
      String expectedKey = taskRunExternalId + ":" + invocationCount;
      fakeDispatcher.pushDurableAction(
          RecordingDurableTask.ACTION_ID, taskRunExternalId, invocationCount, "{}");

      assertThat(handlerEntered.await(5, TimeUnit.SECONDS)).isTrue();

      await()
          .atMost(5, TimeUnit.SECONDS)
          .untilAsserted(
              () ->
                  assertThat(manager.cache().get(expectedKey))
                      .as(
                          "manager.cache().get(key) must be empty after the handler throws (unregisterRun called in finally)")
                      .isEmpty());

      bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);
    }
  }

  @Nested
  class ServerEvictWiring {

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void serverEvict_duringWait_invokesManagerHandleServerEviction() throws Exception {
      CountDownLatch handlerEnteredWait = new CountDownLatch(1);
      CountDownLatch releaseHandler = new CountDownLatch(1);
      AtomicReference<Throwable> handlerError = new AtomicReference<>();
      RecordingDurableTask bean = new RecordingDurableTask();
      bean.setHandler(
          ctx -> {
            try {
              handlerEnteredWait.countDown();

              ctx.sleepFor(Duration.ofMinutes(5));
            } catch (Throwable t) {
              handlerError.set(t);
              throw t;
            }
          });

      HatchetWorkerBootstrap bootstrap = newBootstrapWithDurableTask(bean);
      bootstrap.listenWithDispatcher();
      fakeDispatcher.awaitListened();
      DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();
      assertThat(manager).as("manager must be created (v0.80.0 probe injected)").isNotNull();

      String taskRunExternalId = "task-run-serverevict-1";
      int invocationCount = 1;
      String expectedKey = taskRunExternalId + ":" + invocationCount;
      fakeDispatcher.pushDurableAction(
          RecordingDurableTask.ACTION_ID, taskRunExternalId, invocationCount, "{}");

      assertThat(handlerEnteredWait.await(5, TimeUnit.SECONDS))
          .as("durable handler should have entered sleepFor (waitFor already sent)")
          .isTrue();

      assertThat(fakeV1Dispatcher.awaitWaitFor(taskRunExternalId, invocationCount, 3000L))
          .as("wait_for request should have reached the fake v1 server")
          .isNotNull();

      Optional<DurableRunRecord> waitingRecord = manager.cache().get(expectedKey);
      assertThat(waitingRecord)
          .as(
              "cache record should be non-empty while the handler is in sleepFor (registerRun + markWaiting already in effect)")
          .isPresent();

      fakeV1Dispatcher.pushServerEvict(
          taskRunExternalId, invocationCount, "engine capacity pressure");

      await()
          .atMost(5, TimeUnit.SECONDS)
          .untilAsserted(
              () ->
                  assertThat(manager.cache().get(expectedKey))
                      .as(
                          "after server_evict arrives, manager.handleServerEviction should have been called "
                              + "(cancelLocal + unregisterRun) - cache record must be empty. "
                              + "Before the fix the channel only called failPending and manager.cache kept the residue.")
                      .isEmpty());

      releaseHandler.countDown();
      await()
          .atMost(5, TimeUnit.SECONDS)
          .untilAsserted(
              () ->
                  assertThat(handlerError.get())
                      .as("server_evict should release the handler's wait")
                      .isNotNull()
                      .isInstanceOf(HatchetRunEvictedException.class));

      bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);
    }
  }

  @Nested
  class ShutdownEvictionWiring {

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void shutdownGracefully_withWaitingRun_evictsAllWaiting() throws Exception {
      CountDownLatch handlerEnteredWait = new CountDownLatch(1);
      RecordingDurableTask bean = new RecordingDurableTask();
      bean.setHandler(
          ctx -> {
            handlerEnteredWait.countDown();

            ctx.sleepFor(Duration.ofMinutes(5));
          });

      HatchetWorkerBootstrap bootstrap = newBootstrapWithDurableTask(bean);
      bootstrap.listenWithDispatcher();
      fakeDispatcher.awaitListened();
      DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();
      assertThat(manager).as("manager must be created").isNotNull();

      String taskRunExternalId = "task-run-shutdownevict-1";
      int invocationCount = 1;
      String expectedKey = taskRunExternalId + ":" + invocationCount;
      fakeDispatcher.pushDurableAction(
          RecordingDurableTask.ACTION_ID, taskRunExternalId, invocationCount, "{}");

      assertThat(handlerEnteredWait.await(5, TimeUnit.SECONDS)).isTrue();
      assertThat(fakeV1Dispatcher.awaitWaitFor(taskRunExternalId, invocationCount, 3000L))
          .isNotNull();
      assertThat(manager.cache().get(expectedKey))
          .as("cache record should be non-empty before shutdown (run is in waiting state)")
          .isPresent();

      bootstrap.shutdownGracefully(Duration.ofSeconds(3)).get(8, TimeUnit.SECONDS);

      assertThat(manager.cache().get(expectedKey))
          .as(
              "shutdownGracefully should trigger manager.evictAllWaiting, "
                  + "runs still in waiting must be evicted and cleaned up (cache record empty). "
                  + "Before the fix shutdown only stopped the manager and cache records lingered.")
          .isEmpty();

      assertThat(manager.isRunning())
          .as("evictAllWaiting already stopped the manager internally (aligned with Go m.Stop())")
          .isFalse();
    }
  }

  @Nested
  class EvictedRunReport {

    private HatchetWorkerBootstrap bootstrap;

    private final AtomicReference<Throwable> handlerError = new AtomicReference<>();

    @AfterEach
    void shutdownWorker() throws Exception {
      if (bootstrap != null) {
        bootstrap.shutdownGracefully(Duration.ofSeconds(2)).get(5, TimeUnit.SECONDS);
      }
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void localEviction_duringWait_doesNotReportFailed() throws Exception {
      DurableEvictionManager manager = startWorker(ctx -> ctx.sleepFor(Duration.ofMinutes(5)));
      String taskRunExternalId = "task-run-local-evict-1";
      pushActionAndAwaitWaiting(taskRunExternalId);

      manager.evictAllWaiting();

      awaitRunFinished();
      assertThat(eventTypesFor(taskRunExternalId))
          .as("an evicted run is not a failure: only STARTED may be reported")
          .containsExactly(DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_STARTED);
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void serverEvict_duringWait_doesNotReportFailed() throws Exception {
      startWorker(ctx -> ctx.sleepFor(Duration.ofMinutes(5)));
      String taskRunExternalId = "task-run-server-evict-1";
      pushActionAndAwaitWaiting(taskRunExternalId);

      fakeV1Dispatcher.pushServerEvict(
          taskRunExternalId, 1, "operator run is blocked waiting on durable events");

      awaitRunFinished();
      assertThat(eventTypesFor(taskRunExternalId))
          .as("a run evicted by the engine is not a failure: only STARTED may be reported")
          .containsExactly(DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_STARTED);
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void serverEvict_withoutEvictionManager_doesNotReportFailed() throws Exception {
      startWorkerWithoutEvictionManager(ctx -> ctx.sleepFor(Duration.ofMinutes(5)));
      String taskRunExternalId = "task-run-server-evict-no-manager-1";
      pushActionAndAwaitWaitFor(taskRunExternalId);

      fakeV1Dispatcher.pushServerEvict(
          taskRunExternalId, 1, "operator run is blocked waiting on durable events");

      awaitRunFinished();
      assertThat(handlerError.get())
          .as("without a local cancel the wait can only end with the eviction exception")
          .isInstanceOf(HatchetRunEvictedException.class);
      assertThat(eventTypesFor(taskRunExternalId))
          .as("a run evicted by the engine is not a failure: only STARTED may be reported")
          .containsExactly(DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_STARTED);
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void serverEvict_handlerWrapsException_doesNotReportFailed() throws Exception {
      startWorkerWithoutEvictionManager(
          ctx -> {
            try {
              ctx.sleepFor(Duration.ofMinutes(5));
            } catch (RuntimeException e) {
              throw new IllegalStateException("waiting ended: " + e.getMessage(), e);
            }
          });
      String taskRunExternalId = "task-run-server-evict-wrapped-1";
      pushActionAndAwaitWaitFor(taskRunExternalId);

      fakeV1Dispatcher.pushServerEvict(taskRunExternalId, 1, "stale invocation");

      awaitRunFinished();
      assertThat(handlerError.get())
          .as("the handler should have seen its own wrapped exception")
          .isInstanceOf(IllegalStateException.class);
      assertThat(eventTypesFor(taskRunExternalId))
          .as(
              "an eviction wrapped by the handler is still an eviction: only STARTED may be reported")
          .containsExactly(DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_STARTED);
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void localEviction_handlerSwallowsAndReturns_doesNotReportCompleted() throws Exception {
      AtomicReference<Throwable> swallowed = new AtomicReference<>();
      DurableEvictionManager manager =
          startWorker(
              ctx -> {
                try {
                  ctx.sleepFor(Duration.ofMinutes(5));
                } catch (RuntimeException e) {
                  swallowed.set(e);
                }
              });
      String taskRunExternalId = "task-run-local-evict-swallowed-1";
      pushActionAndAwaitWaiting(taskRunExternalId);

      manager.evictAllWaiting();

      awaitRunFinished();
      assertThat(eventTypesFor(taskRunExternalId))
          .as("an evicted run did not finish: only STARTED may be reported, no COMPLETED")
          .containsExactly(DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_STARTED);
      assertThat(swallowed.get())
          .as("the exception the handler swallowed is the eviction exception")
          .isInstanceOf(HatchetRunEvictedException.class);
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void serverEvict_handlerSwallowsAndReturns_doesNotReportCompleted() throws Exception {
      AtomicReference<Throwable> swallowed = new AtomicReference<>();
      startWorkerWithoutEvictionManager(
          ctx -> {
            try {
              ctx.sleepFor(Duration.ofMinutes(5));
            } catch (RuntimeException e) {
              swallowed.set(e);
            }
          });
      String taskRunExternalId = "task-run-server-evict-swallowed-1";
      pushActionAndAwaitWaitFor(taskRunExternalId);

      fakeV1Dispatcher.pushServerEvict(taskRunExternalId, 1, "stale invocation");

      awaitRunFinished();
      assertThat(eventTypesFor(taskRunExternalId))
          .as(
              "a run evicted by the engine did not finish: only STARTED may be reported, no COMPLETED")
          .containsExactly(DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_STARTED);
      assertThat(swallowed.get())
          .as("the exception the handler swallowed is the eviction exception")
          .isInstanceOf(HatchetRunEvictedException.class);
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void serverEvict_withEvictionManager_handlerSwallowsAndReturns_doesNotReportCompleted()
        throws Exception {
      AtomicReference<Throwable> swallowed = new AtomicReference<>();
      startWorker(
          ctx -> {
            try {
              ctx.sleepFor(Duration.ofMinutes(5));
            } catch (RuntimeException e) {
              swallowed.set(e);
            }
          });
      String taskRunExternalId = "task-run-server-evict-swallowed-mgr-1";
      pushActionAndAwaitWaiting(taskRunExternalId);

      fakeV1Dispatcher.pushServerEvict(
          taskRunExternalId, 1, "operator run is blocked waiting on durable events");

      awaitRunFinished();
      assertThat(eventTypesFor(taskRunExternalId))
          .as(
              "a run evicted by the engine did not finish: only STARTED may be reported, no COMPLETED")
          .containsExactly(DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_STARTED);
      assertThat(swallowed.get())
          .as("the exception the handler swallowed is the eviction exception")
          .isInstanceOf(HatchetRunEvictedException.class);
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void localEviction_duringWait_throwsHatchetRunEvictedException() throws Exception {
      DurableEvictionManager manager = startWorker(ctx -> ctx.sleepFor(Duration.ofMinutes(5)));
      String taskRunExternalId = "task-run-local-evict-type-1";
      pushActionAndAwaitWaiting(taskRunExternalId);

      manager.evictAllWaiting();

      awaitRunFinished();
      assertThat(handlerError.get())
          .as("a wait interrupted by a local eviction must surface as HatchetRunEvictedException")
          .isInstanceOf(HatchetRunEvictedException.class);
      assertThat(eventTypesFor(taskRunExternalId))
          .containsExactly(DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_STARTED);
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void serverEvict_duringWait_throwsHatchetRunEvictedException() throws Exception {
      startWorker(ctx -> ctx.sleepFor(Duration.ofMinutes(5)));
      String taskRunExternalId = "task-run-server-evict-type-1";
      pushActionAndAwaitWaiting(taskRunExternalId);

      fakeV1Dispatcher.pushServerEvict(
          taskRunExternalId, 1, "operator run is blocked waiting on durable events");

      awaitRunFinished();
      assertThat(handlerError.get())
          .as("a wait ended by an engine eviction must surface as HatchetRunEvictedException")
          .isInstanceOf(HatchetRunEvictedException.class);
      assertThat(eventTypesFor(taskRunExternalId))
          .containsExactly(DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_STARTED);
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void handlerThrowsRealError_reportsFailed() throws Exception {
      startWorker(
          ctx -> {
            throw new IllegalStateException("durable handler boom");
          });
      String taskRunExternalId = "task-run-real-error-1";
      pushAction(taskRunExternalId);

      awaitRunFinished();
      assertThat(eventTypesFor(taskRunExternalId))
          .containsExactly(
              DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_STARTED,
              DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_FAILED);
      DispatcherProto.StepActionEvent failed = lastEventFor(taskRunExternalId);
      assertThat(failed.getEventPayload()).isEqualTo("durable handler boom");
      assertThat(failed.getShouldNotRetry()).isFalse();
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void interruptWithoutEviction_reportsFailed() throws Exception {
      startWorker(
          ctx -> {
            Thread.currentThread().interrupt();
            ctx.sleepFor(Duration.ofMinutes(5));
          });
      String taskRunExternalId = "task-run-interrupt-only-1";
      pushAction(taskRunExternalId);

      awaitRunFinished();
      assertThat(eventTypesFor(taskRunExternalId))
          .as("an interrupted wait that was not an eviction is still reported as a failure")
          .containsExactly(
              DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_STARTED,
              DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_FAILED);
      assertThat(lastEventFor(taskRunExternalId).getEventPayload())
          .startsWith("waitFor interrupted for key=");
      assertThat(handlerError.get())
          .as("an interrupt that is not an eviction must not be reported to the handler as one")
          .isNotInstanceOf(HatchetRunEvictedException.class);
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void handlerCompletes_reportsCompleted() throws Exception {
      startWorker(ctx -> ctx.sleepFor(Duration.ofMinutes(5)));
      String taskRunExternalId = "task-run-completes-1";
      pushActionAndAwaitWaiting(taskRunExternalId);

      fakeV1Dispatcher.sendEntryCompleted(taskRunExternalId, 1);

      awaitRunFinished();
      assertThat(eventTypesFor(taskRunExternalId))
          .containsExactly(
              DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_STARTED,
              DispatcherProto.StepActionEventType.STEP_EVENT_TYPE_COMPLETED);
    }

    private DurableEvictionManager startWorker(Consumer<DurableContext> body)
        throws InterruptedException {
      bootstrap = newBootstrapWithDurableTask(recordingBean(body));
      bootstrap.listenWithDispatcher();
      fakeDispatcher.awaitListened();
      DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();
      assertThat(manager).as("manager must be created (v0.80.0 probe injected)").isNotNull();
      return manager;
    }

    private void startWorkerWithoutEvictionManager(Consumer<DurableContext> body)
        throws InterruptedException {
      bootstrap = newBootstrapWithDurableTask(recordingBean(body), "v0.79.0");
      bootstrap.listenWithDispatcher();
      fakeDispatcher.awaitListened();
      assertThat(bootstrap.getDurableEvictionManagerForTesting())
          .as("engine < v0.80 does not support eviction: no manager must be created")
          .isNull();
    }

    private RecordingDurableTask recordingBean(Consumer<DurableContext> body) {
      RecordingDurableTask bean = new RecordingDurableTask();
      bean.setHandler(
          ctx -> {
            try {
              body.accept(ctx);
            } catch (Throwable t) {
              handlerError.set(t);
              throw t;
            }
          });
      return bean;
    }

    private void pushAction(String taskRunExternalId) {
      fakeDispatcher.pushDurableAction(RecordingDurableTask.ACTION_ID, taskRunExternalId, 1, "{}");
    }

    private void pushActionAndAwaitWaitFor(String taskRunExternalId) throws Exception {
      pushAction(taskRunExternalId);
      assertThat(fakeV1Dispatcher.awaitWaitFor(taskRunExternalId, 1, 5000L))
          .as("wait_for should reach the fake v1 server")
          .isNotNull();
    }

    private void pushActionAndAwaitWaiting(String taskRunExternalId) throws Exception {
      pushActionAndAwaitWaitFor(taskRunExternalId);
      DurableEvictionManager manager = bootstrap.getDurableEvictionManagerForTesting();
      await()
          .atMost(5, TimeUnit.SECONDS)
          .untilAsserted(
              () ->
                  assertThat(manager.cache().get(taskRunExternalId + ":1"))
                      .as("the run should be registered in the eviction cache and in waiting state")
                      .hasValueSatisfying(record -> assertThat(record.isWaiting()).isTrue()));
    }

    private void awaitRunFinished() {
      await()
          .atMost(5, TimeUnit.SECONDS)
          .untilAsserted(() -> assertThat(bootstrap.getActiveVirtualThreadCount()).isZero());
    }

    private List<DispatcherProto.StepActionEventType> eventTypesFor(String taskRunExternalId) {
      return eventsFor(taskRunExternalId).stream()
          .map(DispatcherProto.StepActionEvent::getEventType)
          .toList();
    }

    private DispatcherProto.StepActionEvent lastEventFor(String taskRunExternalId) {
      List<DispatcherProto.StepActionEvent> events = eventsFor(taskRunExternalId);
      return events.get(events.size() - 1);
    }

    private List<DispatcherProto.StepActionEvent> eventsFor(String taskRunExternalId) {
      return fakeDispatcher.stepEvents().stream()
          .filter(event -> event.getTaskRunExternalId().equals(taskRunExternalId))
          .toList();
    }
  }

  private HatchetWorkerBootstrap newBootstrapWithDurableTask(RecordingDurableTask bean) {
    return newBootstrapWithDurableTask(bean, "v0.80.0");
  }

  private HatchetWorkerBootstrap newBootstrapWithDurableTask(
      RecordingDurableTask bean, String engineVersion) {
    HatchetWorkerBootstrap bootstrap = new HatchetWorkerBootstrap(channel);
    bootstrap.setEngineVersionProbe(new EngineVersionProbe(engineVersion));
    bootstrap.registerWorkflow(bean);
    bootstrap.register("eviction-wrap-worker", List.of(RecordingDurableTask.ACTION_ID), List.of());
    return bootstrap;
  }

  @SuppressWarnings("NullableProblems")
  static final class EvictionFakeDispatcher extends DispatcherGrpc.DispatcherImplBase {

    private final AtomicReference<StreamObserver<DispatcherProto.AssignedAction>>
        listenObserverRef = new AtomicReference<>();

    private final CountDownLatch listenedLatch = new CountDownLatch(1);

    private final List<DispatcherProto.StepActionEvent> stepEvents = new CopyOnWriteArrayList<>();

    private volatile String engineVersion;

    void setEngineVersion(String version) {
      this.engineVersion = version;
    }

    @Override
    public void getVersion(
        DispatcherProto.GetVersionRequest request,
        StreamObserver<DispatcherProto.GetVersionResponse> responseObserver) {
      if (engineVersion == null) {

        responseObserver.onError(
            io.grpc.Status.UNIMPLEMENTED
                .withDescription("GetVersion not implemented")
                .asRuntimeException());
        return;
      }
      responseObserver.onNext(
          DispatcherProto.GetVersionResponse.newBuilder().setVersion(engineVersion).build());
      responseObserver.onCompleted();
    }

    @Override
    public void register(
        DispatcherProto.WorkerRegisterRequest request,
        StreamObserver<DispatcherProto.WorkerRegisterResponse> responseObserver) {
      responseObserver.onNext(
          DispatcherProto.WorkerRegisterResponse.newBuilder()
              .setWorkerId("worker-eviction-test")
              .setTenantId("tenant-test")
              .setWorkerName(request.getWorkerName())
              .build());
      responseObserver.onCompleted();
    }

    @Override
    public void listen(
        DispatcherProto.WorkerListenRequest request,
        StreamObserver<DispatcherProto.AssignedAction> responseObserver) {
      listenObserverRef.set(responseObserver);
      listenedLatch.countDown();
    }

    @Override
    public void heartbeat(
        DispatcherProto.HeartbeatRequest request,
        StreamObserver<DispatcherProto.HeartbeatResponse> responseObserver) {
      responseObserver.onNext(DispatcherProto.HeartbeatResponse.newBuilder().build());
      responseObserver.onCompleted();
    }

    @Override
    public void sendStepActionEvent(
        DispatcherProto.StepActionEvent request,
        StreamObserver<DispatcherProto.ActionEventResponse> responseObserver) {

      stepEvents.add(request);
      responseObserver.onNext(DispatcherProto.ActionEventResponse.newBuilder().build());
      responseObserver.onCompleted();
    }

    List<DispatcherProto.StepActionEvent> stepEvents() {
      return stepEvents;
    }

    void awaitListened() throws InterruptedException {
      listenedLatch.await(5, TimeUnit.SECONDS);
    }

    void pushDurableAction(
        String actionId, String taskRunExternalId, int invocationCount, String payloadJson) {
      StreamObserver<DispatcherProto.AssignedAction> obs = listenObserverRef.get();
      if (obs == null) {
        throw new IllegalStateException("listen not yet called by client");
      }
      DispatcherProto.AssignedAction.Builder builder =
          DispatcherProto.AssignedAction.newBuilder()
              .setActionId(actionId)
              .setWorkflowRunId("wfrun-" + taskRunExternalId)
              .setTaskRunExternalId(taskRunExternalId)
              .setActionPayload(payloadJson)
              .setActionType(DispatcherProto.ActionType.START_STEP_RUN)
              .setTenantId("tenant-test")
              .setJobId("job-1")
              .setJobRunId("job-run-1")
              .setTaskId("task-id-1")
              .setDurableTaskInvocationCount(invocationCount);
      obs.onNext(builder.build());
    }
  }

  @SuppressWarnings("NullableProblems")
  static final class EvictionFakeV1Dispatcher extends V1DispatcherGrpc.V1DispatcherImplBase {

    private final AtomicReference<StreamObserver<V1DispatcherProto.DurableTaskResponse>>
        responseObserverRef = new AtomicReference<>();

    private final java.util.concurrent.ConcurrentHashMap<
            String, V1DispatcherProto.DurableTaskWaitForRequest>
        waitForRequests = new java.util.concurrent.ConcurrentHashMap<>();

    @Override
    public StreamObserver<V1DispatcherProto.DurableTaskRequest> durableTask(
        StreamObserver<V1DispatcherProto.DurableTaskResponse> responseObserver) {
      responseObserverRef.set(responseObserver);
      return new StreamObserver<>() {
        @Override
        public void onNext(V1DispatcherProto.DurableTaskRequest request) {
          if (request.hasRegisterWorker()) {

            responseObserver.onNext(
                V1DispatcherProto.DurableTaskResponse.newBuilder()
                    .setRegisterWorker(
                        V1DispatcherProto.DurableTaskResponseRegisterWorker.newBuilder()
                            .setWorkerId(request.getRegisterWorker().getWorkerId())
                            .build())
                    .build());
          } else if (request.hasWaitFor()) {
            V1DispatcherProto.DurableTaskWaitForRequest wf = request.getWaitFor();
            String key = wf.getDurableTaskExternalId() + ":" + wf.getInvocationCount();
            waitForRequests.put(key, wf);

            responseObserver.onNext(
                V1DispatcherProto.DurableTaskResponse.newBuilder()
                    .setWaitForAck(
                        V1DispatcherProto.DurableTaskEventWaitForAckResponse.newBuilder()
                            .setRef(
                                V1DispatcherProto.DurableEventLogEntryRef.newBuilder()
                                    .setDurableTaskExternalId(wf.getDurableTaskExternalId())
                                    .setInvocationCount(wf.getInvocationCount())
                                    .setBranchId(1L)
                                    .setNodeId(1L)
                                    .build())
                            .build())
                    .build());
          }

        }

        @Override
        public void onError(Throwable t) {

        }

        @Override
        public void onCompleted() {

        }
      };
    }

    @SuppressWarnings("BusyWait")
    V1DispatcherProto.DurableTaskWaitForRequest awaitWaitFor(
        String taskId, int invocationCount, long timeoutMs) throws InterruptedException {
      String key = taskId + ":" + invocationCount;
      long deadline = System.currentTimeMillis() + timeoutMs;
      while (System.currentTimeMillis() < deadline) {
        V1DispatcherProto.DurableTaskWaitForRequest req = waitForRequests.get(key);
        if (req != null) {
          return req;
        }
        Thread.sleep(10);
      }
      return null;
    }

    void pushServerEvict(String taskId, int invocationCount, String reason) {
      StreamObserver<V1DispatcherProto.DurableTaskResponse> obs = responseObserverRef.get();
      if (obs == null) {
        throw new IllegalStateException("v1 stream not yet established");
      }
      obs.onNext(
          V1DispatcherProto.DurableTaskResponse.newBuilder()
              .setServerEvict(
                  V1DispatcherProto.DurableTaskServerEvictNotice.newBuilder()
                      .setDurableTaskExternalId(taskId)
                      .setInvocationCount(invocationCount)
                      .setReason(reason)
                      .build())
              .build());
    }

    void sendEntryCompleted(String taskId, int invocationCount) {
      StreamObserver<V1DispatcherProto.DurableTaskResponse> obs = responseObserverRef.get();
      if (obs == null) {
        throw new IllegalStateException("v1 stream not yet established");
      }
      obs.onNext(
          V1DispatcherProto.DurableTaskResponse.newBuilder()
              .setEntryCompleted(
                  V1DispatcherProto.DurableTaskEventLogEntryCompletedResponse.newBuilder()
                      .setRef(
                          V1DispatcherProto.DurableEventLogEntryRef.newBuilder()
                              .setDurableTaskExternalId(taskId)
                              .setInvocationCount(invocationCount)
                              .setBranchId(1L)
                              .setNodeId(1L)
                              .build())
                      .build())
              .build());
    }
  }

  @Workflow(name = "eviction-wrap-workflow", version = "v1", evictionTtlSeconds = 42)
  static final class RecordingDurableTask {

    static final String ACTION_ID = "eviction-wrap:durable";

    static final long EXPECTED_EVICTION_TTL_SECONDS = 42L;

    private Consumer<DurableContext> handler = ctx -> {};

    @DurableTask(actionId = ACTION_ID)
    public void handle(DurableContext ctx) {
      handler.accept(ctx);
    }

    void setHandler(Consumer<DurableContext> handler) {
      this.handler = handler;
    }
  }
}
