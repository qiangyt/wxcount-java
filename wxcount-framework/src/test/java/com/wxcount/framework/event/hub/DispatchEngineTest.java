package com.wxcount.framework.event.hub;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("DispatchEngine 派发引擎测试")
class DispatchEngineTest {

  @DomainEvent(key = "test.event", scope = EventScope.IN_PROCESS, cast = EventCast.MULTICAST)
  record TestMulticastEvent(String data) {}

  @DomainEvent(
      key = "test.unicast",
      scope = EventScope.IN_PROCESS,
      cast = EventCast.UNICAST,
      unicast = UnicastStrategy.SOLE)
  record TestUnicastEvent(String data) {}

  static class TestSubscriber {
    private final AtomicBoolean called = new AtomicBoolean(false);
    private final AtomicInteger callCount = new AtomicInteger(0);
    private Object lastEvent;

    @Subscribe(exec = ExecMode.SYNC)
    public void onEvent(Object event) {
      called.set(true);
      callCount.incrementAndGet();
      lastEvent = event;
    }

    boolean wasCalled() {
      return called.get();
    }

    int getCallCount() {
      return callCount.get();
    }

    Object getLastEvent() {
      return lastEvent;
    }
  }

  static class FailingSubscriber {
    private final AtomicBoolean called = new AtomicBoolean(false);

    @Subscribe(exec = ExecMode.SYNC)
    public void onEvent(Object event) {
      called.set(true);
      throw new RuntimeException("Simulated handler exception");
    }

    boolean wasCalled() {
      return called.get();
    }
  }

  @Nested
  @DisplayName("事务内 publish 注册 afterCommit")
  class AfterCommitRegistrationTests {

    @Test
    @DisplayName("事务内 publish 应注册 afterCommit 回调，提交后派发")
    void shouldRegisterAfterCommitCallbackInTransaction() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      TransactionSynchronizationManager.initSynchronization();

      var event = new TestMulticastEvent("test-data");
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
      assertEquals(1, subscriber.getCallCount());

      TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    @DisplayName("回滚时不应派发事件")
    void shouldNotDispatchOnRollback() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      TransactionSynchronizationManager.initSynchronization();

      var event = new TestMulticastEvent("test-data");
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
        sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
      }

      assertFalse(subscriber.wasCalled(), "事务回滚时不应派发");

      TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    @DisplayName("afterCommit 回调中 chainDepth 应使用捕获值而非 ThreadLocal")
    void shouldUseCapturedDepthInAfterCommit() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      dispatchEngine.setChainDepthForTesting(5);

      TransactionSynchronizationManager.initSynchronization();

      var event = new TestMulticastEvent("captured-depth");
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

      assertEquals(5, dispatchEngine.currentChainDepth(), "派发完成后深度应恢复为原始值");

      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Nested
  @DisplayName("无事务立即派发")
  class NoTransactionDispatchTests {

    @Test
    @DisplayName("无事务时应立即派发事件")
    void shouldDispatchImmediatelyWithoutTransaction() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("immediate-dispatch");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      assertTrue(subscriber.wasCalled(), "无事务时应立即派发");
      assertEquals(1, subscriber.getCallCount());
    }

    @Test
    @DisplayName("MULTICAST 事件应经 Spring publisher 发布")
    void multicastEventShouldPublishViaSpringPublisher() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("multicast-test");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      verify(springPublisher, times(1)).publishEvent(event);
      assertTrue(subscriber.wasCalled());
    }

    @Test
    @DisplayName("UNICAST 事件应经 UnicastSelector 选择订阅者")
    void unicastEventShouldSelectSubscriberViaSelector() throws Exception {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      var registration =
          new SubscriberRegistration(subscriber, method, TestUnicastEvent.class, ExecMode.SYNC, 0);
      registry.register(registration);

      when(unicastSelector.select(anyList(), any())).thenReturn(registration);

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestUnicastEvent("unicast-test");
      var def =
          new DomainEventDef(
              "test.unicast",
              EventScope.IN_PROCESS,
              EventCast.UNICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      verify(unicastSelector, times(1)).select(anyList(), eq(def));
      assertTrue(subscriber.wasCalled());

      verify(springPublisher, never()).publishEvent(any());
    }
  }

  @Nested
  @DisplayName("深度计数防护")
  class ChainDepthProtectionTests {

    @Test
    @DisplayName("事件链深度超过限制应抛出异常")
    void shouldThrowWhenChainDepthExceedsLimit() {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("deep-chain");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      assertThrows(
          EventHubException.class,
          () -> {
            dispatchEngine.dispatch(event, def, 9);
          });
    }

    @Test
    @DisplayName("事件链深度等于限制应正常派发")
    void shouldDispatchWhenChainDepthEqualsLimit() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("boundary-depth");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      assertDoesNotThrow(
          () -> {
            dispatchEngine.dispatch(event, def, 8);
          });
      assertTrue(subscriber.wasCalled());
    }

    @Test
    @DisplayName("currentChainDepth 应返回当前线程的链深度")
    void currentChainDepthShouldReturnCurrentThreadDepth() {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      assertEquals(0, dispatchEngine.currentChainDepth());
    }
  }

  @Nested
  @DisplayName("afterCommit 跨线程传递")
  class AfterCommitCrossThreadTests {

    @Test
    @DisplayName("afterCommit 回调中 chainDepth 应使用捕获值而非 ThreadLocal")
    void shouldUseCapturedDepthInAfterCommit() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      dispatchEngine.setChainDepthForTesting(5);

      var event = new TestMulticastEvent("captured-depth");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.publishWithAfterCommit(event, def);

      assertEquals(5, dispatchEngine.currentChainDepth(), "派发完成后深度应恢复为原始值");
    }
  }
}
