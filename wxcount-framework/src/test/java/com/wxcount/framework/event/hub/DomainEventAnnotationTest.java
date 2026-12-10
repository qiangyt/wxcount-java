/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("@DomainEvent annotation tests")
class DomainEventAnnotationTest {

  @Nested
  @DisplayName("EventScope enum values")
  class EventScopeTests {

    @Test
    @DisplayName("Should contain exactly the two values IN_PROCESS and CROSS_PROCESS")
    void shouldHaveAllValues() {
      EventScope[] values = EventScope.values();
      assertEquals(2, values.length);
      assertArrayEquals(new EventScope[] {EventScope.IN_PROCESS, EventScope.CROSS_PROCESS}, values);
    }

    @Test
    @DisplayName("IN_PROCESS should be the first enum value")
    void inProcessShouldBeFirst() {
      assertEquals(0, EventScope.IN_PROCESS.ordinal());
    }

    @Test
    @DisplayName("CROSS_PROCESS should be the second enum value")
    void crossProcessShouldBeSecond() {
      assertEquals(1, EventScope.CROSS_PROCESS.ordinal());
    }
  }

  @Nested
  @DisplayName("EventCast enum values")
  class EventCastTests {

    @Test
    @DisplayName("Should contain exactly the two values MULTICAST and UNICAST")
    void shouldHaveAllValues() {
      EventCast[] values = EventCast.values();
      assertEquals(2, values.length);
      assertArrayEquals(new EventCast[] {EventCast.MULTICAST, EventCast.UNICAST}, values);
    }

    @Test
    @DisplayName("MULTICAST should be the first enum value")
    void multicastShouldBeFirst() {
      assertEquals(0, EventCast.MULTICAST.ordinal());
    }

    @Test
    @DisplayName("UNICAST should be the second enum value")
    void unicastShouldBeSecond() {
      assertEquals(1, EventCast.UNICAST.ordinal());
    }
  }

  @Nested
  @DisplayName("UnicastStrategy enum values")
  class UnicastStrategyTests {

    @Test
    @DisplayName("Should contain exactly the three values SOLE, ROUND_ROBIN, PRIORITY")
    void shouldHaveAllValues() {
      UnicastStrategy[] values = UnicastStrategy.values();
      assertEquals(3, values.length);
      assertArrayEquals(
          new UnicastStrategy[] {
            UnicastStrategy.SOLE, UnicastStrategy.ROUND_ROBIN, UnicastStrategy.PRIORITY
          },
          values);
    }

    @Test
    @DisplayName("SOLE should be the first enum value")
    void soleShouldBeFirst() {
      assertEquals(0, UnicastStrategy.SOLE.ordinal());
    }

    @Test
    @DisplayName("ROUND_ROBIN should be the second enum value")
    void roundRobinShouldBeSecond() {
      assertEquals(1, UnicastStrategy.ROUND_ROBIN.ordinal());
    }

    @Test
    @DisplayName("PRIORITY should be the third enum value")
    void priorityShouldBeThird() {
      assertEquals(2, UnicastStrategy.PRIORITY.ordinal());
    }
  }

  @Nested
  @DisplayName("ExecMode enum values")
  class ExecModeTests {

    @Test
    @DisplayName("Should contain exactly the two values SYNC and ASYNC")
    void shouldHaveAllValues() {
      ExecMode[] values = ExecMode.values();
      assertEquals(2, values.length);
      assertArrayEquals(new ExecMode[] {ExecMode.SYNC, ExecMode.ASYNC}, values);
    }

    @Test
    @DisplayName("SYNC should be the first enum value")
    void syncShouldBeFirst() {
      assertEquals(0, ExecMode.SYNC.ordinal());
    }

    @Test
    @DisplayName("ASYNC should be the second enum value")
    void asyncShouldBeSecond() {
      assertEquals(1, ExecMode.ASYNC.ordinal());
    }
  }

  @DomainEvent(key = "test.default")
  record TestEventWithDefaults() {}

  @DomainEvent(
      key = "test.custom",
      scope = EventScope.CROSS_PROCESS,
      cast = EventCast.UNICAST,
      unicast = UnicastStrategy.PRIORITY,
      durable = true,
      afterCommit = false)
  record TestEventWithCustom() {}

  @DomainEvent(key = "test.partial", scope = EventScope.CROSS_PROCESS)
  record TestEventWithPartial() {}

  @Nested
  @DisplayName("Annotation attribute resolution")
  class AnnotationAttributeTests {

    @Test
    @DisplayName("The key attribute must exist and return the correct value")
    void keyShouldReturnCorrectValue() throws NoSuchMethodException {
      Class<TestEventWithDefaults> clazz = TestEventWithDefaults.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertNotNull(annotation, "The annotation should be present");
      assertEquals("test.default", annotation.key(), "key should match");
    }

    @Test
    @DisplayName("Default value: scope=IN_PROCESS")
    void defaultScopeShouldBeInProcess() throws NoSuchMethodException {
      Class<TestEventWithDefaults> clazz = TestEventWithDefaults.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertEquals(
          EventScope.IN_PROCESS, annotation.scope(), "The default scope should be IN_PROCESS");
    }

