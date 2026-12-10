package com.wxcount.framework.event.hub;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("深度计数跨 afterCommit 线程测试")
class CrossThreadDepthTest {

  @DomainEvent(key = "test.event", scope = EventScope.IN_PROCESS, cast = EventCast.MULTICAST)
  record TestMulticastEvent(String data) {}

  static class DepthCapturingSubscriber {
    private final AtomicInteger receivedDepth = new AtomicInteger(-1);
    private final CountDownLatch latch = new CountDownLatch(1);

    @Subscribe(exec = ExecMode.SYNC)
    public void onEvent(Object event, EventMeta meta) {
      receivedDepth.set(meta.getChainDepth());
      latch.countDown();
    }

    int getReceivedDepth() throws InterruptedException {
      boolean called = latch.await(10, TimeUnit.SECONDS);
      if (!called) {
        throw new AssertionError("Handler not called within timeout");
      }
      return receivedDepth.get();
    }

    boolean wasCalled() {
      return receivedDepth.get() >= 0;
    }
  }

  static class AsyncDepthCapturingSubscriber {
    private final AtomicInteger receivedDepth = new AtomicInteger(-1);
    private final CountDownLatch latch = new CountDownLatch(1);

    @Subscribe(exec = ExecMode.ASYNC)
    public void onEvent(Object event, EventMeta meta) {
      receivedDepth.set(meta.getChainDepth());
      latch.countDown();
    }

    int getReceivedDepth() throws InterruptedException {
      boolean called = latch.await(10, TimeUnit.SECONDS);
      if (!called) {
        throw new AssertionError("Handler not called within timeout");
      }
      return receivedDepth.get();
    }
  }

  static class SelfRepublishingAsyncSubscriber {
    private final List<Integer> receivedDepths = Collections.synchronizedList(new ArrayList<>());
    private final CountDownLatch expectedLatch;
    private final CountDownLatch overflowLatch;
    private final int maxInvocations;
    private EventHub eventHub;

    SelfRepublishingAsyncSubscriber(int expectedInvocations, int maxInvocations) {
      this.expectedLatch = new CountDownLatch(expectedInvocations);
      this.overflowLatch = new CountDownLatch(expectedInvocations + 1);
      this.maxInvocations = maxInvocations;
    }

    void setEventHub(EventHub eventHub) {
      this.eventHub = eventHub;
    }

    @Subscribe(exec = ExecMode.ASYNC)
    public void onEvent(Object event, EventMeta meta) {
      receivedDepths.add(meta.getChainDepth());
      expectedLatch.countDown();
      overflowLatch.countDown();
      if (receivedDepths.size() < maxInvocations) {
        eventHub.publish(event);
      }
    }

    void awaitExpected() throws InterruptedException {
      if (!expectedLatch.await(10, TimeUnit.SECONDS)) {
        throw new AssertionError("ASYNC 事件链未在 10 秒内达到预期调用次数，实际: " + receivedDepths);
      }
    }

    boolean awaitOverflow() throws InterruptedException {
      return overflowLatch.await(2, TimeUnit.SECONDS);
    }

    List<Integer> getReceivedDepths() {
      return List.copyOf(receivedDepths);
    }
  }

