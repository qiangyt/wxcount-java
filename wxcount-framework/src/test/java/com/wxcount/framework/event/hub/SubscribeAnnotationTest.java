/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("@Subscribe annotation tests")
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
  @DisplayName("Annotation attribute resolution")
  class AnnotationAttributeTests {

    @Test
    @DisplayName("Default value: exec=ASYNC")
    void defaultExecShouldBeAsync() throws NoSuchMethodException {
      var method = DefaultSubscriber.class.getDeclaredMethod("onEvent", Object.class);
      Subscribe annotation = method.getAnnotation(Subscribe.class);

      assertNotNull(annotation, "The annotation should be present");
      assertEquals(ExecMode.ASYNC, annotation.exec(), "The default exec should be ASYNC");
    }

    @Test
    @DisplayName("Default value: priority=0")
    void defaultPriorityShouldBeZero() throws NoSuchMethodException {
      var method = DefaultSubscriber.class.getDeclaredMethod("onEvent", Object.class);
      Subscribe annotation = method.getAnnotation(Subscribe.class);

      assertEquals(0, annotation.priority(), "The default priority should be 0");
    }

    @Test
    @DisplayName("Custom exec=SYNC should be resolved correctly")
    void customExecSyncShouldParseCorrectly() throws NoSuchMethodException {
      var method = CustomExecSubscriber.class.getDeclaredMethod("onEvent", Object.class);
      Subscribe annotation = method.getAnnotation(Subscribe.class);

      assertNotNull(annotation, "The annotation should be present");
      assertEquals(ExecMode.SYNC, annotation.exec(), "exec should be SYNC");

      assertEquals(0, annotation.priority(), "priority should be the default value 0");
    }

    @Test
    @DisplayName("Custom priority=5 should be resolved correctly")
    void customPriorityFiveShouldParseCorrectly() throws NoSuchMethodException {
      var method = CustomPrioritySubscriber.class.getDeclaredMethod("onEvent", Object.class);
      Subscribe annotation = method.getAnnotation(Subscribe.class);

      assertNotNull(annotation, "The annotation should be present");
      assertEquals(5, annotation.priority(), "priority should be 5");

      assertEquals(ExecMode.ASYNC, annotation.exec(), "exec should be the default value ASYNC");
    }

    @Test
    @DisplayName("Custom exec and priority together should be resolved correctly")
    void fullCustomValuesShouldParseCorrectly() throws NoSuchMethodException {
      var method = FullCustomSubscriber.class.getDeclaredMethod("onEvent", Object.class);
      Subscribe annotation = method.getAnnotation(Subscribe.class);

      assertNotNull(annotation, "The annotation should be present");
      assertEquals(ExecMode.SYNC, annotation.exec(), "exec should be SYNC");
      assertEquals(10, annotation.priority(), "priority should be 10");
    }
  }

  @Nested
  @DisplayName("Annotation metadata")
  class AnnotationMetadataTests {

    @Test
    @DisplayName("The annotation should be targeted at METHOD")
    void annotationTargetShouldBeMethod() {
      java.lang.annotation.Target target =
          Subscribe.class.getAnnotation(java.lang.annotation.Target.class);
      assertNotNull(target, "The Target annotation should be present");
      assertArrayEquals(
          new java.lang.annotation.ElementType[] {java.lang.annotation.ElementType.METHOD},
          target.value(),
          "The annotation should only be applicable to METHOD");
    }

    @Test
    @DisplayName("The annotation should be retained at runtime")
    void annotationRetentionShouldBeRuntime() {
      java.lang.annotation.Retention retention =
          Subscribe.class.getAnnotation(java.lang.annotation.Retention.class);
      assertNotNull(retention, "The Retention annotation should be present");
      assertEquals(
          java.lang.annotation.RetentionPolicy.RUNTIME,
          retention.value(),
          "The annotation should be retained at runtime");
    }
  }

  @Nested
  @DisplayName("Annotation usage constraints")
  class AnnotationConstraintTests {

    @Test
    @DisplayName("Non-@Subscribe methods should not have the annotation")
    void nonSubscribeMethodShouldNotHaveAnnotation() throws NoSuchMethodException {
      var method = NonSubscriber.class.getDeclaredMethod("regularMethod");
      Subscribe annotation = method.getAnnotation(Subscribe.class);
      assertNull(annotation, "A regular method should not have the @Subscribe annotation");
    }
  }
}
