package com.wxcount.framework.event.hub;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("@Subscribe 注解测试")
class SubscribeAnnotationTest {

  static class DefaultSubscriber {
    @Subscribe
    void onEvent(Object evt) {}
  }

  static class CustomExecSubscriber {
    @Subscribe(exec = ExecMode.SYNC)
    void onEvent(Object evt) {}
  }

  static class CustomPrioritySubscriber {
    @Subscribe(priority = 5)
    void onEvent(Object evt) {}
  }

  static class FullCustomSubscriber {
    @Subscribe(exec = ExecMode.SYNC, priority = 10)
    void onEvent(Object evt) {}
  }

  static class NonSubscriber {
    void regularMethod() {}
  }

  @Nested
  @DisplayName("注解属性解析")
  class AnnotationAttributeTests {

    @Test
    @DisplayName("默认值: exec=ASYNC")
    void defaultExecShouldBeAsync() throws NoSuchMethodException {
      var method = DefaultSubscriber.class.getDeclaredMethod("onEvent", Object.class);
      Subscribe annotation = method.getAnnotation(Subscribe.class);

      assertNotNull(annotation, "注解应存在");
      assertEquals(ExecMode.ASYNC, annotation.exec(), "默认 exec 应为 ASYNC");
    }

    @Test
    @DisplayName("默认值: priority=0")
    void defaultPriorityShouldBeZero() throws NoSuchMethodException {
      var method = DefaultSubscriber.class.getDeclaredMethod("onEvent", Object.class);
      Subscribe annotation = method.getAnnotation(Subscribe.class);

      assertEquals(0, annotation.priority(), "默认 priority 应为 0");
    }

    @Test
    @DisplayName("自定义 exec=SYNC 应正确解析")
    void customExecSyncShouldParseCorrectly() throws NoSuchMethodException {
      var method = CustomExecSubscriber.class.getDeclaredMethod("onEvent", Object.class);
      Subscribe annotation = method.getAnnotation(Subscribe.class);

      assertNotNull(annotation, "注解应存在");
      assertEquals(ExecMode.SYNC, annotation.exec(), "exec 应为 SYNC");

      assertEquals(0, annotation.priority(), "priority 应为默认值 0");
    }

    @Test
    @DisplayName("自定义 priority=5 应正确解析")
    void customPriorityFiveShouldParseCorrectly() throws NoSuchMethodException {
      var method = CustomPrioritySubscriber.class.getDeclaredMethod("onEvent", Object.class);
      Subscribe annotation = method.getAnnotation(Subscribe.class);

      assertNotNull(annotation, "注解应存在");
      assertEquals(5, annotation.priority(), "priority 应为 5");

      assertEquals(ExecMode.ASYNC, annotation.exec(), "exec 应为默认值 ASYNC");
    }

    @Test
    @DisplayName("同时自定义 exec 和 priority 应正确解析")
    void fullCustomValuesShouldParseCorrectly() throws NoSuchMethodException {
      var method = FullCustomSubscriber.class.getDeclaredMethod("onEvent", Object.class);
      Subscribe annotation = method.getAnnotation(Subscribe.class);

      assertNotNull(annotation, "注解应存在");
      assertEquals(ExecMode.SYNC, annotation.exec(), "exec 应为 SYNC");
      assertEquals(10, annotation.priority(), "priority 应为 10");
    }
  }

  @Nested
  @DisplayName("注解元数据")
  class AnnotationMetadataTests {

    @Test
    @DisplayName("注解应标注在 METHOD 上")
    void annotationTargetShouldBeMethod() {
      java.lang.annotation.Target target =
          Subscribe.class.getAnnotation(java.lang.annotation.Target.class);
      assertNotNull(target, "Target 注解应存在");
      assertArrayEquals(
          new java.lang.annotation.ElementType[] {java.lang.annotation.ElementType.METHOD},
          target.value(),
          "注解应只能标注在 METHOD 上");
    }

    @Test
    @DisplayName("注解应保留到运行时")
    void annotationRetentionShouldBeRuntime() {
      java.lang.annotation.Retention retention =
          Subscribe.class.getAnnotation(java.lang.annotation.Retention.class);
      assertNotNull(retention, "Retention 注解应存在");
      assertEquals(java.lang.annotation.RetentionPolicy.RUNTIME, retention.value(), "注解应保留到运行时");
    }
  }

  @Nested
  @DisplayName("注解使用约束")
  class AnnotationConstraintTests {

    @Test
    @DisplayName("非 @Subscribe 方法不应有该注解")
    void nonSubscribeMethodShouldNotHaveAnnotation() throws NoSuchMethodException {
      var method = NonSubscriber.class.getDeclaredMethod("regularMethod");
      Subscribe annotation = method.getAnnotation(Subscribe.class);
      assertNull(annotation, "普通方法不应有 @Subscribe 注解");
    }
  }
}