  @AfterEach
  void tearDown() {

    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Nested
  @DisplayName("afterCommit 回调使用捕获值")
  class AfterCommitUsesCapturedValueTests {

    @Test
    @DisplayName("有事务时 afterCommit 回调应使用捕获值而非 ThreadLocal")
    void shouldUseCapturedDepthInAfterCommitCallback() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new DepthCapturingSubscriber();

      var method =
          subscriber.getClass().getDeclaredMethod("onEvent", Object.class, EventMeta.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      dispatchEngine.setChainDepthForTesting(5);

      TransactionSynchronizationManager.initSynchronization();

      var event = new TestMulticastEvent("with-tx");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      var synchronizations = TransactionSynchronizationManager.getSynchronizations();
      assertEquals(1, synchronizations.size(), "应有 1 个注册的同步器");

      assertFalse(subscriber.wasCalled(), "事务未提交时不应派发");

      for (TransactionSynchronization sync : synchronizations) {
        sync.afterCommit();
      }

      assertTrue(subscriber.wasCalled(), "事务提交后应派发");
      assertEquals(6, subscriber.getReceivedDepth(), "afterCommit 回调中应使用捕获值 currentDepth + 1 = 6");

      assertEquals(5, dispatchEngine.currentChainDepth(), "派发完成后深度应恢复为原始值");

      TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    @DisplayName("afterCommit 回调结束后 chainDepth 应恢复为原始值")
    void shouldRestoreOriginalDepthAfterAfterCommit() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new DepthCapturingSubscriber();

      var method =
          subscriber.getClass().getDeclaredMethod("onEvent", Object.class, EventMeta.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      dispatchEngine.setChainDepthForTesting(3);

      TransactionSynchronizationManager.initSynchronization();

      var event = new TestMulticastEvent("restore-depth");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      var synchronizations = TransactionSynchronizationManager.getSynchronizations();
      assertEquals(1, synchronizations.size());

      for (TransactionSynchronization sync : synchronizations) {
        sync.afterCommit();
      }

      assertEquals(3, dispatchEngine.currentChainDepth(), "afterCommit 回调结束后应恢复为原始值");

      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Nested
  @DisplayName("跨线程传递正确性")
  class CrossThreadPassingTests {

    @Test
    @DisplayName("ASYNC handler 在 afterCommit 回调中执行时 depth 应正确传递")
    void shouldPassDepthToAsyncHandlerInAfterCommit() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var meterRegistry = new SimpleMeterRegistry();
      var taskExecutor = ForkJoinPool.commonPool();

      var subscriber = new AsyncDepthCapturingSubscriber();
      var method =
          subscriber.getClass().getDeclaredMethod("onEvent", Object.class, EventMeta.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.ASYNC, 0));

      var dispatchEngine =
          new DefaultDispatchEngine(
              springPublisher, registry, unicastSelector, 8, meterRegistry, taskExecutor);

      dispatchEngine.setChainDepthForTesting(2);

      TransactionSynchronizationManager.initSynchronization();

      var event = new TestMulticastEvent("async-handler");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      var synchronizations = TransactionSynchronizationManager.getSynchronizations();
      assertEquals(1, synchronizations.size());

      for (TransactionSynchronization sync : synchronizations) {
        sync.afterCommit();
      }

      int receivedDepth = subscriber.getReceivedDepth();
      assertEquals(3, receivedDepth, "ASYNC handler 在 afterCommit 回调中应收到 capturedDepth = 3");

      TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    @DisplayName("多次并发调用时每个调用应独立计算 depth")
    void shouldCalculateDepthIndependentlyForConcurrentCalls() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var meterRegistry = new SimpleMeterRegistry();
      var taskExecutor = ForkJoinPool.commonPool();

      var subscriber1 = new AsyncDepthCapturingSubscriber();
      var subscriber2 = new AsyncDepthCapturingSubscriber();
      var subscriber3 = new AsyncDepthCapturingSubscriber();

      var method1 =
          subscriber1.getClass().getDeclaredMethod("onEvent", Object.class, EventMeta.class);
      registry.register(
          new SubscriberRegistration(
              subscriber1, method1, TestMulticastEvent.class, ExecMode.ASYNC, 0));

      var method2 =
          subscriber2.getClass().getDeclaredMethod("onEvent", Object.class, EventMeta.class);
      registry.register(
          new SubscriberRegistration(
              subscriber2, method2, TestMulticastEvent.class, ExecMode.ASYNC, 0));

      var method3 =
          subscriber3.getClass().getDeclaredMethod("onEvent", Object.class, EventMeta.class);
      registry.register(
          new SubscriberRegistration(
              subscriber3, method3, TestMulticastEvent.class, ExecMode.ASYNC, 0));

      var dispatchEngine =
          new DefaultDispatchEngine(
              springPublisher, registry, unicastSelector, 8, meterRegistry, taskExecutor);

      var event1 = new TestMulticastEvent("concurrent-1");
      var event2 = new TestMulticastEvent("concurrent-2");
      var event3 = new TestMulticastEvent("concurrent-3");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      var latch = new CountDownLatch(3);
      AtomicReference<Throwable> error = new AtomicReference<>();

      Runnable task1 =
          () -> {
            try {
              dispatchEngine.publishWithAfterCommit(event1, def);
            } catch (Throwable t) {
              error.set(t);
            } finally {
              latch.countDown();
            }
          };

      Runnable task2 =
          () -> {
            try {
              dispatchEngine.publishWithAfterCommit(event2, def);
            } catch (Throwable t) {
              error.set(t);
            } finally {
              latch.countDown();
            }
          };

      Runnable task3 =
          () -> {
            try {
              dispatchEngine.publishWithAfterCommit(event3, def);
            } catch (Throwable t) {
              error.set(t);
            } finally {
              latch.countDown();
            }
          };

      var thread1 = new Thread(task1);
      var thread2 = new Thread(task2);
      var thread3 = new Thread(task3);

      thread1.start();
      thread2.start();
      thread3.start();

      assertTrue(latch.await(10, TimeUnit.SECONDS), "所有任务应在 10 秒内完成");
      assertNull(error.get(), "不应有异常");

      int receivedDepth1 = subscriber1.getReceivedDepth();
      int receivedDepth2 = subscriber2.getReceivedDepth();
      int receivedDepth3 = subscriber3.getReceivedDepth();

      assertEquals(1, receivedDepth1, "并发调用时第一个 handler 应收到 depth=1");
      assertEquals(1, receivedDepth2, "并发调用时第二个 handler 应收到 depth=1");
      assertEquals(1, receivedDepth3, "并发调用时第三个 handler 应收到 depth=1");
    }
  }

  @Nested
  @DisplayName("ASYNC 链路深度护栏")
  class AsyncChainDepthGuardTests {

    @Test
    @DisplayName("ASYNC handler 内再次 publish 时深度递增，超 maxChainDepth 后链路终止")
    void shouldEnforceChainDepthAcrossAsyncHandlers() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var meterRegistry = new SimpleMeterRegistry();
      var taskExecutor = ForkJoinPool.commonPool();

      var subscriber = new SelfRepublishingAsyncSubscriber(3, 20);
      var method =
          subscriber.getClass().getDeclaredMethod("onEvent", Object.class, EventMeta.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.ASYNC, 0));

      var dispatchEngine =
          new DefaultDispatchEngine(
              springPublisher, registry, unicastSelector, 3, meterRegistry, taskExecutor);
      subscriber.setEventHub(new DefaultEventHub(dispatchEngine));

      dispatchEngine.dispatch(
          new TestMulticastEvent("async-loop"),
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true));

      subscriber.awaitExpected();

      assertFalse(subscriber.awaitOverflow(), "深度护栏应在 depth>3 时终止事件环，不应有第 4 次调用");
      assertEquals(
          List.of(1, 2, 3), subscriber.getReceivedDepths(), "ASYNC handler 每层应收到递增的 chainDepth");
    }
  }
}
