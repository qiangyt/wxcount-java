/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@DisplayName("UNICAST dispatch bypassing the multicaster tests")
class UnicastDispatchTest {

  @DomainEvent(
      key = "test.unicast.sole",
      scope = EventScope.IN_PROCESS,
      cast = EventCast.UNICAST,
      unicast = UnicastStrategy.SOLE)
  record TestSoleEvent(String data) {}

  @DomainEvent(
      key = "test.unicast.roundrobin",
      scope = EventScope.IN_PROCESS,
      cast = EventCast.UNICAST,
      unicast = UnicastStrategy.ROUND_ROBIN)
  record TestRoundRobinEvent(String data) {}

  @DomainEvent(
      key = "test.unicast.priority",
      scope = EventScope.IN_PROCESS,
      cast = EventCast.UNICAST,
      unicast = UnicastStrategy.PRIORITY)
  record TestPriorityEvent(String data) {}

  @Nested
  @DisplayName("UNICAST bypasses the Spring multicaster")
  class UnicastNotViaSpringMulticasterTests {

    @Test
    @DisplayName("UNICAST events should not be published via the Spring publisher")
    void unicastEventShouldNotPublishViaSpringPublisher() throws Exception {

      var callCount = new AtomicInteger(0);

      var springPublisher = mock(ApplicationEventPublisher.class);
      doAnswer(
              invocation -> {
                callCount.incrementAndGet();
                return null;
              })
          .when(springPublisher)
          .publishEvent(any());

      var registry = new SubscriberRegistry();
      var unicastSelector = new SoleSelector();

      var called = new AtomicBoolean(false);
      var receivedData = new AtomicReference<String>();

      var subscriber =
          new Object() {
            @Subscribe(exec = ExecMode.SYNC)
            public void onEvent(TestSoleEvent event) {
              called.set(true);
              receivedData.set(event.data());
            }
          };

      var method = subscriber.getClass().getDeclaredMethod("onEvent", TestSoleEvent.class);
      var registration =
          new SubscriberRegistration(subscriber, method, TestSoleEvent.class, ExecMode.SYNC, 0);
      registry.register(registration);

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestSoleEvent("unicast-data");
      var def =
          new DomainEventDef(
              "test.unicast.sole",
              EventScope.IN_PROCESS,
              EventCast.UNICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      assertThat(callCount.get()).isEqualTo(0);
      assertThat(called.get()).isTrue();
      assertThat(receivedData.get()).isEqualTo("unicast-data");
    }

    @Test
    @DisplayName(
        "MULTICAST events should be published via the Spring publisher (comparison verification)")
    void multicastEventShouldPublishViaSpringPublisher() throws Exception {

      var callCount = new AtomicInteger(0);

      var springPublisher =
          new ApplicationEventPublisher() {
            @Override
            public void publishEvent(Object event) {
              callCount.incrementAndGet();
            }
          };

      var registry = new SubscriberRegistry();
      var unicastSelector = new SoleSelector();

      var subscriber =
          new Object() {
            @Subscribe(exec = ExecMode.SYNC)
            public void onEvent(Object event) {}
          };

      var method = subscriber.getClass().getDeclaredMethod("onEvent", Object.class);
      registry.register(
          new SubscriberRegistration(subscriber, method, Object.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new Object();
      var def =
          new DomainEventDef(
              "test.multicast",
              EventScope.IN_PROCESS,
              EventCast.MULTICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      assertThat(callCount.get()).isEqualTo(1);
    }
  }

  @Nested
  @DisplayName("@EventListener should not receive UNICAST events")
  class EventListenerShouldNotReceiveUnicastTests {

    @Test
    @DisplayName("@EventListener should not receive UNICAST events")
    void eventListenerShouldNotReceiveUnicastEvent() {

      var contextRunner =
          new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(TestConfig.class));

      contextRunner.run(
          ctx -> {

            var springPublisher = (org.springframework.context.ApplicationEventPublisher) ctx;
            var listener = ctx.getBean(TestEventListener.class);

            var registry = new SubscriberRegistry();
            var unicastSelector = new SoleSelector();
            var dispatchEngine =
                new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

            var event = new TestSoleEvent("unicast-to-listener");
            var def =
                new DomainEventDef(
                    "test.unicast.sole",
                    EventScope.IN_PROCESS,
                    EventCast.UNICAST,
                    UnicastStrategy.SOLE,
                    false,
                    true);

            dispatchEngine.dispatch(event, def);

            assertThat(listener.wasUnicastCalled()).isFalse();
          });
    }

    @Test
    @DisplayName("@EventListener should receive MULTICAST events (comparison verification)")
    void eventListenerShouldReceiveMulticastEvent() {

      var contextRunner =
          new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(TestConfig.class));

      contextRunner.run(
          ctx -> {

            var springPublisher = (org.springframework.context.ApplicationEventPublisher) ctx;
            var listener = ctx.getBean(TestEventListener.class);

            var registry = new SubscriberRegistry();
            var unicastSelector = new SoleSelector();
            var dispatchEngine =
                new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

            var event = new TestMulticastEvent("multicast-to-listener");
            var def =
                new DomainEventDef(
                    "test.multicast",
                    EventScope.IN_PROCESS,
                    EventCast.MULTICAST,
                    UnicastStrategy.SOLE,
                    false,
                    true);

            dispatchEngine.dispatch(event, def);

            assertThat(listener.wasMulticastCalled()).isTrue();
          });
    }
  }

  @Nested
  @DisplayName("UnicastSelector selects one subscriber to invoke")
  class UnicastSelectorSelectsOneSubscriberTests {

    @Test
    @DisplayName("The SOLE strategy should select the sole subscriber")
    void soleStrategyShouldSelectSingleSubscriber() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = new SoleSelector();

      var called = new AtomicBoolean(false);
      var receivedData = new AtomicReference<String>();

      var subscriber =
          new Object() {
            @Subscribe(exec = ExecMode.SYNC)
            public void onEvent(TestSoleEvent event) {
              called.set(true);
              receivedData.set(event.data());
            }
          };

      var method = subscriber.getClass().getDeclaredMethod("onEvent", TestSoleEvent.class);
      registry.register(
          new SubscriberRegistration(subscriber, method, TestSoleEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestSoleEvent("sole-strategy");
      var def =
          new DomainEventDef(
              "test.unicast.sole",
              EventScope.IN_PROCESS,
              EventCast.UNICAST,
              UnicastStrategy.SOLE,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      assertThat(called).isTrue();
      assertThat(receivedData.get()).isEqualTo("sole-strategy");
    }

    @Test
    @DisplayName("The ROUND_ROBIN strategy should rotate among subscribers")
    void roundRobinStrategyShouldRotateSubscribers() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = new RoundRobinSelector();

      var firstCalled = new AtomicBoolean(false);
      var secondCalled = new AtomicBoolean(false);
      var callOrder = new java.util.ArrayList<String>();

      var firstSubscriber =
          new Object() {
            @Subscribe(exec = ExecMode.SYNC)
            public void onEvent(TestRoundRobinEvent event) {
              firstCalled.set(true);
              callOrder.add("first");
            }
          };

      var secondSubscriber =
          new Object() {
            @Subscribe(exec = ExecMode.SYNC)
            public void onEvent(TestRoundRobinEvent event) {
              secondCalled.set(true);
              callOrder.add("second");
            }
          };

      var firstMethod =
          firstSubscriber.getClass().getDeclaredMethod("onEvent", TestRoundRobinEvent.class);
      registry.register(
          new SubscriberRegistration(
              firstSubscriber, firstMethod, TestRoundRobinEvent.class, ExecMode.SYNC, 0));

      var secondMethod =
          secondSubscriber.getClass().getDeclaredMethod("onEvent", TestRoundRobinEvent.class);
      registry.register(
          new SubscriberRegistration(
              secondSubscriber, secondMethod, TestRoundRobinEvent.class, ExecMode.SYNC, 0));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var def =
          new DomainEventDef(
              "test.unicast.roundrobin",
              EventScope.IN_PROCESS,
              EventCast.UNICAST,
              UnicastStrategy.ROUND_ROBIN,
              false,
              true);

      dispatchEngine.dispatch(new TestRoundRobinEvent("round-1"), def);
      dispatchEngine.dispatch(new TestRoundRobinEvent("round-2"), def);
      dispatchEngine.dispatch(new TestRoundRobinEvent("round-3"), def);

      assertThat(firstCalled).isTrue();
      assertThat(secondCalled).isTrue();

      assertThat(callOrder).containsExactly("first", "second", "first");
    }

    @Test
    @DisplayName("The PRIORITY strategy should select the highest-priority subscriber")
    void priorityStrategyShouldSelectHighestPrioritySubscriber() throws Exception {

      var springPublisher = mock(ApplicationEventPublisher.class);
      var registry = new SubscriberRegistry();
      var unicastSelector = new PrioritySelector();

      var lowCalled = new AtomicBoolean(false);
      var mediumCalled = new AtomicBoolean(false);
      var highCalled = new AtomicBoolean(false);
      var receivedData = new AtomicReference<String>();

      var lowSubscriber =
          new Object() {
            @Subscribe(exec = ExecMode.SYNC, priority = 1)
            public void onEvent(TestPriorityEvent event) {
              lowCalled.set(true);
              receivedData.set(event.data());
            }
          };

      var mediumSubscriber =
          new Object() {
            @Subscribe(exec = ExecMode.SYNC, priority = 5)
            public void onEvent(TestPriorityEvent event) {
              mediumCalled.set(true);
              receivedData.set(event.data());
            }
          };

      var highSubscriber =
          new Object() {
            @Subscribe(exec = ExecMode.SYNC, priority = 10)
            public void onEvent(TestPriorityEvent event) {
              highCalled.set(true);
              receivedData.set(event.data());
            }
          };

      var lowMethod =
          lowSubscriber.getClass().getDeclaredMethod("onEvent", TestPriorityEvent.class);
      registry.register(
          new SubscriberRegistration(
              lowSubscriber, lowMethod, TestPriorityEvent.class, ExecMode.SYNC, 1));

      var mediumMethod =
          mediumSubscriber.getClass().getDeclaredMethod("onEvent", TestPriorityEvent.class);
      registry.register(
          new SubscriberRegistration(
              mediumSubscriber, mediumMethod, TestPriorityEvent.class, ExecMode.SYNC, 5));

      var highMethod =
          highSubscriber.getClass().getDeclaredMethod("onEvent", TestPriorityEvent.class);
      registry.register(
          new SubscriberRegistration(
              highSubscriber, highMethod, TestPriorityEvent.class, ExecMode.SYNC, 10));

      var dispatchEngine = new DefaultDispatchEngine(springPublisher, registry, unicastSelector, 8);

      var event = new TestPriorityEvent("priority-test");
      var def =
          new DomainEventDef(
              "test.unicast.priority",
              EventScope.IN_PROCESS,
              EventCast.UNICAST,
              UnicastStrategy.PRIORITY,
              false,
              true);

      dispatchEngine.dispatch(event, def);

      assertThat(lowCalled).isFalse();
      assertThat(mediumCalled).isFalse();
      assertThat(highCalled).isTrue();
      assertThat(receivedData.get()).isEqualTo("priority-test");
    }
  }

  @Configuration
  static class TestConfig {

    @Bean
    public SubscriberRegistry subscriberRegistry() {
      return new SubscriberRegistry();
    }

    @Bean
    public UnicastSelector unicastSelector() {
      return new SoleSelector();
    }

    @Bean
    public TestEventListener testEventListener() {
      return new TestEventListener();
    }
  }

  static class TestEventListener {
    private final AtomicBoolean multicastCalled = new AtomicBoolean(false);
    private final AtomicBoolean unicastCalled = new AtomicBoolean(false);
    private final AtomicReference<String> receivedData = new AtomicReference<>();

    @EventListener
    public void onMulticastEvent(TestMulticastEvent event) {
      multicastCalled.set(true);
      receivedData.set(event.data());
    }

    @EventListener
    public void onUnicastEvent(TestSoleEvent event) {
      unicastCalled.set(true);
      receivedData.set(event.data());
    }

    boolean wasMulticastCalled() {
      return multicastCalled.get();
    }

    boolean wasUnicastCalled() {
      return unicastCalled.get();
    }

    String getReceivedData() {
      return receivedData.get();
    }
  }

  @DomainEvent(key = "test.multicast", scope = EventScope.IN_PROCESS, cast = EventCast.MULTICAST)
  record TestMulticastEvent(String data) {}
}
