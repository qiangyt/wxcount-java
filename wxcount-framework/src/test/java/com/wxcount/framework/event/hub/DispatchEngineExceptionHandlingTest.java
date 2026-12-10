package com.wxcount.framework.event.hub;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("DispatchEngine 异常隔离与可观测性测试")
class DispatchEngineExceptionHandlingTest {

  @DomainEvent(key = "test.event", scope = EventScope.IN_PROCESS, cast = EventCast.MULTICAST)
  record TestMulticastEvent(String data) {}

  static class SuccessSubscriber {
    private final AtomicBoolean called = new AtomicBoolean(false);

    @Subscribe(exec = ExecMode.SYNC)
    public void onEvent(Object event) {
      called.set(true);
    }

    boolean wasCalled() {
      return called.get();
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
  @DisplayName("handler 异常隔离")
  class HandlerExceptionIsolationTests {

    @Test
    @DisplayName("单个 handler 异常不应影响其他 handler")
    void shouldNotAffectOtherHandlersWhenOneFails() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var successSubscriber = new SuccessSubscriber();
      var failingSubscriber = new FailingSubscriber();

      var method1 = successSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      var method2 = failingSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              successSubscriber, method1, TestMulticastEvent.class, ExecMode.SYNC, 0));
      registry.register(
          new SubscriberRegistration(
              failingSubscriber, method2, TestMulticastEvent.class, ExecMode.SYNC, 1));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("exception-isolation");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      assertTrue(successSubscriber.wasCalled(), "成功 handler 应被调用");
      assertTrue(failingSubscriber.wasCalled(), "失败 handler 也应被调用");
    }

    @Test
    @DisplayName("handler 异常不应传播给发布方")
    void shouldNotPropagateExceptionToPublisher() throws NoSuchMethodException {

      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var failingSubscriber = new FailingSubscriber();

      var method = failingSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              failingSubscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("no-propagation");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      assertDoesNotThrow(() -> dispatchEngine.dispatch(event, def));
    }
  }

  @Nested
  @DisplayName("handler 异常 metrics")
  class HandlerExceptionMetricsTests {

    @Test
    @DisplayName("handler 异常时应记录 error outcome metric")
    void shouldRecordErrorMetricOnHandlerException() throws NoSuchMethodException {

      var meterRegistry = new SimpleMeterRegistry();
      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var failingSubscriber = new FailingSubscriber();

      var method = failingSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              failingSubscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine =
          new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8, meterRegistry);

      var event = new TestMulticastEvent("error-metric");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      var counter = meterRegistry.find("eventhub.handler.invoke.count").counter();
      assertNotNull(counter, "应存在 eventhub.handler.invoke.count 指标");
      assertEquals(1.0, counter.count(), "error outcome 计数应为 1");
    }

    @Test
    @DisplayName("handler 成功时不应记录 error outcome metric")
    void shouldNotRecordErrorMetricOnSuccess() throws NoSuchMethodException {

      var meterRegistry = new SimpleMeterRegistry();
      var springPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var successSubscriber = new SuccessSubscriber();

      var method = successSubscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              successSubscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine =
          new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8, meterRegistry);

      var event = new TestMulticastEvent("success-metric");
      var def =
          new DomainEventDef(
              "test.event",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      var counter = meterRegistry.find("eventhub.handler.invoke.count").counter();

      if (counter != null) {
        assertEquals(0.0, counter.count(), "成功时 error outcome 计数应为 0");
      }
    }
  }
}
