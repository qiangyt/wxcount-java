package com.wxcount.framework.event.hub;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("@DomainEvent 注解测试")
class DomainEventAnnotationTest {

  @Nested
  @DisplayName("EventScope 枚举值")
  class EventScopeTests {

    @Test
    @DisplayName("应包含 IN_PROCESS 和 CROSS_PROCESS 两个值")
    void shouldHaveAllValues() {
      EventScope[] values = EventScope.values();
      assertEquals(2, values.length);
      assertArrayEquals(new EventScope[] {EventScope.IN_PROCESS, EventScope.CROSS_PROCESS}, values);
    }

    @Test
    @DisplayName("IN_PROCESS 应为第一个枚举值")
    void inProcessShouldBeFirst() {
      assertEquals(0, EventScope.IN_PROCESS.ordinal());
    }

    @Test
    @DisplayName("CROSS_PROCESS 应为第二个枚举值")
    void crossProcessShouldBeSecond() {
      assertEquals(1, EventScope.CROSS_PROCESS.ordinal());
    }
  }

  @Nested
  @DisplayName("EventCast 枚举值")
  class EventCastTests {

    @Test
    @DisplayName("应包含 MULTICAST 和 UNICAST 两个值")
    void shouldHaveAllValues() {
      EventCast[] values = EventCast.values();
      assertEquals(2, values.length);
      assertArrayEquals(new EventCast[] {EventCast.MULTICAST, EventCast.UNICAST}, values);
    }

    @Test
    @DisplayName("MULTICAST 应为第一个枚举值")
    void multicastShouldBeFirst() {
      assertEquals(0, EventCast.MULTICAST.ordinal());
    }

    @Test
    @DisplayName("UNICAST 应为第二个枚举值")
    void unicastShouldBeSecond() {
      assertEquals(1, EventCast.UNICAST.ordinal());
    }
  }

  @Nested
  @DisplayName("UnicastStrategy 枚举值")
  class UnicastStrategyTests {

    @Test
    @DisplayName("应包含 SOLE、ROUND_ROBIN、PRIORITY 三个值")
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
    @DisplayName("SOLE 应为第一个枚举值")
    void soleShouldBeFirst() {
      assertEquals(0, UnicastStrategy.SOLE.ordinal());
    }

    @Test
    @DisplayName("ROUND_ROBIN 应为第二个枚举值")
    void roundRobinShouldBeSecond() {
      assertEquals(1, UnicastStrategy.ROUND_ROBIN.ordinal());
    }

    @Test
    @DisplayName("PRIORITY 应为第三个枚举值")
    void priorityShouldBeThird() {
      assertEquals(2, UnicastStrategy.PRIORITY.ordinal());
    }
  }

  @Nested
  @DisplayName("ExecMode 枚举值")
  class ExecModeTests {

    @Test
    @DisplayName("应包含 SYNC 和 ASYNC 两个值")
    void shouldHaveAllValues() {
      ExecMode[] values = ExecMode.values();
      assertEquals(2, values.length);
      assertArrayEquals(new ExecMode[] {ExecMode.SYNC, ExecMode.ASYNC}, values);
    }

    @Test
    @DisplayName("SYNC 应为第一个枚举值")
    void syncShouldBeFirst() {
      assertEquals(0, ExecMode.SYNC.ordinal());
    }

    @Test
    @DisplayName("ASYNC 应为第二个枚举值")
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
  @DisplayName("注解属性解析")
  class AnnotationAttributeTests {

    @Test
    @DisplayName("key 属性必须存在且正确返回")
    void keyShouldReturnCorrectValue() throws NoSuchMethodException {
      Class<TestEventWithDefaults> clazz = TestEventWithDefaults.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertNotNull(annotation, "注解应存在");
      assertEquals("test.default", annotation.key(), "key 应匹配");
    }

    @Test
    @DisplayName("默认值: scope=IN_PROCESS")
    void defaultScopeShouldBeInProcess() throws NoSuchMethodException {
      Class<TestEventWithDefaults> clazz = TestEventWithDefaults.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertEquals(EventScope.IN_PROCESS, annotation.scope(), "默认 scope 应为 IN_PROCESS");
    }

    @Test
    @DisplayName("默认值: cast=MULTICAST")
    void defaultCastShouldBeMulticast() throws NoSuchMethodException {
      Class<TestEventWithDefaults> clazz = TestEventWithDefaults.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertEquals(EventCast.MULTICAST, annotation.cast(), "默认 cast 应为 MULTICAST");
    }