    @Test
    @DisplayName("Default value: cast=MULTICAST")
    void defaultCastShouldBeMulticast() throws NoSuchMethodException {
      Class<TestEventWithDefaults> clazz = TestEventWithDefaults.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertEquals(EventCast.MULTICAST, annotation.cast(), "The default cast should be MULTICAST");
    }

    @Test
    @DisplayName("Default value: unicast=SOLE")
    void defaultUnicastShouldBeSole() throws NoSuchMethodException {
      Class<TestEventWithDefaults> clazz = TestEventWithDefaults.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertEquals(
          UnicastStrategy.SOLE, annotation.unicast(), "The default unicast should be SOLE");
    }

    @Test
    @DisplayName("Default value: durable=false")
    void defaultDurableShouldBeFalse() throws NoSuchMethodException {
      Class<TestEventWithDefaults> clazz = TestEventWithDefaults.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertFalse(annotation.durable(), "The default durable should be false");
    }

    @Test
    @DisplayName("Default value: afterCommit=true")
    void defaultAfterCommitShouldBeTrue() throws NoSuchMethodException {
      Class<TestEventWithDefaults> clazz = TestEventWithDefaults.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertTrue(annotation.afterCommit(), "The default afterCommit should be true");
    }

    @Test
    @DisplayName("Custom values should be resolved correctly")
    void customValuesShouldParseCorrectly() throws NoSuchMethodException {
      Class<TestEventWithCustom> clazz = TestEventWithCustom.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertNotNull(annotation, "The annotation should be present");
      assertEquals("test.custom", annotation.key());
      assertEquals(EventScope.CROSS_PROCESS, annotation.scope());
      assertEquals(EventCast.UNICAST, annotation.cast());
      assertEquals(UnicastStrategy.PRIORITY, annotation.unicast());
      assertTrue(annotation.durable());
      assertFalse(annotation.afterCommit());
    }

    @Test
    @DisplayName("Partially customized values should be resolved correctly; the rest use defaults")
    void partialCustomValuesShouldParseCorrectly() throws NoSuchMethodException {
      Class<TestEventWithPartial> clazz = TestEventWithPartial.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertNotNull(annotation, "The annotation should be present");
      assertEquals("test.partial", annotation.key());
      assertEquals(EventScope.CROSS_PROCESS, annotation.scope());

      assertEquals(EventCast.MULTICAST, annotation.cast());
      assertEquals(UnicastStrategy.SOLE, annotation.unicast());
      assertFalse(annotation.durable());
      assertTrue(annotation.afterCommit());
    }
  }

  @Nested
  @DisplayName("Annotation metadata")
  class AnnotationMetadataTests {

    @Test
    @DisplayName("The annotation should be targeted at TYPE")
    void annotationTargetShouldBeType() {
      DomainEvent annotation = TestEventWithDefaults.class.getAnnotation(DomainEvent.class);
      assertNotNull(annotation);

      java.lang.annotation.Target target =
          DomainEvent.class.getAnnotation(java.lang.annotation.Target.class);
      assertNotNull(target);
      assertArrayEquals(
          new java.lang.annotation.ElementType[] {java.lang.annotation.ElementType.TYPE},
          target.value());
    }

    @Test
    @DisplayName("The annotation should be retained at runtime")
    void annotationRetentionShouldBeRuntime() {
      java.lang.annotation.Retention retention =
          DomainEvent.class.getAnnotation(java.lang.annotation.Retention.class);
      assertNotNull(retention);
      assertEquals(java.lang.annotation.RetentionPolicy.RUNTIME, retention.value());
    }
  }

  @Nested
  @DisplayName("Enum name consistency")
  class EnumNameTests {

    @Test
    @DisplayName("EventScope enum names should match the design document")
    void eventScopeNamesShouldMatchDesign() {
      assertEquals("IN_PROCESS", EventScope.IN_PROCESS.name());
      assertEquals("CROSS_PROCESS", EventScope.CROSS_PROCESS.name());
    }

    @Test
    @DisplayName("EventCast enum names should match the design document")
    void eventCastNamesShouldMatchDesign() {
      assertEquals("MULTICAST", EventCast.MULTICAST.name());
      assertEquals("UNICAST", EventCast.UNICAST.name());
    }

    @Test
    @DisplayName("UnicastStrategy enum names should match the design document")
    void unicastStrategyNamesShouldMatchDesign() {
      assertEquals("SOLE", UnicastStrategy.SOLE.name());
      assertEquals("ROUND_ROBIN", UnicastStrategy.ROUND_ROBIN.name());
      assertEquals("PRIORITY", UnicastStrategy.PRIORITY.name());
    }

    @Test
    @DisplayName("ExecMode enum names should match the design document")
    void execModeNamesShouldMatchDesign() {
      assertEquals("SYNC", ExecMode.SYNC.name());
      assertEquals("ASYNC", ExecMode.ASYNC.name());
    }
  }
}
