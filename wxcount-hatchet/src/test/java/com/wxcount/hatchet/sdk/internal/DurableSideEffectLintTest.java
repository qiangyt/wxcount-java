/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.DurableContext;
import com.wxcount.hatchet.sdk.DurableTask;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.Workflow;
import com.wxcount.hatchet.sdk.WorkflowBuilder;
import com.wxcount.hatchet.sdk.WorkflowDefinition;
import java.sql.Connection;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DurableSideEffectLintTest {

  @Test
  void lint_violatingWorkflow_shouldFindingsNonEmpty() {
    List<DurableSideEffectFinding> findings =
        DurableSideEffectLint.lint(ViolatingDurableWorkflow.class);

    assertThat(findings).isNotEmpty();

    assertThat(findings).anyMatch(f -> f.reference().contains("Connection"));
  }

  @Test
  void lint_cleanWorkflow_shouldFindingsEmpty() {

    List<DurableSideEffectFinding> findings =
        DurableSideEffectLint.lint(CleanDurableWorkflow.class);

    assertThat(findings).isEmpty();
  }

  @Test
  void lint_noDurableStep_shouldSkip() {
    List<DurableSideEffectFinding> findings = DurableSideEffectLint.lint(NoDurableWorkflow.class);

    assertThat(findings).isEmpty();
  }

  @Test
  void lint_classResourceUnavailable_shouldReturnEmpty() throws Exception {

    ClassLoader parent = Thread.currentThread().getContextClassLoader();
    String className = ViolatingDurableWorkflow.class.getName();
    String resourcePath = className.replace('.', '/') + ".class";

    byte[] classBytes;
    try (java.io.InputStream in = parent.getResourceAsStream(resourcePath)) {
      assertThat(in).isNotNull();
      classBytes = in.readAllBytes();
    }

    ClassLoader blockingLoader =
        new ClassLoader(parent) {
          @Override
          protected Class<?> findClass(String name) throws ClassNotFoundException {
            if (name.equals(className)) {
              return defineClass(name, classBytes, 0, classBytes.length);
            }
            return super.findClass(name);
          }

          @Override
          public Class<?> loadClass(String name) throws ClassNotFoundException {
            if (name.equals(className)) {

              Class<?> c = findLoadedClass(name);
              if (c == null) {
                c = findClass(name);
              }
              return c;
            }
            return super.loadClass(name);
          }

          @Override
          public java.io.InputStream getResourceAsStream(String name) {
            return null;
          }
        };

    Class<?> clazz = blockingLoader.loadClass(className);
    assertThat(clazz.getClassLoader()).isSameAs(blockingLoader);

    List<DurableSideEffectFinding> findings = DurableSideEffectLint.lint(clazz);
    assertThat(findings).isEmpty();
  }

  @Test
  void builder_fromViolatingWorkflow_shouldNotThrow() {
    WorkflowDefinition def = WorkflowBuilder.from(ViolatingDurableWorkflow.class);

    assertThat(def).isNotNull();
    assertThat(def.steps()).hasSize(1);
    assertThat(def.steps().get(0).durable()).isTrue();
  }

  @Workflow(name = "violating-durable", version = "v1")
  static final class ViolatingDurableWorkflow {

    private Connection connection;

    @DurableTask(actionId = "wf:bad")
    public void badStep(DurableContext ctx) {
      ctx.sleepFor(java.time.Duration.ofSeconds(1));
    }
  }

  @Workflow(name = "clean-durable", version = "v1")
  static final class CleanDurableWorkflow {

    @DurableTask(actionId = "wf:clean")
    public void cleanStep(DurableContext ctx) {
      ctx.sleepFor(java.time.Duration.ofSeconds(1));
    }
  }

  @Workflow(name = "no-durable", version = "v1")
  static final class NoDurableWorkflow {

    @Step(actionId = "wf:step", order = 1)
    public void step(StepContext ctx) {}
  }
}