    @Test
    @DisplayName("默认值: unicast=SOLE")
    void defaultUnicastShouldBeSole() throws NoSuchMethodException {
      Class<TestEventWithDefaults> clazz = TestEventWithDefaults.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertEquals(UnicastStrategy.SOLE, annotation.unicast(), "默认 unicast 应为 SOLE");
    }

    @Test
    @DisplayName("默认值: durable=false")
    void defaultDurableShouldBeFalse() throws NoSuchMethodException {
      Class<TestEventWithDefaults> clazz = TestEventWithDefaults.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertFalse(annotation.durable(), "默认 durable 应为 false");
    }

    @Test
    @DisplayName("默认值: afterCommit=true")
    void defaultAfterCommitShouldBeTrue() throws NoSuchMethodException {
      Class<TestEventWithDefaults> clazz = TestEventWithDefaults.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertTrue(annotation.afterCommit(), "默认 afterCommit 应为 true");
    }

    @Test
    @DisplayName("自定义值应正确解析")
    void customValuesShouldParseCorrectly() throws NoSuchMethodException {
      Class<TestEventWithCustom> clazz = TestEventWithCustom.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertNotNull(annotation, "注解应存在");
      assertEquals("test.custom", annotation.key());
      assertEquals(EventScope.CROSS_PROCESS, annotation.scope());
      assertEquals(EventCast.UNICAST, annotation.cast());
      assertEquals(UnicastStrategy.PRIORITY, annotation.unicast());
      assertTrue(annotation.durable());
      assertFalse(annotation.afterCommit());
    }

    @Test
    @DisplayName("部分自定义值应正确解析，其余使用默认值")
    void partialCustomValuesShouldParseCorrectly() throws NoSuchMethodException {
      Class<TestEventWithPartial> clazz = TestEventWithPartial.class;
      DomainEvent annotation = clazz.getAnnotation(DomainEvent.class);

      assertNotNull(annotation, "注解应存在");
      assertEquals("test.partial", annotation.key());
      assertEquals(EventScope.CROSS_PROCESS, annotation.scope());

      assertEquals(EventCast.MULTICAST, annotation.cast());
      assertEquals(UnicastStrategy.SOLE, annotation.unicast());
      assertFalse(annotation.durable());
      assertTrue(annotation.afterCommit());
    }
  }

  @Nested
  @DisplayName("注解元数据")
  class AnnotationMetadataTests {

    @Test
    @DisplayName("注解应标注在 TYPE 上")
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
    @DisplayName("注解应保留到运行时")
    void annotationRetentionShouldBeRuntime() {
      java.lang.annotation.Retention retention =
          DomainEvent.class.getAnnotation(java.lang.annotation.Retention.class);
      assertNotNull(retention);
      assertEquals(java.lang.annotation.RetentionPolicy.RUNTIME, retention.value());
    }
  }

  @Nested
  @DisplayName("枚举名称一致性")
  class EnumNameTests {

    @Test
    @DisplayName("EventScope 枚举名应与设计文档一致")
    void eventScopeNamesShouldMatchDesign() {
      assertEquals("IN_PROCESS", EventScope.IN_PROCESS.name());
      assertEquals("CROSS_PROCESS", EventScope.CROSS_PROCESS.name());
    }

    @Test
    @DisplayName("EventCast 枚举名应与设计文档一致")
    void eventCastNamesShouldMatchDesign() {
      assertEquals("MULTICAST", EventCast.MULTICAST.name());
      assertEquals("UNICAST", EventCast.UNICAST.name());
    }

    @Test
    @DisplayName("UnicastStrategy 枚举名应与设计文档一致")
    void unicastStrategyNamesShouldMatchDesign() {
      assertEquals("SOLE", UnicastStrategy.SOLE.name());
      assertEquals("ROUND_ROBIN", UnicastStrategy.ROUND_ROBIN.name());
      assertEquals("PRIORITY", UnicastStrategy.PRIORITY.name());
    }

    @Test
    @DisplayName("ExecMode 枚举名应与设计文档一致")
    void execModeNamesShouldMatchDesign() {
      assertEquals("SYNC", ExecMode.SYNC.name());
      assertEquals("ASYNC", ExecMode.ASYNC.name());
    }
  }
}
