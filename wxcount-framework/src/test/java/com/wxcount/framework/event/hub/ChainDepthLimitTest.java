package com.wxcount.framework.event.hub;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.concurrent.ForkJoinPool;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("运行时深度限制测试")
class ChainDepthLimitTest {

  @DomainEvent(key = "test.event", scope = EventScope.IN_PROCESS, cast = EventCast.MULTICAST)
  record TestMulticastEvent(String data) {}

  @DomainEvent(
      key = "test.unicast",
      scope = EventScope.IN_PROCESS,
      cast = EventCast.UNICAST,
      unicast = UnicastStrategy.SOLE)
  record TestUnicastEvent(String data) {}

  @Nested
  @DisplayName("深度超限抛出异常")
  class DepthExceedsLimitTests {

    @Test
    @DisplayName("depth > maxChainDepth 应抛出 EventHubException(EVENT_CHAIN_TOO_DEEP)")
    void shouldThrowEventHubExceptionWhenDepthExceedsMax() {

      var springPublisher = mock(ApplicationEventPublisher.class);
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

      EventHubException exception =
          assertThrows(
              EventHubException.class,
              () -> {
                dispatchEngine.dispatch(event, def, 9);
              });

      assertEquals(EventHubErrorCode.EVENT_CHAIN_TOO_DEEP, exception.getErrorCode());
    }

    @Test
    @DisplayName("异常消息应包含深度信息")
    void exceptionMessageShouldIncludeDepthInfo() {

      var springPublisher = mock(ApplicationEventPublisher.class);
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

      EventHubException exception =
          assertThrows(
              EventHubException.class,
              () -> {
                dispatchEngine.dispatch(event, def, 15);
              });

      assertTrue(exception.getMessage().contains("15"), "异常消息应包含实际深度值");
    }

    @Test
    @DisplayName("不同 maxChainDepth 配置应正确生效")
    void differentMaxChainDepthShouldWorkCorrectly() {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 5);

      var event = new TestMulticastEvent("custom-limit");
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
            dispatchEngine.dispatch(event, def, 6);
          });

      assertDoesNotThrow(
          () -> {
            dispatchEngine.dispatch(event, def, 5);
          });
    }
  }

  @Nested
  @DisplayName("默认 maxChainDepth=8")
  class DefaultMaxChainDepthTests {

    @Test
    @DisplayName("使用四参数构造函数时 maxChainDepth 应为传入值")
    void fourArgConstructorShouldUseProvidedMaxChainDepth() {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("default-limit");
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

      assertThrows(
          EventHubException.class,
          () -> {
            dispatchEngine.dispatch(event, def, 9);
          });
    }

    @Test
    @DisplayName("使用五参数构造函数时 maxChainDepth 应为传入值")
    void fiveArgConstructorShouldUseProvidedMaxChainDepth() {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var meterRegistry = new SimpleMeterRegistry();

      var dispatchEngine =
          new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8, meterRegistry);

      var event = new TestMulticastEvent("five-arg-limit");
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

      assertThrows(
          EventHubException.class,
          () -> {
            dispatchEngine.dispatch(event, def, 9);
          });
    }

    @Test
    @DisplayName("使用六参数构造函数时 maxChainDepth 应为传入值")
    void sixArgConstructorShouldUseProvidedMaxChainDepth() {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var meterRegistry = new SimpleMeterRegistry();
      var taskExecutor = ForkJoinPool.commonPool();

      var dispatchEngine =
          new DefaultDispatchEngine(
              springPublisher, registry, unicastSelector, 8, meterRegistry, taskExecutor);

      var event = new TestMulticastEvent("six-arg-limit");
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

      assertThrows(
          EventHubException.class,
          () -> {
            dispatchEngine.dispatch(event, def, 9);
          });
    }
  }

  @Nested
  @DisplayName("正常深度不抛异常")
  class NormalDepthTests {

    @Test
    @DisplayName("depth=0 应正常派发")
    void depthZeroShouldDispatchNormally() throws NoSuchMethodException {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("zero-depth");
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
            dispatchEngine.dispatch(event, def, 0);
          });

      assertTrue(subscriber.wasCalled(), "depth=0 时应正常派发");
    }

    @Test
    @DisplayName("depth=1 应正常派发")
    void depthOneShouldDispatchNormally() throws NoSuchMethodException {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(
              subscriber, method, TestMulticastEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestMulticastEvent("one-depth");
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
            dispatchEngine.dispatch(event, def, 1);
          });

      assertTrue(subscriber.wasCalled());
    }

    @Test
    @DisplayName("depth=maxChainDepth 应正常派发（边界值）")
    void depthEqualToMaxShouldDispatchNormally() throws NoSuchMethodException {

      var springPublisher = mock(ApplicationEventPublisher.class);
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

      assertTrue(subscriber.wasCalled(), "depth=maxChainDepth 时应正常派发");
    }

    @Test
    @DisplayName("UNICAST 事件正常深度也应正常工作")
    void unicastEventWithNormalDepthShouldWork() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = mock(UnicastSelector.class);
      var subscriber = new TestSubscriber();

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      var registration =
          new SubscriberRegistration(subscriber, method, TestUnicastEvent.class, ExecMode.SYNC, 0);
      registry.register(registration);

      when(unicastSelector.select(anyList(), any())).thenReturn(registration);

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestUnicastEvent("unicast-normal");
      var def =
          new DomainEventDef(
              "test.unicast",
              EventScope.IN_PROCESS,
              EventCast.UNICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      assertDoesNotThrow(
          () -> {
            dispatchEngine.dispatch(event, def, 3);
          });

      assertTrue(subscriber.wasCalled());
    }
  }

  static class TestSubscriber {
    private final java.util.concurrent.atomic.AtomicBoolean called =
        new java.util.concurrent.atomic.AtomicBoolean(false);

    @Subscribe(exec = ExecMode.SYNC)
    public void onEvent(Object event) {
      called.set(true);
    }

    boolean wasCalled() {
      return called.get();
    }
  }
}
